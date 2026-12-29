package com.example.presentation

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.AppStrings
import com.example.ui.theme.LocalStatusColors
import com.example.ui.theme.MonoDataStyle
import kotlin.math.roundToInt

/**
 * Pure helper converting Persian/Arabic-Indic/English digits into a valid 1-based page number.
 */
fun parseJumpPageInput(raw: String, totalPages: Int): Int? {
  if (totalPages <= 0) return null
  val normalized =
    raw.trim()
      .map { ch ->
        when (ch) {
          in '۰'..'۹' -> ('0' + (ch - '۰'))
          in '٠'..'٩' -> ('0' + (ch - '٠'))
          else -> ch
        }
      }
      .joinToString("")
  val parsed = normalized.toIntOrNull() ?: return null
  return if (parsed in 1..totalPages) parsed else null
}

/**
 * Compact horizontal thumbnail strip shown automatically for multi-page documents.
 * Requests thumbnails lazily on demand and scrolls smoothly to keep the active page visible.
 */
@Composable
fun PreviewThumbnailStrip(
  pageCount: Int,
  currentPage: Int,
  thumbnails: Map<Int, Bitmap>,
  onRequestThumbnail: (Int) -> Unit,
  onSelectPage: (Int) -> Unit,
  modifier: Modifier = Modifier,
) {
  val listState = rememberLazyListState()
  val haptics = LocalHapticFeedback.current
  val statusColors = LocalStatusColors.current

  LaunchedEffect(currentPage, pageCount) {
    if (pageCount > 1 && currentPage in 0 until pageCount) {
      listState.animateScrollToItem(index = (currentPage - 1).coerceAtLeast(0))
    }
  }

  LazyRow(
    state = listState,
    modifier = modifier.fillMaxWidth().testTag("preview_thumbnail_strip"),
    contentPadding = PaddingValues(horizontal = 2.dp),
    horizontalArrangement = Arrangement.spacedBy(8.dp),
  ) {
    items(count = pageCount, key = { it }) { pageIdx ->
      val selected = pageIdx == currentPage
      val thumb = thumbnails[pageIdx]?.takeIf { !it.isRecycled }
      LaunchedEffect(pageIdx) {
        if (thumb == null) onRequestThumbnail(pageIdx)
      }
      val borderColor by
        animateColorAsState(
          targetValue =
            if (selected) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.outlineVariant,
          animationSpec = spring(dampingRatio = 0.8f, stiffness = Spring.StiffnessMedium),
          label = "thumb_border",
        )

      Surface(
        modifier =
          Modifier.width(48.dp)
            .height(62.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(
              role = Role.Button,
              onClick = {
                if (!selected) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onSelectPage(pageIdx)
              },
            )
            .testTag("preview_thumb_$pageIdx"),
        shape = RoundedCornerShape(10.dp),
        color = if (statusColors.isDark) Color(0xFF141B17) else Color.White,
        border = BorderStroke(if (selected) 2.dp else 1.dp, borderColor),
      ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
          if (thumb != null) {
            Image(
              bitmap = thumb.asImageBitmap(),
              contentDescription = "Page ${pageIdx + 1}",
              contentScale = ContentScale.Crop,
              modifier = Modifier.fillMaxSize(),
            )
          } else {
            CircularProgressIndicator(
              strokeWidth = 1.5.dp,
              modifier = Modifier.size(16.dp),
              color = MaterialTheme.colorScheme.primary.copy(alpha = 0.7f),
            )
          }
          Surface(
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp),
            shape = RoundedCornerShape(50),
            color =
              if (selected) MaterialTheme.colorScheme.primary
              else Color.Black.copy(alpha = 0.62f),
          ) {
            Text(
              text = "${pageIdx + 1}",
              style = MonoDataStyle.copy(fontSize = MaterialTheme.typography.labelSmall.fontSize),
              color = if (selected) MaterialTheme.colorScheme.onPrimary else Color.White,
              modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
            )
          }
        }
      }
    }
  }
}

/**
 * Clean Material 3 jump-to-page picker dialog supporting English/Persian numerals and quick slider.
 */
@Composable
fun JumpToPageDialog(
  strings: AppStrings,
  totalPages: Int,
  currentPage: Int,
  onJump: (Int) -> Unit,
  onDismiss: () -> Unit,
) {
  var input by remember(currentPage) { mutableStateOf((currentPage + 1).toString()) }
  val parsed = parseJumpPageInput(input, totalPages)
  val isError = input.isNotBlank() && parsed == null

  AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(strings.jumpToPageTitle) },
    text = {
      Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
          value = input,
          onValueChange = { input = it.take(5) },
          singleLine = true,
          label = { Text(strings.jumpToPageHint(totalPages)) },
          isError = isError,
          supportingText =
            if (isError) {
              { Text(strings.jumpToPageInvalid(totalPages)) }
            } else null,
          keyboardOptions =
            KeyboardOptions(
              keyboardType = KeyboardType.Number,
              imeAction = ImeAction.Go,
            ),
          keyboardActions =
            KeyboardActions(
              onGo = {
                if (parsed != null) {
                  onJump(parsed - 1)
                  onDismiss()
                }
              }
            ),
          modifier = Modifier.fillMaxWidth().testTag("jump_page_input"),
        )
        if (totalPages > 1) {
          Slider(
            value = (parsed ?: (currentPage + 1)).toFloat(),
            onValueChange = { v -> input = v.roundToInt().coerceIn(1, totalPages).toString() },
            valueRange = 1f..totalPages.toFloat(),
            modifier = Modifier.fillMaxWidth().testTag("jump_page_slider"),
          )
          Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
          ) {
            Text("1", style = MonoDataStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("$totalPages", style = MonoDataStyle, color = MaterialTheme.colorScheme.onSurfaceVariant)
          }
        }
      }
    },
    confirmButton = {
      Button(
        onClick = {
          if (parsed != null) {
            onJump(parsed - 1)
            onDismiss()
          }
        },
        enabled = parsed != null,
        modifier = Modifier.testTag("jump_page_confirm_button"),
      ) {
        Text(strings.jumpToPageGo)
      }
    },
    dismissButton = {
      TextButton(onClick = onDismiss) { Text(strings.cancel) }
    },
  )
}
