package com.example

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.example.core.AppLanguage
import com.example.core.AppStringsProvider
import com.example.domain.CompatibilityStatus
import com.example.domain.DriverId
import com.example.domain.PrintJobProgress
import com.example.domain.PrintStage
import com.example.domain.UsbDeviceInfo
import com.example.domain.UsbEndpointInfo
import com.example.domain.UsbInterfaceInfo
import com.example.presentation.PrintStatusScreen
import com.example.ui.theme.OtgPrintTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class OtgTransferVisualizerTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun `otg card stays visible on idle hides sheet until printing and animates safely in rtl and ltr`() {
    val bmp = Bitmap.createBitmap(64, 96, Bitmap.Config.ARGB_8888).apply {
      eraseColor(Color.WHITE)
      setPixel(32, 48, Color.BLACK)
    }
    val progressState = mutableStateOf(PrintJobProgress(stage = PrintStage.IDLE))
    val layoutDirState = mutableStateOf(LayoutDirection.Rtl)
    val bitmapState = mutableStateOf<Bitmap?>(bmp)
    val deviceState = mutableStateOf<UsbDeviceInfo?>(null)
    var openedDevices = false
    var requestedPerm = false

    val sampleBulkOut = UsbEndpointInfo(0x01, type = 2, direction = 0, maxPacketSize = 64, isBulkOut = true, isBulkIn = false)
    val compatibleNoPerm =
      UsbDeviceInfo(
        systemDeviceName = "/dev/bus/usb/001/002",
        displayName = "TM-T20II",
        manufacturerName = "Epson",
        productName = "TM-T20II",
        vendorId = 0x04B8,
        productId = 0x0E15,
        deviceClass = 0x00,
        deviceSubclass = 0x00,
        deviceProtocol = 0x00,
        hasPermission = false,
        interfaces = listOf(UsbInterfaceInfo(0, 0, 0x07, 0x01, 0x02, listOf(sampleBulkOut))),
        compatibility = CompatibilityStatus.COMPATIBLE_ESC_POS,
        recommendedDriver = DriverId.ESC_POS,
        matchedInterfaceId = 0,
        matchedAlternateSetting = 0,
        matchedInterfaceClass = 0x07,
        bulkOutEndpointAddress = 0x01,
        bulkInEndpointAddress = null,
      )

    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.setContent {
      OtgPrintTheme(darkTheme = true) {
        CompositionLocalProvider(LocalLayoutDirection provides layoutDirState.value) {
          PrintStatusScreen(
            strings = AppStringsProvider.forLanguage(AppLanguage.PERSIAN),
            language = AppLanguage.PERSIAN,
            progress = progressState.value,
            canRetry = true,
            onCancel = {},
            onRetry = {},
            previewBitmap = bitmapState.value,
            printerLabel = "XP-58",
            activeDevice = deviceState.value,
            onOpenDevices = { openedDevices = true },
            onRequestPermission = { requestedPerm = true },
          )
        }
      }
    }

    // Idle disconnected state: card is ALWAYS visible, traveling paper sheet is hidden
    repeat(10) { composeTestRule.mainClock.advanceTimeBy(16) }
    composeTestRule.onNodeWithTag("otg_transfer_visualizer").assertIsDisplayed()
    composeTestRule.onNodeWithTag("otg_transfer_sheet", useUnmergedTree = true).assertDoesNotExist()
    composeTestRule.onNodeWithTag("otg_open_devices_button").assertIsDisplayed().performClick()
    assertTrue(openedDevices)

    // Attach real compatible device without permission -> permission action + expandable technical details
    composeTestRule.runOnUiThread {
      deviceState.value = compatibleNoPerm
      Snapshot.sendApplyNotifications()
    }
    repeat(16) { composeTestRule.mainClock.advanceTimeBy(16) }
    composeTestRule.onNodeWithText("04B8:0E15").assertIsDisplayed()
    composeTestRule.onNodeWithTag("otg_request_permission_button").assertIsDisplayed().performClick()
    assertTrue(requestedPerm)
    composeTestRule.onNodeWithTag("otg_details_toggle").performClick()
    repeat(24) { composeTestRule.mainClock.advanceTimeBy(16) }
    composeTestRule.onNodeWithTag("otg_technical_details").assertIsDisplayed()
    composeTestRule.onNodeWithText("ESC/POS").assertIsDisplayed()

    // Collapse details and start active transfer in RTL
    composeTestRule.onNodeWithTag("otg_details_toggle").performClick()
    repeat(20) { composeTestRule.mainClock.advanceTimeBy(16) }
    composeTestRule.runOnUiThread {
      deviceState.value = compatibleNoPerm.copy(hasPermission = true)
      progressState.value =
        PrintJobProgress(
          stage = PrintStage.TRANSFERRING,
          currentPage = 1,
          totalPages = 3,
          currentCopy = 1,
          totalCopies = 1,
          bytesSent = 2048,
          totalBytes = 8192,
        )
      Snapshot.sendApplyNotifications()
    }
    repeat(40) { composeTestRule.mainClock.advanceTimeBy(16) }
    val activeNode = composeTestRule.onNodeWithTag("otg_transfer_visualizer")
    val bounds = activeNode.fetchSemanticsNode().boundsInRoot
    assertTrue("Expected positive height, got $bounds", bounds.height > 80f)
    activeNode.assertIsDisplayed()
    val rtlSheetBounds = composeTestRule.onNodeWithTag("otg_transfer_sheet", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    assertTrue(
      "Expected RTL sheet inside visualizer bounds: sheet=$rtlSheetBounds viz=$bounds",
      rtlSheetBounds.left >= bounds.left - 8f && rtlSheetBounds.right <= bounds.right + 8f,
    )

    // Switch to LTR and fallback null Bitmap safely
    composeTestRule.runOnUiThread {
      layoutDirState.value = LayoutDirection.Ltr
      bitmapState.value = null
      progressState.value = progressState.value.copy(stage = PrintStage.FAILED, errorMessage = "USB pipe closed")
      Snapshot.sendApplyNotifications()
    }
    repeat(30) { composeTestRule.mainClock.advanceTimeBy(16) }
    val ltrVizBounds = composeTestRule.onNodeWithTag("otg_transfer_visualizer").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
    val ltrSheetBounds = composeTestRule.onNodeWithTag("otg_transfer_sheet", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
    assertTrue(
      "Expected LTR sheet inside visualizer bounds: sheet=$ltrSheetBounds viz=$ltrVizBounds",
      ltrSheetBounds.left >= ltrVizBounds.left - 8f && ltrSheetBounds.right <= ltrVizBounds.right + 8f,
    )

    // Completed state should keep caller's bitmap unrecycled
    composeTestRule.runOnUiThread {
      bitmapState.value = bmp
      progressState.value = progressState.value.copy(stage = PrintStage.COMPLETED, errorMessage = null, bytesSent = 8192)
      Snapshot.sendApplyNotifications()
    }
    repeat(30) { composeTestRule.mainClock.advanceTimeBy(16) }
    composeTestRule.onNodeWithTag("otg_transfer_visualizer").assertIsDisplayed()
    assertFalse(bmp.isRecycled)

    bmp.recycle()
  }
}
