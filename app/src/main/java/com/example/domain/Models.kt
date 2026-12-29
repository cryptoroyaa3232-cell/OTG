package com.example.domain

import kotlin.math.roundToInt

enum class AppScreen {
  HOME,
  DEVICES,
  FILE_PICKER,
  PREVIEW,
  SETTINGS,
  STATUS,
}

enum class PaperCategory {
  THERMAL_ROLL,
  ISO_A,
  ISO_B,
  US_STANDARD,
  LABEL,
}

/**
 * 20 standard paper sizes across thermal rolls, ISO A/B, US sheets, and shipping/retail labels.
 * Pixel dimensions are computed dynamically from real millimeters and target DPI (1 in = 25.4 mm).
 */
enum class PaperSize(
  val id: String,
  val displayNameFa: String,
  val displayNameEn: String,
  val widthMm: Double,
  val heightMm: Double,
  val isContinuousRoll: Boolean,
  val category: PaperCategory,
) {
  // Thermal Rolls (4)
  THERMAL_58(
    id = "thermal_58",
    displayNameFa = "رول حرارتی ۵۸ میلی‌متر",
    displayNameEn = "Thermal Roll 58mm",
    widthMm = 48.0, // Typical printable width for 58mm roll (384 dots @ 203 DPI)
    heightMm = 120.0,
    isContinuousRoll = true,
    category = PaperCategory.THERMAL_ROLL,
  ),
  THERMAL_72(
    id = "thermal_72",
    displayNameFa = "رول حرارتی ۷۲ میلی‌متر",
    displayNameEn = "Thermal Roll 72mm",
    widthMm = 72.0,
    heightMm = 140.0,
    isContinuousRoll = true,
    category = PaperCategory.THERMAL_ROLL,
  ),
  THERMAL_80(
    id = "thermal_80",
    displayNameFa = "رول حرارتی ۸۰ میلی‌متر",
    displayNameEn = "Thermal Roll 80mm",
    widthMm = 72.0, // Typical printable width for 80mm roll (576 dots @ 203 DPI)
    heightMm = 160.0,
    isContinuousRoll = true,
    category = PaperCategory.THERMAL_ROLL,
  ),
  THERMAL_110(
    id = "thermal_110",
    displayNameFa = "رول حرارتی ۱۱۰ میلی‌متر",
    displayNameEn = "Thermal Roll 110mm",
    widthMm = 104.0,
    heightMm = 180.0,
    isContinuousRoll = true,
    category = PaperCategory.THERMAL_ROLL,
  ),

  // ISO A Series (6)
  ISO_A3("iso_a3", "A3", "ISO A3", 297.0, 420.0, false, PaperCategory.ISO_A),
  ISO_A4("iso_a4", "A4", "ISO A4", 210.0, 297.0, false, PaperCategory.ISO_A),
  ISO_A5("iso_a5", "A5", "ISO A5", 148.0, 210.0, false, PaperCategory.ISO_A),
  ISO_A6("iso_a6", "A6", "ISO A6", 105.0, 148.0, false, PaperCategory.ISO_A),
  ISO_A7("iso_a7", "A7", "ISO A7", 74.0, 105.0, false, PaperCategory.ISO_A),
  ISO_A8("iso_a8", "A8", "ISO A8", 52.0, 74.0, false, PaperCategory.ISO_A),

  // ISO B Series (3)
  ISO_B4("iso_b4", "B4", "ISO B4", 250.0, 353.0, false, PaperCategory.ISO_B),
  ISO_B5("iso_b5", "B5", "ISO B5", 176.0, 250.0, false, PaperCategory.ISO_B),
  ISO_B6("iso_b6", "B6", "ISO B6", 125.0, 176.0, false, PaperCategory.ISO_B),

  // US Standard (4)
  US_LETTER("us_letter", "Letter (آمریکا)", "US Letter", 215.9, 279.4, false, PaperCategory.US_STANDARD),
  US_LEGAL("us_legal", "Legal (حقوقی)", "US Legal", 215.9, 355.6, false, PaperCategory.US_STANDARD),
  US_EXECUTIVE("us_exec", "Executive", "US Executive", 184.2, 266.7, false, PaperCategory.US_STANDARD),
  US_TABLOID("us_tabloid", "Tabloid", "US Tabloid", 279.4, 431.8, false, PaperCategory.US_STANDARD),

  // Labels & Cards (3)
  LABEL_100X150("label_100x150", "لیبل پستی 100×150", "Label 100×150mm (4×6\")", 100.0, 150.0, false, PaperCategory.LABEL),
  LABEL_100X100("label_100x100", "لیبل مربعی 100×100", "Label 100×100mm", 100.0, 100.0, false, PaperCategory.LABEL),
  LABEL_50X30("label_50x30", "لیبل بارکد 50×30", "Barcode Label 50×30mm", 50.0, 30.0, false, PaperCategory.LABEL);

  fun widthPixels(dpi: Int): Int {
    val raw = (widthMm / 25.4 * dpi).roundToInt()
    // Round to nearest multiple of 8 so 48mm@203dpi=384px and 72mm@203dpi=576px exactly
    return ((raw + 4) / 8).coerceAtLeast(8) * 8
  }

  fun heightPixels(dpi: Int): Int = (heightMm / 25.4 * dpi).roundToInt().coerceAtLeast(64)

  /** Clamped safe raster width for on-screen preview and thermal output OOM protection. */
  fun safeRenderWidthPx(dpi: Int, maxPx: Int = 1240): Int {
    val aligned = widthPixels(dpi)
    if (aligned <= maxPx) return aligned
    return (maxPx / 8) * 8
  }

  fun formatMm(value: Double): String =
    if (value % 1.0 == 0.0) value.toInt().toString()
    else String.format(java.util.Locale.US, "%.1f", value)

  fun dimensionsMmLabel(): String = "${formatMm(widthMm)}×${formatMm(heightMm)} mm"

  companion object {
    val allPresets: List<PaperSize> = entries.toList()

    fun fromId(id: String?): PaperSize = entries.firstOrNull { it.id == id } ?: THERMAL_80
  }
}

enum class DocumentType(val extensionLabel: String) {
  PDF("PDF"),
  IMAGE("IMG"),
  TEXT("TXT"),
}

data class SelectedDocument(
  val uriString: String,
  val displayName: String,
  val mimeType: String,
  val sizeBytes: Long,
  val type: DocumentType,
  val pageCount: Int,
  val isTruncated: Boolean = false,
)

enum class DitherMode {
  THRESHOLD,
  FLOYD_STEINBERG,
}

enum class DriverId(val label: String, val isImplemented: Boolean) {
  AUTO("Auto", true),
  ESC_POS("ESC/POS", true),
  USB_PRINTER_CLASS("USB Printer Class (0x07)", true),
  PCL("PCL", false),
  POSTSCRIPT("PostScript", false),
  ZPL("ZPL", false),
  EPL("EPL", false),
  CPCL("CPCL", false),
}

enum class CompatibilityStatus {
  COMPATIBLE_ESC_POS,
  COMPATIBLE_USB_PRINTER_CLASS,
  INCOMPATIBLE_NO_DRIVER,
}

data class UsbEndpointInfo(
  val address: Int,
  val type: Int,
  val direction: Int,
  val maxPacketSize: Int,
  val isBulkOut: Boolean,
  val isBulkIn: Boolean,
)

data class UsbInterfaceInfo(
  val id: Int,
  val alternateSetting: Int,
  val interfaceClass: Int,
  val interfaceSubclass: Int,
  val interfaceProtocol: Int,
  val endpoints: List<UsbEndpointInfo>,
)

data class UsbDeviceInfo(
  val systemDeviceName: String,
  val displayName: String,
  val manufacturerName: String?,
  val productName: String?,
  val vendorId: Int,
  val productId: Int,
  val deviceClass: Int,
  val deviceSubclass: Int,
  val deviceProtocol: Int,
  val hasPermission: Boolean,
  val interfaces: List<UsbInterfaceInfo>,
  val compatibility: CompatibilityStatus,
  val recommendedDriver: DriverId?,
  val matchedInterfaceId: Int?,
  val matchedAlternateSetting: Int? = null,
  val matchedInterfaceClass: Int? = null,
  val bulkOutEndpointAddress: Int?,
  val bulkInEndpointAddress: Int?,
) {
  val vidPidKey: String
    get() = String.format(java.util.Locale.US, "%04X:%04X", vendorId and 0xFFFF, productId and 0xFFFF)

  val isCompatible: Boolean
    get() =
      compatibility != CompatibilityStatus.INCOMPATIBLE_NO_DRIVER &&
        matchedInterfaceId != null &&
        bulkOutEndpointAddress != null
}

enum class PageOrientation {
  PORTRAIT,
  LANDSCAPE,
}

enum class PageScaleMode {
  FIT,
  FILL,
  ACTUAL,
}

data class PageEditOptions(
  val orientation: PageOrientation = PageOrientation.PORTRAIT,
  val rotationDegrees: Int = 0,
  val marginMm: Int = 0,
  val scaleMode: PageScaleMode = PageScaleMode.FIT,
  val brightness: Int = 0,
  val contrast: Int = 0,
  val ditherThreshold: Int = 160,
  val autoTrimMargins: Boolean = false,
  val headerText: String = "",
  val invertColors: Boolean = false,
  val mirrorHorizontal: Boolean = false,
  val showBorder: Boolean = false,
  val showPageNumber: Boolean = false,
  val cropLeft: Float = 0f,
  val cropTop: Float = 0f,
  val cropRight: Float = 1f,
  val cropBottom: Float = 1f,
) {
  val hasCrop: Boolean
    get() =
      cropLeft > 0.005f ||
        cropTop > 0.005f ||
        cropRight < 0.995f ||
        cropBottom < 0.995f

  val hasEdits: Boolean
    get() = this != Default

  fun resetCrop(): PageEditOptions =
    copy(cropLeft = 0f, cropTop = 0f, cropRight = 1f, cropBottom = 1f)

  companion object {
    val Default = PageEditOptions()

    val ReceiptCrisp =
      PageEditOptions(
        marginMm = 2,
        contrast = 20,
        ditherThreshold = 170,
        autoTrimMargins = true,
      )

    val PhotoHighContrast =
      PageEditOptions(
        marginMm = 0,
        brightness = 5,
        contrast = 15,
        ditherThreshold = 155,
      )

    val LabelInverted =
      PageEditOptions(
        marginMm = 2,
        scaleMode = PageScaleMode.FIT,
        invertColors = true,
        showBorder = true,
        contrast = 15,
      )
  }
}

data class PrintConfig(
  val copies: Int = 1,
  val printAllPages: Boolean = true,
  val customPageRange: String = "",
  val paperSize: PaperSize = PaperSize.THERMAL_80,
  val dpi: Int = 203,
  val ditherMode: DitherMode = DitherMode.FLOYD_STEINBERG,
  val driverPreference: DriverId = DriverId.AUTO,
  val feedLines: Int = 3,
  val autoCut: Boolean = true,
  val pageEdit: PageEditOptions = PageEditOptions.Default,
)

enum class PrintStage {
  IDLE,
  VALIDATING,
  OPENING_USB,
  RENDERING,
  ENCODING,
  TRANSFERRING,
  FINALIZING,
  COMPLETED,
  FAILED,
  CANCELLED,
  INCOMPATIBLE,
}

enum class PrintOutcome {
  SUCCEEDED,
  FAILED,
  CANCELLED,
  INCOMPATIBLE,
}

data class PrintJobProgress(
  val stage: PrintStage = PrintStage.IDLE,
  val currentPage: Int = 0,
  val totalPages: Int = 0,
  val currentCopy: Int = 0,
  val totalCopies: Int = 0,
  val bytesSent: Long = 0,
  val totalBytes: Long = 0,
  val errorMessage: String? = null,
  val logLines: List<String> = emptyList(),
  val isRunning: Boolean = false,
) {
  val progressFraction: Float
    get() =
      when {
        stage == PrintStage.COMPLETED -> 1f
        totalBytes > 0 -> (bytesSent.toFloat() / totalBytes.toFloat()).coerceIn(0f, 1f)
        totalPages > 0 && totalCopies > 0 -> {
          val completedUnits = (currentCopy - 1).coerceAtLeast(0) * totalPages + currentPage
          val totalUnits = totalPages * totalCopies
          (completedUnits.toFloat() / totalUnits.toFloat()).coerceIn(0f, 1f)
        }
        else -> 0f
      }
}

data class DriverDescriptor(
  val id: DriverId,
  val nameFa: String,
  val nameEn: String,
  val summaryFa: String,
  val summaryEn: String,
  val isImplemented: Boolean,
)

data class PrintHistoryItem(
  val id: Long,
  val documentName: String,
  val documentType: String,
  val printerName: String,
  val vidPid: String,
  val driverUsed: String,
  val paperSizeId: String,
  val dpi: Int,
  val copies: Int,
  val pagesPrinted: Int,
  val bytesSent: Long,
  val outcome: PrintOutcome,
  val errorMessage: String?,
  val timestampMillis: Long,
)

data class KnownPrinterProfile(
  val vidPid: String,
  val displayName: String,
  val manufacturer: String?,
  val usbClassLabel: String,
  val detectedDriver: String,
  val isCompatible: Boolean,
  val preferredPaperId: String,
  val lastSeenMillis: Long,
)
