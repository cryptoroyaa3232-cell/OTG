package com.example.data

import com.example.database.KnownPrinterDao
import com.example.database.KnownPrinterEntity
import com.example.database.PrintJobDao
import com.example.database.PrintJobEntity
import com.example.domain.CompatibilityEvaluator
import com.example.domain.KnownPrinterProfile
import com.example.domain.PaperSize
import com.example.domain.PrintHistoryItem
import com.example.domain.PrintOutcome
import com.example.domain.UsbDeviceInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class OtgPrintRepository(
  private val printJobDao: PrintJobDao,
  private val knownPrinterDao: KnownPrinterDao,
) {
  val recentJobs: Flow<List<PrintHistoryItem>> =
    printJobDao.observeRecentJobs().map { list -> list.map { it.toDomain() } }

  val knownPrinters: Flow<List<KnownPrinterProfile>> =
    knownPrinterDao.observeAllPrinters().map { list -> list.map { it.toDomain() } }

  suspend fun recordPrintJob(
    documentName: String,
    documentType: String,
    printerName: String,
    vidPid: String,
    driverUsed: String,
    paperSizeId: String,
    dpi: Int,
    copies: Int,
    pagesPrinted: Int,
    bytesSent: Long,
    outcome: PrintOutcome,
    errorMessage: String?,
  ): Long {
    return printJobDao.insertJob(
      PrintJobEntity(
        documentName = documentName,
        documentType = documentType,
        printerName = printerName,
        vidPid = vidPid,
        driverUsed = driverUsed,
        paperSizeId = paperSizeId,
        dpi = dpi,
        copies = copies,
        pagesPrinted = pagesPrinted,
        bytesSent = bytesSent,
        outcome = outcome.name,
        errorMessage = errorMessage,
        timestampMillis = System.currentTimeMillis(),
      )
    )
  }

  suspend fun deleteJob(id: Long) = printJobDao.deleteJobById(id)

  suspend fun clearAllJobs() = printJobDao.clearAllJobs()

  suspend fun saveOrUpdateAttachedDevice(device: UsbDeviceInfo) {
    val existing = knownPrinterDao.getPrinter(device.vidPidKey)
    val preferredPaper = existing?.preferredPaperId ?: PaperSize.THERMAL_80.id
    val primaryClass =
      device.matchedInterfaceClass ?: device.interfaces.firstOrNull()?.interfaceClass ?: device.deviceClass
    knownPrinterDao.upsertPrinter(
      KnownPrinterEntity(
        vidPid = device.vidPidKey,
        displayName = device.displayName,
        manufacturer = device.manufacturerName,
        usbClassLabel = CompatibilityEvaluator.usbClassLabel(primaryClass),
        detectedDriver = device.recommendedDriver?.label ?: "No compatible driver",
        isCompatible = device.isCompatible,
        preferredPaperId = preferredPaper,
        lastSeenMillis = System.currentTimeMillis(),
      )
    )
  }

  suspend fun updatePreferredPaper(vidPid: String, paperSize: PaperSize) {
    knownPrinterDao.updatePreferredPaper(vidPid, paperSize.id)
  }

  suspend fun getPreferredPaper(vidPid: String): PaperSize? {
    val profile = knownPrinterDao.getPrinter(vidPid) ?: return null
    return PaperSize.fromId(profile.preferredPaperId)
  }

  suspend fun deletePrinterProfile(vidPid: String) = knownPrinterDao.deletePrinter(vidPid)

  private fun PrintJobEntity.toDomain(): PrintHistoryItem =
    PrintHistoryItem(
      id = id,
      documentName = documentName,
      documentType = documentType,
      printerName = printerName,
      vidPid = vidPid,
      driverUsed = driverUsed,
      paperSizeId = paperSizeId,
      dpi = dpi,
      copies = copies,
      pagesPrinted = pagesPrinted,
      bytesSent = bytesSent,
      outcome = runCatching { PrintOutcome.valueOf(outcome) }.getOrDefault(PrintOutcome.FAILED),
      errorMessage = errorMessage,
      timestampMillis = timestampMillis,
    )

  private fun KnownPrinterEntity.toDomain(): KnownPrinterProfile =
    KnownPrinterProfile(
      vidPid = vidPid,
      displayName = displayName,
      manufacturer = manufacturer,
      usbClassLabel = usbClassLabel,
      detectedDriver = detectedDriver,
      isCompatible = isCompatible,
      preferredPaperId = preferredPaperId,
      lastSeenMillis = lastSeenMillis,
    )
}
