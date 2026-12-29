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
import androidx.compose.ui.unit.LayoutDirection
import com.example.core.AppLanguage
import com.example.core.AppStringsProvider
import com.example.domain.PrintJobProgress
import com.example.domain.PrintStage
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
  fun `transfer visualizer hides on idle and renders safely across active and terminal stages`() {
    val bmp = Bitmap.createBitmap(64, 96, Bitmap.Config.ARGB_8888).apply {
      eraseColor(Color.WHITE)
      setPixel(32, 48, Color.BLACK)
    }
    val progressState = mutableStateOf(PrintJobProgress(stage = PrintStage.IDLE))
    val layoutDirState = mutableStateOf(LayoutDirection.Rtl)
    val bitmapState = mutableStateOf<Bitmap?>(bmp)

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
          )
        }
      }
    }

    repeat(10) { composeTestRule.mainClock.advanceTimeBy(16) }
    composeTestRule.onNodeWithTag("otg_transfer_visualizer").assertDoesNotExist()

    // Active transferring state with real preview Bitmap in RTL
    composeTestRule.runOnUiThread {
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

    // Switch to LTR and fallback null Bitmap safely
    composeTestRule.runOnUiThread {
      layoutDirState.value = LayoutDirection.Ltr
      bitmapState.value = null
      progressState.value = progressState.value.copy(stage = PrintStage.FAILED, errorMessage = "USB pipe closed")
      Snapshot.sendApplyNotifications()
    }
    repeat(30) { composeTestRule.mainClock.advanceTimeBy(16) }
    composeTestRule.onNodeWithTag("otg_transfer_visualizer").assertIsDisplayed()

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
