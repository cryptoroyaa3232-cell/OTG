package com.example

import com.example.domain.CompatibilityEvaluator
import com.example.domain.CompatibilityStatus
import com.example.domain.DriverId
import com.example.domain.PageRangeParser
import com.example.domain.PaperSize
import com.example.domain.PrintConfig
import com.example.domain.UsbEndpointInfo
import com.example.domain.UsbInterfaceInfo
import com.example.drivers.DriverRegistry
import com.example.drivers.EscPosDriver
import com.example.drivers.UnimplementedProtocolDriver
import com.example.rendering.DocumentRenderer
import java.nio.charset.Charset
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OtgPrintUnitTest {

  @Test
  fun `paper sizes include exactly 20 standard byte-aligned presets and exact mm labels`() {
    assertEquals(20, PaperSize.allPresets.size)
    PaperSize.allPresets.forEach { size ->
      val w203 = size.widthPixels(203)
      val w300 = size.widthPixels(300)
      assertTrue("${size.id} width@203 must be multiple of 8", w203 % 8 == 0 && w203 >= 64)
      assertTrue("${size.id} width@300 must be multiple of 8", w300 % 8 == 0 && w300 >= 64)
      assertTrue("${size.id} height@203 must be positive", size.heightPixels(203) >= 64)
    }
    assertEquals(384, PaperSize.THERMAL_58.widthPixels(203))
    assertEquals(576, PaperSize.THERMAL_80.widthPixels(203))
    assertEquals("215.9×279.4 mm", PaperSize.US_LETTER.dimensionsMmLabel())
    assertEquals("210×297 mm", PaperSize.ISO_A4.dimensionsMmLabel())
  }

  @Test
  fun `page range parser handles english persian digits and rejects blank custom range`() {
    val all = PageRangeParser.parse("", totalPages = 5, printAll = true)
    assertEquals(PageRangeParser.ParseResult.Valid(listOf(0, 1, 2, 3, 4)), all)

    val mixed = PageRangeParser.parse("۱-۳، 5, 2", totalPages = 6, printAll = false)
    assertEquals(PageRangeParser.ParseResult.Valid(listOf(0, 1, 2, 4)), mixed)

    // Regression: custom mode with blank range MUST be Invalid, not silently print all pages
    assertTrue(PageRangeParser.parse("", 5, false) is PageRangeParser.ParseResult.Invalid)
    assertTrue(PageRangeParser.parse("0-2", 5, false) is PageRangeParser.ParseResult.Invalid)
    assertTrue(PageRangeParser.parse("4-2", 5, false) is PageRangeParser.ParseResult.Invalid)
    assertTrue(PageRangeParser.parse("1-9", 5, false) is PageRangeParser.ParseResult.Invalid)
    assertTrue(PageRangeParser.parse("abc", 5, false) is PageRangeParser.ParseResult.Invalid)
  }

  @Test
  fun `compatibility evaluator prevents false positives on laser printers and STM32 or CH340 devices`() {
    val bulkOut = UsbEndpointInfo(0x01, type = 2, direction = 0, maxPacketSize = 64, isBulkOut = true, isBulkIn = false)
    val bulkIn = UsbEndpointInfo(0x82, type = 2, direction = 128, maxPacketSize = 64, isBulkOut = false, isBulkIn = true)

    val printerIface = UsbInterfaceInfo(1, 0, interfaceClass = 0x07, interfaceSubclass = 0x01, interfaceProtocol = 0x02, listOf(bulkOut, bulkIn))

    // Regression: Canon MF3010 (04A9:2759, UFR II LT/CAPT) and HP LaserJet 5800 must be strictly blocked!
    val mf3010 = CompatibilityEvaluator.evaluate(0x04A9, 0x2759, "MF3010", listOf(printerIface))
    assertEquals(CompatibilityStatus.INCOMPATIBLE_NO_DRIVER, mf3010.status)
    assertNull(mf3010.recommendedDriver)

    val laser5800 = CompatibilityEvaluator.evaluate(0x03F0, 0x1234, "LaserJet 5800", listOf(printerIface))
    assertEquals(CompatibilityStatus.INCOMPATIBLE_NO_DRIVER, laser5800.status)
    assertNull(laser5800.recommendedDriver)

    // Generic Class 0x07 printer without proprietary vendor/model pattern -> USB Printer Class
    val sharp = CompatibilityEvaluator.evaluate(0x04DD, 0x9999, "Sharp MX-2640", listOf(printerIface))
    assertEquals(CompatibilityStatus.COMPATIBLE_USB_PRINTER_CLASS, sharp.status)
    assertEquals(DriverId.USB_PRINTER_CLASS, sharp.recommendedDriver)
    assertEquals(1, sharp.matchedInterfaceId)
    assertEquals(0x07, sharp.matchedInterfaceClass)

    // Epson TM-T20II thermal printer -> ESC/POS
    val epsonResult = CompatibilityEvaluator.evaluate(0x04B8, 0x0E15, "TM-T20II", listOf(printerIface))
    assertEquals(CompatibilityStatus.COMPATIBLE_ESC_POS, epsonResult.status)
    assertEquals(DriverId.ESC_POS, epsonResult.recommendedDriver)

    // Regression: STM32 ST-Link debugger (0x0483:0x3748) & CH340 USB-serial (0x1A86:0x7523) Vendor-Specific MUST BE BLOCKED!
    val vendorIface = UsbInterfaceInfo(0, 0, interfaceClass = 0xFF, interfaceSubclass = 0x00, interfaceProtocol = 0x00, listOf(bulkOut, bulkIn))
    val stLink = CompatibilityEvaluator.evaluate(0x0483, 0x3748, "STM32 STLink", listOf(vendorIface))
    assertEquals(CompatibilityStatus.INCOMPATIBLE_NO_DRIVER, stLink.status)
    assertNull(stLink.recommendedDriver)

    val ch340 = CompatibilityEvaluator.evaluate(0x1A86, 0x7523, "USB Serial", listOf(vendorIface))
    assertEquals(CompatibilityStatus.INCOMPATIBLE_NO_DRIVER, ch340.status)

    // Known exact thermal VID:PID (Winbond POS-58 0x0416:0x5011) Vendor-Specific -> accepted
    val pos58 = CompatibilityEvaluator.evaluate(0x0416, 0x5011, "POS-58", listOf(vendorIface))
    assertEquals(CompatibilityStatus.COMPATIBLE_ESC_POS, pos58.status)
  }

  @Test
  fun `aspect ratio helper clamps tall receipts without squashing`() {
    val (w, h) = DocumentRenderer.fitWithinBoundsPreservingAspect(500f, 5000f, targetWidthPx = 576, maxHeightPx = 3200)
    assertEquals(3200, h)
    // Original aspect is 1:10, so width must scale down proportionally (~320px), NOT stay 576px!
    assertEquals(320, w)
    assertTrue(w % 8 == 0)
  }

  @Test
  fun `text decoder supports UTF-8 BOM UTF-16LE BOM and Windows-1256 Persian fallback`() {
    val persian = "سلام دنیا"
    val utf8Bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + persian.toByteArray(Charsets.UTF_8)
    assertEquals(persian, DocumentRenderer.decodeTextBytes(utf8Bom))

    val utf16LeBom = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + persian.toByteArray(Charset.forName("UTF-16LE"))
    assertEquals(persian, DocumentRenderer.decodeTextBytes(utf16LeBom))

    val win1256Persian = "سلام و چاپ پنج" // Uses Windows-1256 native bytes including پ (0x81) and چ (0x8D)
    val win1256Bytes = win1256Persian.toByteArray(Charset.forName("windows-1256"))
    assertEquals(win1256Persian, DocumentRenderer.decodeTextBytes(win1256Bytes))
  }

  @Test
  fun `esc pos driver generates valid init raster header feed and cut bytes`() {
    val driver = EscPosDriver()
    val cfg = PrintConfig(feedLines = 4, autoCut = true)
    assertArrayEquals(byteArrayOf(0x1B, 0x40), driver.buildInitBytes(cfg))
    assertArrayEquals(
      byteArrayOf(0x1D, 0x76, 0x30, 0x00, 0x30, 0x00, 0x80.toByte(), 0x00),
      EscPosDriver.buildRasterHeader(widthBytes = 48, heightRows = 128),
    )
    assertArrayEquals(
      byteArrayOf(0x1B, 0x64, 0x04, 0x1D, 0x56, 0x42, 0x00),
      driver.buildFinishBytes(cfg),
    )
  }

  @Test
  fun `unimplemented protocols are explicitly flagged not implemented`() {
    val unimplementedIds = listOf(DriverId.PCL, DriverId.POSTSCRIPT, DriverId.ZPL, DriverId.EPL, DriverId.CPCL)
    unimplementedIds.forEach { id ->
      val descriptor = DriverRegistry.allDescriptors.first { it.id == id }
      assertFalse("${id.label} must not be marked implemented", descriptor.isImplemented)
      val stub = UnimplementedProtocolDriver(id)
      assertFalse(stub.isImplemented)
      var threw = false
      try {
        stub.buildInitBytes(PrintConfig())
      } catch (_: UnsupportedOperationException) {
        threw = true
      }
      assertTrue("${id.label} stub must throw UnsupportedOperationException", threw)
    }
  }

  @Test
  fun `jump to page parser handles english persian arabic digits and rejects invalid input`() {
    assertEquals(3, com.example.presentation.parseJumpPageInput("3", totalPages = 8))
    assertEquals(5, com.example.presentation.parseJumpPageInput(" ۵ ", totalPages = 8))
    assertEquals(7, com.example.presentation.parseJumpPageInput("٧", totalPages = 8))
    assertNull(com.example.presentation.parseJumpPageInput("0", totalPages = 8))
    assertNull(com.example.presentation.parseJumpPageInput("9", totalPages = 8))
    assertNull(com.example.presentation.parseJumpPageInput("abc", totalPages = 8))
    assertNull(com.example.presentation.parseJumpPageInput("", totalPages = 8))
  }

  @Test
  fun `page edit crop helpers detect crop and reset only crop bounds`() {
    val edited =
      com.example.domain.PageEditOptions(
        rotationDegrees = 90,
        brightness = 12,
        cropLeft = 0.1f,
        cropTop = 0.2f,
        cropRight = 0.9f,
        cropBottom = 0.8f,
      )
    assertTrue(edited.hasCrop)
    val cleared = edited.resetCrop()
    assertFalse(cleared.hasCrop)
    assertEquals(90, cleared.rotationDegrees)
    assertEquals(12, cleared.brightness)
  }
}
