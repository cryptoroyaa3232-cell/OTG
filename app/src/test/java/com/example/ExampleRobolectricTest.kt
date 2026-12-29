package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.database.KnownPrinterEntity
import com.example.database.OtgPrintDatabase
import com.example.database.PrintJobEntity
import com.example.domain.DitherMode
import com.example.domain.PrintConfig
import com.example.drivers.EscPosDriver
import com.example.rendering.MonochromeDitherer
import com.example.rendering.RtlTextRasterizer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36]) // Pinned to SDK 36 for Robolectric 4.16.1 compatibility
class ExampleRobolectricTest {

  @get:Rule val composeTestRule = createAndroidComposeRule<MainActivity>()

  @Test
  fun `app launches in persian rtl showing honest disconnected state and navigates tabs`() {
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("OTG Print").assertIsDisplayed()
    composeTestRule.onNodeWithText("هیچ پرینتری متصل نیست").assertIsDisplayed()

    // Navigate to Devices tab
    composeTestRule.onNodeWithTag("nav_devices").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("دستگاه USB شناسایی نشد").assertIsDisplayed()

    // Navigate to Settings tab and verify 20 standard paper sizes badge
    composeTestRule.onNodeWithTag("nav_settings").performClick()
    composeTestRule.waitForIdle()
    composeTestRule.onNodeWithText("20 اندازه استاندارد").assertIsDisplayed()
  }

  @Test
  fun `room database persists and observes print jobs and known printer profiles`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val db =
      Room.inMemoryDatabaseBuilder(context, OtgPrintDatabase::class.java)
        .allowMainThreadQueries()
        .build()
    try {
      db.printJobDao()
        .insertJob(
          PrintJobEntity(
            documentName = "receipt.pdf",
            documentType = "PDF",
            printerName = "Thermal 80",
            vidPid = "04B8:0E15",
            driverUsed = "ESC/POS",
            paperSizeId = "thermal_80",
            dpi = 203,
            copies = 1,
            pagesPrinted = 1,
            bytesSent = 4096,
            outcome = "SUCCEEDED",
            errorMessage = null,
          )
        )
      val jobs = db.printJobDao().observeRecentJobs().first()
      assertEquals(1, jobs.size)
      assertEquals("receipt.pdf", jobs.first().documentName)

      db.knownPrinterDao()
        .upsertPrinter(
          KnownPrinterEntity(
            vidPid = "04B8:0E15",
            displayName = "Thermal 80",
            manufacturer = "Epson",
            usbClassLabel = "Printer Class (0x07)",
            detectedDriver = "ESC/POS",
            isCompatible = true,
            preferredPaperId = "thermal_58",
          )
        )
      val loaded = db.knownPrinterDao().getPrinter("04B8:0E15")
      assertEquals("thermal_58", loaded?.preferredPaperId)
    } finally {
      db.close()
    }
  }

  @Test
  fun `monochrome ditherer and esc pos rasterizer pack exact binary output`() {
    val bitmap = Bitmap.createBitmap(16, 4, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(Color.WHITE)
    // Draw solid black left half on row 0
    for (x in 0 until 8) {
      bitmap.setPixel(x, 0, Color.BLACK)
    }
    val raster = MonochromeDitherer.toMonochromeRaster(bitmap, DitherMode.THRESHOLD)
    assertEquals(2, raster.widthBytes)
    assertEquals(4, raster.heightPixels)
    assertEquals(0xFF.toByte(), raster.packedBytes[0])
    assertEquals(0x00.toByte(), raster.packedBytes[1])

    val driver = EscPosDriver()
    val encoded = driver.encodePageBitmap(bitmap, PrintConfig(dpi = 203))
    // Must start with GS v 0
    assertEquals(0x1D.toByte(), encoded[0])
    assertEquals(0x76.toByte(), encoded[1])
    assertEquals(0x30.toByte(), encoded[2])
    bitmap.recycle()
  }

  @Test
  fun `rtl text rasterizer produces bitmap with proper dimensions`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val rasterizer = RtlTextRasterizer(context)
    val bmp =
      rasterizer.renderPage(
        text = "سلام دنیا - فاکتور آزمایشی OTG Print\nردیف اول: ۱۲۳۴۵ تومان",
        pageIndex = 0,
        widthPx = 384,
        maxPageHeightPx = 600,
        fillFullHeight = false,
      )
    assertEquals(384, bmp.width)
    assertTrue(bmp.height >= 96)
    bmp.recycle()
  }

  @Test
  fun `page editor applies invert border landscape margin and byte aligned width`() {
    val src = Bitmap.createBitmap(200, 100, Bitmap.Config.ARGB_8888)
    src.eraseColor(Color.WHITE)
    val edited =
      com.example.rendering.PageEditor.applyEdits(
        source = src,
        options =
          com.example.domain.PageEditOptions(
            orientation = com.example.domain.PageOrientation.LANDSCAPE,
            rotationDegrees = 90,
            marginMm = 6,
            invertColors = true,
            showBorder = true,
            showPageNumber = true,
          ),
        paperSize = com.example.domain.PaperSize.ISO_A4,
        dpi = 203,
        pageIndex = 0,
        totalPages = 3,
        maxWidthPx = 800,
      )
    assertEquals(0, edited.width % 8)
    assertTrue(edited.width > edited.height)
    // Inverted background corner must be dark (near black)
    val cornerPixel = edited.getPixel(edited.width - 1, edited.height - 1)
    assertTrue(Color.red(cornerPixel) < 40)
    src.recycle()
    edited.recycle()
  }

  @Test
  fun `page editor auto trims whitespace and stamps header text safely`() {
    val src = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888)
    src.eraseColor(Color.WHITE)
    for (y in 45..74) {
      for (x in 40..79) {
        src.setPixel(x, y, Color.BLACK)
      }
    }
    val trimmed = com.example.rendering.PageEditor.autoTrimWhitespace(src, padPx = 2)
    assertTrue(trimmed.width < src.width && trimmed.height < src.height)

    val edited =
      com.example.rendering.PageEditor.applyEdits(
        source = src,
        options =
          com.example.domain.PageEditOptions(
            autoTrimMargins = true,
            headerText = "فروشگاه مرکزی",
            ditherThreshold = 175,
          ),
        paperSize = com.example.domain.PaperSize.THERMAL_80,
        dpi = 203,
        pageIndex = 0,
        totalPages = 1,
        maxWidthPx = 576,
      )
    assertEquals(0, edited.width % 8)
    assertTrue(edited.height > 120)
    src.recycle()
    trimmed.recycle()
    edited.recycle()
  }

  @Test
  fun `thermal preview outputs pure monochrome pixels and test page generates valid bitmap`() {
    val testBmp =
      com.example.rendering.TestPageGenerator.generateTestPageBitmap(
        paperSize = com.example.domain.PaperSize.THERMAL_80,
        dpi = 203,
      )
    assertEquals(0, testBmp.width % 8)
    assertTrue(testBmp.height >= 520)

    val thermal =
      MonochromeDitherer.renderThermalPreview(
        source = testBmp,
        mode = DitherMode.THRESHOLD,
        threshold = 160,
      )
    assertEquals(testBmp.width, thermal.width)
    assertEquals(testBmp.height, thermal.height)
    val samplePixel = thermal.getPixel(thermal.width / 2, 1)
    assertTrue(samplePixel == Color.BLACK || samplePixel == Color.WHITE)
    testBmp.recycle()
    thermal.recycle()
  }

  @Test
  fun `document renderer decodes local cached image and reports missing file clearly`() = runTest {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val renderer = com.example.rendering.DocumentRenderer(context)
    val file = com.example.rendering.TestPageGenerator.generateTestPageFile(
      context = context,
      paperSize = com.example.domain.PaperSize.THERMAL_58,
      dpi = 203,
    )
    val doc =
      com.example.domain.SelectedDocument(
        uriString = android.net.Uri.fromFile(file).toString(),
        displayName = file.name,
        mimeType = "image/png",
        type = com.example.domain.DocumentType.IMAGE,
        sizeBytes = file.length(),
        pageCount = 1,
      )
    val rendered = renderer.renderPage(doc, pageIndex = 0, paperSize = com.example.domain.PaperSize.THERMAL_58, dpi = 203)
    assertTrue("Expected image render success, got: ${rendered.exceptionOrNull()}", rendered.isSuccess)
    val bmp = rendered.getOrThrow()
    assertEquals(0, bmp.width % 8)
    bmp.recycle()

    // Deleting cached local file must yield a descriptive failure instead of crashing
    assertTrue(file.delete())
    val missing = renderer.renderPage(doc, pageIndex = 0, paperSize = com.example.domain.PaperSize.THERMAL_58, dpi = 203)
    assertTrue("Expected failure for deleted cache file", missing.isFailure)
    assertTrue(missing.exceptionOrNull()?.message?.contains("missing", ignoreCase = true) == true)
  }
}
