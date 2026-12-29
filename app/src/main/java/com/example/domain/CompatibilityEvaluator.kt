package com.example.domain

/**
 * Evaluates real USB device interfaces and vendor heuristics conservatively.
 * Rule: Detecting a USB device NEVER implies it can print.
 * - Class 0x07 (USB Printer Class) with Bulk OUT is accepted as a real printer interface.
 * - Vendor-specific (0xFF) is ONLY accepted for explicitly verified thermal receipt printer
 *   VID:PID pairs or dedicated printer-only manufacturers (never general MCU/USB-serial vendors
 *   like STMicroelectronics 0x0483 or QinHeng CH340 0x1A86).
 * - Thermal ESC/POS heuristic uses strict word boundaries so desktop LaserJet/Inkjet models
 *   (e.g. "LaserJet 5800", "Pixma 8000", "Sharp") are never misclassified as thermal ESC/POS.
 */
object CompatibilityEvaluator {
  const val USB_CLASS_PRINTER = 0x07
  const val USB_CLASS_VENDOR_SPECIFIC = 0xFF

  // Dedicated thermal/POS printer manufacturers (safe only when USB Printer Class 0x07 is present)
  private val DEDICATED_THERMAL_VENDORS =
    setOf(
      0x04B8, // Seiko Epson
      0x0519, // Star Micronics
      0x0FE6, // ICS Advent / Rongta
      0x20D1, // HPRT / Posiflex
      0x0DD4, // Custom Engineering
      0x1504, // Bixolon
      0x1D90, // Citizen
      0x6868, // Generic thermal POS printer OEM
      0x28E9, // GD32 thermal receipt printers
    )

  // Exact thermal printer VID:PIDs known to sometimes expose Vendor-Specific (0xFF) Bulk OUT only
  private val VERIFIED_VENDOR_SPECIFIC_THERMAL_VID_PIDS =
    setOf(
      0x0416 to 0x5011, // POS-58 / Winbond thermal receipt printer
      0x0483 to 0x5743, // STMicroelectronics thermal printer firmware
      0x0483 to 0x070B, // Xprinter/Rongta STM32 thermal receipt printer
      0x04B8 to 0x0202, // Epson TM series
      0x04B8 to 0x0E03, // Epson TM-T20
      0x04B8 to 0x0E15, // Epson TM-T20II
      0x04B8 to 0x0E28, // Epson TM-T20III
      0x04B8 to 0x0E27, // Epson TM-T88VI
      0x6868 to 0x0200, // Generic 58mm thermal printer
    )

  private val THERMAL_NAME_PATTERN =
    Regex(
      """\b(thermal|receipt|esc/?pos|tm-?\d+|xp-?\d+|pos-?(58|80|90)|rp-?\d+|bixolon|rongta|xprinter|hprt|star\s+tsp)\b""",
      RegexOption.IGNORE_CASE,
    )

  // Desktop laser/inkjet vendors & models that typically speak proprietary host-based protocols
  // (Canon UFR II LT/CAPT, HP LIDIL/PCL/GUI, Brother/Samsung GDI) rather than ESC/POS GS v 0.
  private val PROPRIETARY_HOST_BASED_VENDORS =
    setOf(
      0x04A9, // Canon (e.g. MF3010 04A9:2759 -> UFR II LT / CAPT)
      0x03F0, // HP
      0x04F9, // Brother
      0x04E8, // Samsung
      0x0924, // Xerox
      0x043D, // Lexmark
      0x0482, // Kyocera
    )

  private val PROPRIETARY_MODEL_PATTERN =
    Regex(
      """\b(mf-?\d{3,4}|lbp-?\d+|i-?sensys|imageclass|pixma|capt|ufr\s*ii|laserjet|deskjet|officejet|ecotank|gdi)\b""",
      RegexOption.IGNORE_CASE,
    )

  data class EvaluationResult(
    val status: CompatibilityStatus,
    val recommendedDriver: DriverId?,
    val matchedInterfaceId: Int?,
    val matchedAlternateSetting: Int?,
    val matchedInterfaceClass: Int?,
    val bulkOutEndpointAddress: Int?,
    val bulkInEndpointAddress: Int?,
  )

  fun evaluate(
    vendorId: Int,
    productId: Int = 0,
    productName: String?,
    interfaces: List<UsbInterfaceInfo>,
  ): EvaluationResult {
    // 0. Explicitly block known proprietary host-based laser/inkjet printers (e.g. Canon MF3010)
    //    because raw ESC/POS bytes will never print on UFR II LT / CAPT / GDI hardware.
    val safeName = productName.orEmpty()
    val looksLikeThermal =
      vendorId in DEDICATED_THERMAL_VENDORS ||
        (vendorId to productId) in VERIFIED_VENDOR_SPECIFIC_THERMAL_VID_PIDS ||
        THERMAL_NAME_PATTERN.containsMatchIn(safeName)
    if (!looksLikeThermal &&
      (vendorId in PROPRIETARY_HOST_BASED_VENDORS || PROPRIETARY_MODEL_PATTERN.containsMatchIn(safeName))
    ) {
      return EvaluationResult(
        status = CompatibilityStatus.INCOMPATIBLE_NO_DRIVER,
        recommendedDriver = null,
        matchedInterfaceId = null,
        matchedAlternateSetting = null,
        matchedInterfaceClass = null,
        bulkOutEndpointAddress = null,
        bulkInEndpointAddress = null,
      )
    }

    // 1. Prefer real USB Printer Class (0x07) interface with a Bulk OUT endpoint
    val printerClassIface =
      interfaces.firstOrNull { iface ->
        iface.interfaceClass == USB_CLASS_PRINTER && iface.endpoints.any { it.isBulkOut }
      }

    if (printerClassIface != null) {
      val bulkOut = printerClassIface.endpoints.first { it.isBulkOut }.address
      val bulkIn = printerClassIface.endpoints.firstOrNull { it.isBulkIn }?.address

      return EvaluationResult(
        status =
          if (looksLikeThermal) CompatibilityStatus.COMPATIBLE_ESC_POS
          else CompatibilityStatus.COMPATIBLE_USB_PRINTER_CLASS,
        recommendedDriver = if (looksLikeThermal) DriverId.ESC_POS else DriverId.USB_PRINTER_CLASS,
        matchedInterfaceId = printerClassIface.id,
        matchedAlternateSetting = printerClassIface.alternateSetting,
        matchedInterfaceClass = printerClassIface.interfaceClass,
        bulkOutEndpointAddress = bulkOut,
        bulkInEndpointAddress = bulkIn,
      )
    }

    // 2. Vendor-specific (0xFF) ONLY for verified thermal printer VID:PID pairs (blocks ST-Link/CH340!)
    val isVerifiedVendorSpecific = (vendorId to productId) in VERIFIED_VENDOR_SPECIFIC_THERMAL_VID_PIDS
    if (isVerifiedVendorSpecific) {
      val vendorBulkIface =
        interfaces.firstOrNull { iface ->
          iface.interfaceClass == USB_CLASS_VENDOR_SPECIFIC && iface.endpoints.any { it.isBulkOut }
        }
      if (vendorBulkIface != null) {
        val bulkOut = vendorBulkIface.endpoints.first { it.isBulkOut }.address
        val bulkIn = vendorBulkIface.endpoints.firstOrNull { it.isBulkIn }?.address
        return EvaluationResult(
          status = CompatibilityStatus.COMPATIBLE_ESC_POS,
          recommendedDriver = DriverId.ESC_POS,
          matchedInterfaceId = vendorBulkIface.id,
          matchedAlternateSetting = vendorBulkIface.alternateSetting,
          matchedInterfaceClass = vendorBulkIface.interfaceClass,
          bulkOutEndpointAddress = bulkOut,
          bulkInEndpointAddress = bulkIn,
        )
      }
    }

    // 3. Everything else is strictly blocked — NEVER guess or send arbitrary bytes!
    return EvaluationResult(
      status = CompatibilityStatus.INCOMPATIBLE_NO_DRIVER,
      recommendedDriver = null,
      matchedInterfaceId = null,
      matchedAlternateSetting = null,
      matchedInterfaceClass = null,
      bulkOutEndpointAddress = null,
      bulkInEndpointAddress = null,
    )
  }

  fun usbClassLabel(usbClass: Int): String =
    when (usbClass) {
      0x00 -> "Per-Interface (0x00)"
      0x01 -> "Audio (0x01)"
      0x02 -> "CDC Comm (0x02)"
      0x03 -> "HID (0x03)"
      0x07 -> "Printer Class (0x07)"
      0x08 -> "Mass Storage (0x08)"
      0x09 -> "USB Hub (0x09)"
      0x0A -> "CDC Data (0x0A)"
      0x0E -> "Video (0x0E)"
      0xFF -> "Vendor Specific (0xFF)"
      else -> String.format(java.util.Locale.US, "Class 0x%02X", usbClass and 0xFF)
    }
}
