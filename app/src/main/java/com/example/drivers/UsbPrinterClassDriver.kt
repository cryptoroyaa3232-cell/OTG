package com.example.drivers

import android.graphics.Bitmap
import com.example.domain.DriverId
import com.example.domain.PrintConfig

/**
 * Standard USB Printer Class (0x07) Bulk OUT raster driver.
 * Delegates binary raster framing to standard ESC/POS `GS v 0` commands for raw-raster compatible
 * USB Printer Class thermal/receipt devices. Proprietary host-based laser/inkjet printers that
 * strictly require PCL/PostScript/CAPT/GDI are explicitly NOT claimed as supported here.
 */
class UsbPrinterClassDriver(
  private val rasterEncoder: EscPosDriver = EscPosDriver(),
) : PrintDriver {
  override val id: DriverId = DriverId.USB_PRINTER_CLASS
  override val isImplemented: Boolean = true

  override fun buildInitBytes(config: PrintConfig): ByteArray = rasterEncoder.buildInitBytes(config)

  override fun encodePageBitmap(bitmap: Bitmap, config: PrintConfig): ByteArray =
    rasterEncoder.encodePageBitmap(bitmap, config)

  override fun buildFinishBytes(config: PrintConfig): ByteArray =
    rasterEncoder.buildFinishBytes(config)
}

/**
 * Honest architectural placeholders for future protocol drivers.
 * None of these claim readiness and all throw UnsupportedOperationException if invoked.
 */
class UnimplementedProtocolDriver(override val id: DriverId) : PrintDriver {
  override val isImplemented: Boolean = false

  override fun buildInitBytes(config: PrintConfig): ByteArray =
    throw UnsupportedOperationException("${id.label} driver is not implemented in v1.")

  override fun encodePageBitmap(bitmap: Bitmap, config: PrintConfig): ByteArray =
    throw UnsupportedOperationException("${id.label} driver is not implemented in v1.")

  override fun buildFinishBytes(config: PrintConfig): ByteArray =
    throw UnsupportedOperationException("${id.label} driver is not implemented in v1.")
}
