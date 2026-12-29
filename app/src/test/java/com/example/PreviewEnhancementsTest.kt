package com.example

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import com.example.core.AppLanguage
import com.example.core.AppStringsProvider
import com.example.domain.DocumentType
import com.example.domain.PageEditOptions
import com.example.domain.SelectedDocument
import com.example.presentation.PreviewScreen
import com.example.presentation.PreviewState
import com.example.rendering.PageEditor
import com.example.ui.theme.OtgPrintTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h915dp-xxhdpi")
class PreviewEnhancementsTest {

  @get:Rule val composeTestRule = createComposeRule()

  @Test
  fun `page editor applyCrop trims normalized bounds and safely clamps collapsed inputs`() {
    val src = Bitmap.createBitmap(100, 200, Bitmap.Config.ARGB_8888).apply {
      eraseColor(Color.WHITE)
    }
    val cropped = PageEditor.applyCrop(src, leftRatio = 0.2f, topRatio = 0.1f, rightRatio = 0.8f, bottomRatio = 0.6f)
    assertEquals(60, cropped.width)
    assertEquals(100, cropped.height)

    // Invalid collapsed coordinates must clamp safely instead of throwing
    val clamped = PageEditor.applyCrop(src, leftRatio = 0.95f, topRatio = 0.95f, rightRatio = 0.1f, bottomRatio = 0.1f)
    assertTrue(clamped.width >= 4 && clamped.height >= 4)

    src.recycle()
    cropped.recycle()
    clamped.recycle()
  }

  @Test
  fun `preview screen renders thumbnail strip jumps via dialog and toggles crop overlay cleanly`() {
    val pageBmp = Bitmap.createBitmap(120, 160, Bitmap.Config.ARGB_8888).apply {
      eraseColor(Color.WHITE)
      setPixel(60, 80, Color.BLACK)
    }
    val doc =
      SelectedDocument(
        uriString = "file:///cache/multi.pdf",
        displayName = "multi.pdf",
        mimeType = "application/pdf",
        sizeBytes = 4096,
        type = DocumentType.PDF,
        pageCount = 5,
      )
    val previewState =
      mutableStateOf(
        PreviewState(
          pageIndex = 0,
          bitmap = pageBmp,
          cropBaseBitmap = pageBmp,
          thumbnails = (0 until 5).associateWith { pageBmp },
        )
      )
    val editState = mutableStateOf(PageEditOptions.Default)
    var jumpedTo = -1
    var swipeLocked = false
    var cropBaseRequested = false

    fun flushFrames(count: Int = 8) {
      repeat(count) {
        composeTestRule.mainClock.advanceTimeBy(16)
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
      }
    }

    composeTestRule.mainClock.autoAdvance = false
    composeTestRule.setContent {
      OtgPrintTheme(darkTheme = true) {
        PreviewScreen(
          strings = AppStringsProvider.forLanguage(AppLanguage.ENGLISH),
          document = doc,
          previewState = previewState.value,
          onChangePage = { jumpedTo = it },
          onNavigate = {},
          onZoomChanged = { swipeLocked = it },
          pageEdit = editState.value,
          onUpdatePageEdit = { _, transform -> editState.value = transform(editState.value) },
          onLoadCropBase = { cropBaseRequested = true },
        )
      }
    }

    flushFrames(10)
    // Thumbnail strip visible for multi-page doc
    composeTestRule.onNodeWithTag("preview_thumbnail_strip").assertIsDisplayed()
    composeTestRule.onNodeWithTag("preview_thumb_1").assertIsDisplayed().performClick()
    flushFrames(6)
    assertEquals(1, jumpedTo)

    // Jump-to-page picker dialog accepts input and jumps cleanly
    composeTestRule.onNodeWithTag("preview_page_jump_button").assertIsDisplayed().performClick()
    flushFrames(12)
    composeTestRule.onNodeWithTag("jump_page_input", useUnmergedTree = true).assertIsDisplayed()
    composeTestRule.onNodeWithTag("jump_page_input", useUnmergedTree = true).performTextClearance()
    composeTestRule.onNodeWithTag("jump_page_input", useUnmergedTree = true).performTextInput("4")
    flushFrames(6)
    composeTestRule.onNodeWithTag("jump_page_confirm_button", useUnmergedTree = true).performClick()
    flushFrames(10)
    assertEquals(3, jumpedTo)

    // Crop mode opens overlay, requests uncropped base, locks pager swipe, and exits cleanly
    composeTestRule.onNodeWithTag("preview_crop_toggle_button").performClick()
    flushFrames(18)
    assertTrue(cropBaseRequested)
    assertTrue(swipeLocked)
    composeTestRule.onNodeWithTag("preview_crop_overlay").assertIsDisplayed()
    composeTestRule.onNodeWithTag("preview_crop_apply_button").assertIsDisplayed().performClick()
    flushFrames(18)
    assertFalse(swipeLocked)

    // Resetting bitmap reference cleanly before recycle
    composeTestRule.runOnUiThread {
      previewState.value = PreviewState()
      Snapshot.sendApplyNotifications()
    }
    flushFrames(6)
    pageBmp.recycle()
  }
}
