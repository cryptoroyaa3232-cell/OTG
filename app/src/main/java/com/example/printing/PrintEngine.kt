package com.example.printing

import com.example.data.OtgPrintRepository
import com.example.domain.DriverId
import com.example.domain.PageRangeParser
import com.example.domain.PrintConfig
import com.example.domain.PrintJobProgress
import com.example.domain.PrintOutcome
import com.example.domain.PrintStage
import com.example.domain.SelectedDocument
import com.example.domain.UsbDeviceInfo
import com.example.drivers.DriverRegistry
import com.example.hardware.UsbHostController
import com.example.hardware.UsbSession
import com.example.rendering.DocumentRenderer
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

/**
 * Coordinates the real native USB printing pipeline:
 * validate -> open USB Bulk OUT -> stream render/encode/transfer page-by-page -> log to Room.
 *
 * Improvements:
 * - Never keeps all encoded pages in RAM at once (prevents OOM on large PDFs).
 * - Throttles progress callbacks (~100ms) so Compose isn't flooded on every 4 KB USB chunk.
 * - Uses typed DriverId comparison instead of fragile label string checks.
 * - Closes only its own UsbSession reference to avoid racing with a newer job.
 * - Preserves currentPage/totalPages/currentCopy/totalCopies context on error/cancel.
 */
class PrintEngine(
  private val usbHostController: UsbHostController,
  private val documentRenderer: DocumentRenderer,
  private val repository: OtgPrintRepository,
) {
  suspend fun executeJob(
    device: UsbDeviceInfo,
    document: SelectedDocument,
    config: PrintConfig,
    onProgress: (PrintJobProgress) -> Unit,
  ) = withContext(Dispatchers.IO) {
    val logs = mutableListOf<String>()
    var bytesSent = 0L
    var totalBytes = 0L
    var pagesCompleted = 0
    var activePage = 0
    var activeTotalPages = 0
    var activeCopy = 0
    val safeCopies = config.copies.coerceAtLeast(1)
    var outcome = PrintOutcome.FAILED
    var errorDetail: String? = null
    var ownedSession: UsbSession? = null
    var lastProgressEmitMs = 0L

    val driver = DriverRegistry.resolveDriver(device, config.driverPreference)
    val driverName = driver?.id?.label ?: "None"

    fun emitProgress(
      stage: PrintStage,
      isRunning: Boolean = true,
      err: String? = null,
      force: Boolean = true,
    ) {
      val now = System.currentTimeMillis()
      if (!force && now - lastProgressEmitMs < PROGRESS_THROTTLE_MS) return
      lastProgressEmitMs = now
      onProgress(
        PrintJobProgress(
          stage = stage,
          currentPage = activePage,
          totalPages = activeTotalPages,
          currentCopy = activeCopy,
          totalCopies = safeCopies,
          bytesSent = bytesSent,
          totalBytes = totalBytes,
          errorMessage = err,
          logLines = logs.toList(),
          isRunning = isRunning,
        )
      )
    }

    fun emitLog(
      line: String,
      stage: PrintStage,
      isRunning: Boolean = true,
      err: String? = null,
    ) {
      logs.add(line)
      if (logs.size > MAX_LOG_LINES) {
        logs.removeAt(0)
      }
      emitProgress(stage = stage, isRunning = isRunning, err = err, force = true)
    }

    try {
      emitLog("Validating ${device.displayName} (${device.vidPidKey})...", PrintStage.VALIDATING)

      if (!device.isCompatible || driver == null || !driver.isImplemented) {
        outcome = PrintOutcome.INCOMPATIBLE
        errorDetail = "No compatible driver available for ${device.vidPidKey}."
        emitLog(errorDetail, PrintStage.INCOMPATIBLE, isRunning = false, err = errorDetail)
        return@withContext
      }

      if (!device.hasPermission) {
        errorDetail = "USB permission has not been granted for ${device.vidPidKey}."
        emitLog(errorDetail, PrintStage.FAILED, isRunning = false, err = errorDetail)
        return@withContext
      }

      val pageParse =
        PageRangeParser.parse(
          rangeSpec = config.customPageRange,
          totalPages = document.pageCount,
          printAll = config.printAllPages,
        )
      val pageIndices =
        when (pageParse) {
          is PageRangeParser.ParseResult.Valid -> pageParse.zeroBasedIndices
          is PageRangeParser.ParseResult.Invalid -> {
            errorDetail = pageParse.reason
            emitLog(errorDetail, PrintStage.FAILED, isRunning = false, err = errorDetail)
            return@withContext
          }
        }
      activeTotalPages = pageIndices.size

      emitLog(
        "Opening USB Bulk OUT interface #${device.matchedInterfaceId}...",
        PrintStage.OPENING_USB,
      )

      val session = usbHostController.openSession(device.systemDeviceName).getOrElse { throw it }
      ownedSession = session

      val jobContext = currentCoroutineContext()
      val isCancelledCheck: () -> Boolean = { !jobContext.isActive }
      val maxRenderWidth = if (driver.id == DriverId.ESC_POS) 832 else 1024

      val initBytes = driver.buildInitBytes(config)
      val finishBytes = driver.buildFinishBytes(config)
      var initSent = false

      // Stream render -> encode -> transfer page-by-page so RAM stays bounded even for long PDFs
      // and ZERO bytes are sent over USB if page 1 rendering fails.
      for (copyNum in 1..safeCopies) {
        activeCopy = copyNum
        for ((idx, pageIndex) in pageIndices.withIndex()) {
          if (!jobContext.isActive) throw CancellationException("Cancelled")
          activePage = idx + 1

          emitLog(
            "Rendering page ${pageIndex + 1}/${document.pageCount} (copy $copyNum/$safeCopies)...",
            PrintStage.RENDERING,
          )
          val bitmap =
            documentRenderer
              .renderPage(
                document = document,
                pageIndex = pageIndex,
                paperSize = config.paperSize,
                dpi = config.dpi,
                maxWidthPx = maxRenderWidth,
                editOptions = config.pageEdit,
              )
              .getOrElse {
                throw IOException("Render failed on page ${pageIndex + 1}: ${it.message}", it)
              }

          emitLog(
            "Encoding page ${pageIndex + 1} with ${driver.id.label}...",
            PrintStage.ENCODING,
          )
          val payload =
            try {
              driver.encodePageBitmap(bitmap, config)
            } finally {
              bitmap.recycle()
            }

          // Maintain accurate progressive totalBytes estimate before transmitting the first byte
          val remainingPagesThisCopy = pageIndices.size - (idx + 1)
          val remainingCopies = safeCopies - copyNum
          val avgPageSize =
            if (pagesCompleted == 0) payload.size.toLong()
            else ((bytesSent - initBytes.size.toLong()).coerceAtLeast(0L) + payload.size.toLong()) / (pagesCompleted + 1)
          val pendingInit = if (!initSent) initBytes.size.toLong() else 0L
          totalBytes =
            bytesSent +
              pendingInit +
              payload.size.toLong() +
              (remainingPagesThisCopy + remainingCopies * pageIndices.size) * avgPageSize +
              (remainingCopies + 1) * finishBytes.size.toLong()

          if (!initSent) {
            if (initBytes.isNotEmpty()) {
              session.writeChunked(
                data = initBytes,
                isCancelled = isCancelledCheck,
                onBytesSent = { delta -> bytesSent += delta },
              )
            }
            initSent = true
          }

          emitLog(
            "Sending page ${idx + 1}/${pageIndices.size}, copy $copyNum/$safeCopies (${payload.size} B)...",
            PrintStage.TRANSFERRING,
          )

          session.writeChunked(
            data = payload,
            isCancelled = isCancelledCheck,
            onBytesSent = { delta ->
              bytesSent += delta
              emitProgress(stage = PrintStage.TRANSFERRING, isRunning = true, force = false)
            },
          )
          pagesCompleted++
        }

        if (finishBytes.isNotEmpty()) {
          session.writeChunked(
            data = finishBytes,
            isCancelled = isCancelledCheck,
            onBytesSent = { delta -> bytesSent += delta },
          )
        }
      }

      totalBytes = bytesSent
      emitLog("Releasing USB interface...", PrintStage.FINALIZING)
      outcome = PrintOutcome.SUCCEEDED
      emitLog(
        "Completed USB transfer ($bytesSent bytes).",
        PrintStage.COMPLETED,
        isRunning = false,
      )
    } catch (ce: CancellationException) {
      outcome = PrintOutcome.CANCELLED
      errorDetail = ce.message ?: "Cancelled by user."
      emitLog("Job cancelled: $errorDetail", PrintStage.CANCELLED, isRunning = false, err = errorDetail)
      throw ce
    } catch (t: Throwable) {
      outcome = PrintOutcome.FAILED
      errorDetail = t.message ?: t::class.java.simpleName
      emitLog("Error: $errorDetail", PrintStage.FAILED, isRunning = false, err = errorDetail)
    } finally {
      usbHostController.closeSession(ownedSession)
      runCatching {
        repository.recordPrintJob(
          documentName = document.displayName,
          documentType = document.type.extensionLabel,
          printerName = device.displayName,
          vidPid = device.vidPidKey,
          driverUsed = driverName,
          paperSizeId = config.paperSize.id,
          dpi = config.dpi,
          copies = safeCopies,
          pagesPrinted = pagesCompleted,
          bytesSent = bytesSent,
          outcome = outcome,
          errorMessage = errorDetail,
        )
      }
    }
  }

  companion object {
    private const val PROGRESS_THROTTLE_MS = 100L
    private const val MAX_LOG_LINES = 80
  }
}
