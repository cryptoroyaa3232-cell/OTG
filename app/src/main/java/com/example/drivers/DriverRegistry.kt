package com.example.drivers

import com.example.domain.DriverDescriptor
import com.example.domain.DriverId
import com.example.domain.UsbDeviceInfo

object DriverRegistry {
  private val escPosDriver = EscPosDriver()
  private val usbClassDriver = UsbPrinterClassDriver(escPosDriver)

  val allDescriptors: List<DriverDescriptor> =
    listOf(
      DriverDescriptor(
        id = DriverId.ESC_POS,
        nameFa = "ESC/POS (پرینترهای حرارتی)",
        nameEn = "ESC/POS (Thermal Printers)",
        summaryFa = "رسترسازی سیاه‌وسفید GS v 0، پشتیبانی کامل متن فارسی RTL و برش خودکار.",
        summaryEn = "GS v 0 monochrome raster output with Persian RTL text rasterization and optional cut.",
        isImplemented = true,
      ),
      DriverDescriptor(
        id = DriverId.USB_PRINTER_CLASS,
        nameFa = "USB Printer Class (0x07)",
        nameEn = "USB Printer Class (0x07)",
        summaryFa = "ارسال مستقیم Bulk OUT روی رابط استاندارد کلاس 0x07 برای دستگاه‌های سازگار.",
        summaryEn = "Standard Class 0x07 Bulk OUT transport for compatible raw-raster printers.",
        isImplemented = true,
      ),
      DriverDescriptor(
        id = DriverId.PCL,
        nameFa = "HP PCL",
        nameEn = "HP PCL",
        summaryFa = "در معماری ثبت شده؛ هنوز پیاده‌سازی و آزمایش نشده است.",
        summaryEn = "Architectural placeholder; not implemented or tested yet.",
        isImplemented = false,
      ),
      DriverDescriptor(
        id = DriverId.POSTSCRIPT,
        nameFa = "PostScript",
        nameEn = "PostScript",
        summaryFa = "در معماری ثبت شده؛ هنوز پیاده‌سازی و آزمایش نشده است.",
        summaryEn = "Architectural placeholder; not implemented or tested yet.",
        isImplemented = false,
      ),
      DriverDescriptor(
        id = DriverId.ZPL,
        nameFa = "Zebra ZPL",
        nameEn = "Zebra ZPL",
        summaryFa = "در معماری ثبت شده؛ هنوز پیاده‌سازی و آزمایش نشده است.",
        summaryEn = "Architectural placeholder; not implemented or tested yet.",
        isImplemented = false,
      ),
      DriverDescriptor(
        id = DriverId.EPL,
        nameFa = "Eltron EPL",
        nameEn = "Eltron EPL",
        summaryFa = "در معماری ثبت شده؛ هنوز پیاده‌سازی و آزمایش نشده است.",
        summaryEn = "Architectural placeholder; not implemented or tested yet.",
        isImplemented = false,
      ),
      DriverDescriptor(
        id = DriverId.CPCL,
        nameFa = "CPCL (موبایل/لیبل)",
        nameEn = "CPCL (Mobile/Label)",
        summaryFa = "در معماری ثبت شده؛ هنوز پیاده‌سازی و آزمایش نشده است.",
        summaryEn = "Architectural placeholder; not implemented or tested yet.",
        isImplemented = false,
      ),
    )

  fun resolveDriver(device: UsbDeviceInfo, preference: DriverId): PrintDriver? {
    if (!device.isCompatible) return null
    val effectiveId =
      when (preference) {
        DriverId.AUTO -> device.recommendedDriver ?: return null
        DriverId.ESC_POS -> DriverId.ESC_POS
        DriverId.USB_PRINTER_CLASS -> DriverId.USB_PRINTER_CLASS
        else -> return UnimplementedProtocolDriver(preference)
      }
    return when (effectiveId) {
      DriverId.ESC_POS -> escPosDriver
      DriverId.USB_PRINTER_CLASS -> usbClassDriver
      else -> null
    }
  }
}
