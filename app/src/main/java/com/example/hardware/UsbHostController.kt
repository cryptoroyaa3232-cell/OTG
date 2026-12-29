package com.example.hardware

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import com.example.domain.CompatibilityEvaluator
import com.example.domain.UsbDeviceInfo
import com.example.domain.UsbEndpointInfo
import com.example.domain.UsbInterfaceInfo
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

sealed class UsbEvent {
  data class DeviceAttached(val device: UsbDeviceInfo) : UsbEvent()

  data class DeviceDetached(val systemDeviceName: String, val vidPid: String) : UsbEvent()

  data class PermissionResult(val device: UsbDeviceInfo, val granted: Boolean) : UsbEvent()
}

class UsbSession(
  val device: UsbDevice,
  val info: UsbDeviceInfo,
  private val connection: UsbDeviceConnection,
  private val claimedInterface: UsbInterface,
  private val bulkOutEndpoint: UsbEndpoint,
) : AutoCloseable {
  @Volatile private var closed = false

  /**
   * Sends data over Bulk OUT in conservative thermal-safe chunks (default 4 KB instead of 16 KB)
   * with short transient-zero retry so small printer FIFOs (POS-58/80, Xprinter) never stall.
   */
  fun writeChunked(
    data: ByteArray,
    chunkSize: Int = DEFAULT_CHUNK_SIZE,
    timeoutMs: Int = 5000,
    isCancelled: () -> Boolean,
    onBytesSent: (Long) -> Unit,
  ): Long {
    var offset = 0
    val safeChunkSize = chunkSize.coerceIn(64, 8 * 1024)
    var consecutiveZeroRetries = 0
    while (offset < data.size) {
      if (isCancelled()) throw CancellationException("USB transfer cancelled by user.")
      if (closed) throw IOException("USB session was closed (device disconnected).")
      val length = (data.size - offset).coerceAtMost(safeChunkSize)
      val transferred = connection.bulkTransfer(bulkOutEndpoint, data, offset, length, timeoutMs)
      if (transferred < 0) {
        throw IOException(
          "USB bulkTransfer failed (code=$transferred) at offset $offset/${data.size}."
        )
      }
      if (transferred == 0) {
        consecutiveZeroRetries++
        if (consecutiveZeroRetries > MAX_ZERO_RETRIES) {
          throw IOException(
            "USB bulkTransfer timed out after $MAX_ZERO_RETRIES retries at offset $offset/${data.size}."
          )
        }
        Thread.sleep(60L)
        continue
      }
      consecutiveZeroRetries = 0
      offset += transferred
      onBytesSent(transferred.toLong())
    }
    return offset.toLong()
  }

  override fun close() {
    if (closed) return
    closed = true
    runCatching { connection.releaseInterface(claimedInterface) }
    runCatching { connection.close() }
  }

  companion object {
    const val DEFAULT_CHUNK_SIZE = 4 * 1024
    private const val MAX_ZERO_RETRIES = 3
  }
}

/**
 * Real Android USB Host API controller.
 * Manages device discovery, attach/detach broadcasts, explicit permission PendingIntent,
 * exact interface+alternateSetting selection, and safe Bulk OUT transfer sessions.
 */
class UsbHostController(private val context: Context) {
  private val appContext = context.applicationContext
  private val usbManager: UsbManager? =
    appContext.getSystemService(Context.USB_SERVICE) as? UsbManager

  val actionUsbPermission = "${appContext.packageName}.USB_PERMISSION"

  val isUsbHostSupported: Boolean =
    appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST) &&
      usbManager != null

  private val _attachedDevices = MutableStateFlow<List<UsbDeviceInfo>>(emptyList())
  val attachedDevices: StateFlow<List<UsbDeviceInfo>> = _attachedDevices.asStateFlow()

  private val _events = MutableSharedFlow<UsbEvent>(extraBufferCapacity = 16)
  val events: SharedFlow<UsbEvent> = _events.asSharedFlow()

  private val sessionLock = Any()
  @Volatile private var receiverRegistered = false
  private var activeSession: UsbSession? = null

  private val usbReceiver =
    object : BroadcastReceiver() {
      override fun onReceive(ctx: Context?, intent: Intent?) {
        val action = intent?.action ?: return
        val device = IntentCompat.getParcelableExtra(intent, UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        when (action) {
          UsbManager.ACTION_USB_DEVICE_ATTACHED -> {
            refreshDevices()
            if (device != null) {
              runCatching { mapDevice(device) }.getOrNull()?.let {
                _events.tryEmit(UsbEvent.DeviceAttached(it))
              }
            }
          }
          UsbManager.ACTION_USB_DEVICE_DETACHED -> {
            if (device != null) {
              synchronized(sessionLock) {
                if (activeSession?.device?.deviceName == device.deviceName) {
                  activeSession?.close()
                  activeSession = null
                }
              }
              val vidPid =
                String.format(java.util.Locale.US, "%04X:%04X", device.vendorId and 0xFFFF, device.productId and 0xFFFF)
              _events.tryEmit(UsbEvent.DeviceDetached(device.deviceName, vidPid))
            }
            refreshDevices()
          }
          actionUsbPermission -> {
            val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
            refreshDevices()
            if (device != null) {
              runCatching { mapDevice(device) }.getOrNull()?.let {
                _events.tryEmit(UsbEvent.PermissionResult(it, granted))
              }
            }
          }
        }
      }
    }

  fun start() {
    if (!receiverRegistered) {
      val filter =
        IntentFilter().apply {
          addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
          addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
          addAction(actionUsbPermission)
        }
      ContextCompat.registerReceiver(
        appContext,
        usbReceiver,
        filter,
        ContextCompat.RECEIVER_NOT_EXPORTED,
      )
      receiverRegistered = true
    }
    refreshDevices()
  }

  fun stop() {
    closeActiveSession()
    if (receiverRegistered) {
      runCatching { appContext.unregisterReceiver(usbReceiver) }
      receiverRegistered = false
    }
  }

  fun refreshDevices(): List<UsbDeviceInfo> {
    val manager = usbManager ?: return emptyList()
    val mapped =
      runCatching { manager.deviceList.values.map { mapDevice(it) }.sortedBy { it.displayName } }
        .getOrDefault(emptyList())
    _attachedDevices.value = mapped
    return mapped
  }

  fun requestPermission(systemDeviceName: String): Boolean {
    val manager = usbManager ?: return false
    val device = manager.deviceList[systemDeviceName] ?: return false
    if (manager.hasPermission(device)) {
      refreshDevices()
      _events.tryEmit(UsbEvent.PermissionResult(mapDevice(device), true))
      return true
    }
    val explicitIntent = Intent(actionUsbPermission).setPackage(appContext.packageName)
    val flags =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
      } else {
        PendingIntent.FLAG_UPDATE_CURRENT
      }
    val pendingIntent = PendingIntent.getBroadcast(appContext, device.deviceId, explicitIntent, flags)
    manager.requestPermission(device, pendingIntent)
    return true
  }

  fun openSession(systemDeviceName: String): Result<UsbSession> {
    val manager = usbManager ?: return Result.failure(IllegalStateException("UsbManager unavailable."))
    val device =
      manager.deviceList[systemDeviceName]
        ?: return Result.failure(IOException("USB device is no longer attached."))
    if (!manager.hasPermission(device)) {
      return Result.failure(SecurityException("USB permission has not been granted."))
    }
    val info = mapDevice(device)
    if (!info.isCompatible || info.matchedInterfaceId == null || info.bulkOutEndpointAddress == null) {
      return Result.failure(
        UnsupportedOperationException("No compatible driver available for ${info.vidPidKey}.")
      )
    }

    // Match BOTH interface id AND alternateSetting to avoid picking a non-bulk alternate setting
    var targetInterface: UsbInterface? = null
    for (i in 0 until device.interfaceCount) {
      val iface = device.getInterface(i)
      val altMatches =
        info.matchedAlternateSetting == null || iface.alternateSetting == info.matchedAlternateSetting
      if (iface.id == info.matchedInterfaceId && altMatches) {
        targetInterface = iface
        break
      }
    }
    if (targetInterface == null) {
      return Result.failure(IOException("Matched USB interface not found on device."))
    }

    var bulkOut: UsbEndpoint? = null
    for (i in 0 until targetInterface.endpointCount) {
      val ep = targetInterface.getEndpoint(i)
      if (ep.address == info.bulkOutEndpointAddress &&
        ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK &&
        ep.direction == UsbConstants.USB_DIR_OUT
      ) {
        bulkOut = ep
        break
      }
    }
    if (bulkOut == null) {
      return Result.failure(IOException("Bulk OUT endpoint not found on matched interface."))
    }

    val connection =
      manager.openDevice(device)
        ?: return Result.failure(IOException("UsbManager.openDevice() returned null."))

    if (!connection.claimInterface(targetInterface, true)) {
      connection.close()
      return Result.failure(IOException("Could not claim USB interface #${targetInterface.id}."))
    }

    val session = UsbSession(device, info, connection, targetInterface, bulkOut)
    synchronized(sessionLock) {
      activeSession?.close()
      activeSession = session
    }
    return Result.success(session)
  }

  /** Closes only the specified session if it is still the active one, preventing races with newer jobs. */
  fun closeSession(session: UsbSession?) {
    if (session == null) return
    synchronized(sessionLock) {
      if (activeSession === session) {
        activeSession = null
      }
    }
    session.close()
  }

  fun closeActiveSession() {
    val session =
      synchronized(sessionLock) {
        val current = activeSession
        activeSession = null
        current
      }
    session?.close()
  }

  private fun mapDevice(device: UsbDevice): UsbDeviceInfo {
    val manager = usbManager
    val hasPerm = runCatching { manager?.hasPermission(device) == true }.getOrDefault(false)

    val interfaces =
      (0 until device.interfaceCount).map { i ->
        val iface = device.getInterface(i)
        val endpoints =
          (0 until iface.endpointCount).map { j ->
            val ep = iface.getEndpoint(j)
            val isBulk = ep.type == UsbConstants.USB_ENDPOINT_XFER_BULK
            UsbEndpointInfo(
              address = ep.address,
              type = ep.type,
              direction = ep.direction,
              maxPacketSize = ep.maxPacketSize,
              isBulkOut = isBulk && ep.direction == UsbConstants.USB_DIR_OUT,
              isBulkIn = isBulk && ep.direction == UsbConstants.USB_DIR_IN,
            )
          }
        UsbInterfaceInfo(
          id = iface.id,
          alternateSetting = iface.alternateSetting,
          interfaceClass = iface.interfaceClass,
          interfaceSubclass = iface.interfaceSubclass,
          interfaceProtocol = iface.interfaceProtocol,
          endpoints = endpoints,
        )
      }

    val safeManufacturer = runCatching { device.manufacturerName }.getOrNull()?.takeIf { it.isNotBlank() }
    val safeProduct = runCatching { device.productName }.getOrNull()?.takeIf { it.isNotBlank() }
    val displayName =
      safeProduct
        ?: safeManufacturer?.let { "$it USB Device" }
        ?: "USB ${String.format(java.util.Locale.US, "%04X:%04X", device.vendorId, device.productId)}"

    val eval =
      CompatibilityEvaluator.evaluate(
        vendorId = device.vendorId,
        productId = device.productId,
        productName = safeProduct,
        interfaces = interfaces,
      )

    return UsbDeviceInfo(
      systemDeviceName = device.deviceName,
      displayName = displayName,
      manufacturerName = safeManufacturer,
      productName = safeProduct,
      vendorId = device.vendorId,
      productId = device.productId,
      deviceClass = device.deviceClass,
      deviceSubclass = device.deviceSubclass,
      deviceProtocol = device.deviceProtocol,
      hasPermission = hasPerm,
      interfaces = interfaces,
      compatibility = eval.status,
      recommendedDriver = eval.recommendedDriver,
      matchedInterfaceId = eval.matchedInterfaceId,
      matchedAlternateSetting = eval.matchedAlternateSetting,
      matchedInterfaceClass = eval.matchedInterfaceClass,
      bulkOutEndpointAddress = eval.bulkOutEndpointAddress,
      bulkInEndpointAddress = eval.bulkInEndpointAddress,
    )
  }
}
