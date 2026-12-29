package com.example.presentation

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.min

/** Normalized crop bounds (0f..1f) aligned with source bitmap pixels. */
data class CropRect(
  val left: Float = 0f,
  val top: Float = 0f,
  val right: Float = 1f,
  val bottom: Float = 1f,
)

private enum class CropDragHandle {
  NONE,
  TOP_LEFT,
  TOP_RIGHT,
  BOTTOM_LEFT,
  BOTTOM_RIGHT,
  LEFT,
  RIGHT,
  TOP,
  BOTTOM,
  MOVE,
}

/**
 * Interactive drag-to-crop overlay anchored strictly to the fitted bitmap bounds inside the viewport.
 * Supports dragging all 4 corners, 4 edges, and moving the whole crop box smoothly with safe min size.
 */
@Composable
fun InteractiveCropOverlay(
  bitmap: Bitmap,
  cropRect: CropRect,
  onCropChange: (CropRect) -> Unit,
  modifier: Modifier = Modifier,
) {
  val accent = MaterialTheme.colorScheme.primary
  var activeHandle by remember { mutableStateOf(CropDragHandle.NONE) }
  var currentCrop by remember(cropRect) { mutableStateOf(cropRect) }

  Box(modifier = modifier.fillMaxSize().testTag("preview_crop_overlay")) {
    Image(
      bitmap = bitmap.asImageBitmap(),
      contentDescription = null,
      contentScale = ContentScale.Fit,
      modifier = Modifier.fillMaxSize(),
    )

    Canvas(
      modifier =
        Modifier.fillMaxSize()
          .pointerInput(bitmap.width, bitmap.height) {
            detectDragGestures(
              onDragStart = { startPos ->
                val imgRect =
                  computeFittedRect(
                    containerW = size.width.toFloat(),
                    containerH = size.height.toFloat(),
                    bitmapW = bitmap.width.toFloat(),
                    bitmapH = bitmap.height.toFloat(),
                  )
                activeHandle = detectHandle(startPos, imgRect, currentCrop, hitRadius = 34.dp.toPx())
              },
              onDragEnd = { activeHandle = CropDragHandle.NONE },
              onDragCancel = { activeHandle = CropDragHandle.NONE },
              onDrag = { change, dragAmount ->
                if (activeHandle == CropDragHandle.NONE) return@detectDragGestures
                change.consume()
                val imgRect =
                  computeFittedRect(
                    containerW = size.width.toFloat(),
                    containerH = size.height.toFloat(),
                    bitmapW = bitmap.width.toFloat(),
                    bitmapH = bitmap.height.toFloat(),
                  )
                val dx = dragAmount.x / imgRect.width.coerceAtLeast(1f)
                val dy = dragAmount.y / imgRect.height.coerceAtLeast(1f)
                val updated = applyHandleDrag(currentCrop, activeHandle, dx, dy)
                currentCrop = updated
                onCropChange(updated)
              },
            )
          },
    ) {
      val imgRect =
        computeFittedRect(
          containerW = size.width,
          containerH = size.height,
          bitmapW = bitmap.width.toFloat(),
          bitmapH = bitmap.height.toFloat(),
        )
      val cLeft = imgRect.left + currentCrop.left * imgRect.width
      val cTop = imgRect.top + currentCrop.top * imgRect.height
      val cRight = imgRect.left + currentCrop.right * imgRect.width
      val cBottom = imgRect.top + currentCrop.bottom * imgRect.height
      val cW = (cRight - cLeft).coerceAtLeast(1f)
      val cH = (cBottom - cTop).coerceAtLeast(1f)

      // Translucent scrim outside the active crop rectangle (4 strips over the fitted image)
      val scrim = Color(0x9E000000)
      drawRect(scrim, topLeft = Offset(imgRect.left, imgRect.top), size = Size(imgRect.width, (cTop - imgRect.top).coerceAtLeast(0f)))
      drawRect(scrim, topLeft = Offset(imgRect.left, cBottom), size = Size(imgRect.width, (imgRect.bottom - cBottom).coerceAtLeast(0f)))
      drawRect(scrim, topLeft = Offset(imgRect.left, cTop), size = Size((cLeft - imgRect.left).coerceAtLeast(0f), cH))
      drawRect(scrim, topLeft = Offset(cRight, cTop), size = Size((imgRect.right - cRight).coerceAtLeast(0f), cH))

      // Subtle rule-of-thirds guides inside active box
      val guideColor = Color.White.copy(alpha = 0.45f)
      val guideW = 1.dp.toPx()
      for (i in 1..2) {
        val gx = cLeft + cW * (i / 3f)
        val gy = cTop + cH * (i / 3f)
        drawLine(guideColor, Offset(gx, cTop), Offset(gx, cBottom), strokeWidth = guideW)
        drawLine(guideColor, Offset(cLeft, gy), Offset(cRight, gy), strokeWidth = guideW)
      }

      // Outer crop frame border
      drawRect(
        color = accent,
        topLeft = Offset(cLeft, cTop),
        size = Size(cW, cH),
        style = Stroke(width = 2.dp.toPx()),
      )

      // Bold phosphor-green corner L-brackets
      val arm = min(24.dp.toPx(), min(cW, cH) * 0.35f)
      val stroke = 4.dp.toPx()
      // Top-left
      drawLine(accent, Offset(cLeft, cTop), Offset(cLeft + arm, cTop), stroke, cap = StrokeCap.Round)
      drawLine(accent, Offset(cLeft, cTop), Offset(cLeft, cTop + arm), stroke, cap = StrokeCap.Round)
      // Top-right
      drawLine(accent, Offset(cRight, cTop), Offset(cRight - arm, cTop), stroke, cap = StrokeCap.Round)
      drawLine(accent, Offset(cRight, cTop), Offset(cRight, cTop + arm), stroke, cap = StrokeCap.Round)
      // Bottom-left
      drawLine(accent, Offset(cLeft, cBottom), Offset(cLeft + arm, cBottom), stroke, cap = StrokeCap.Round)
      drawLine(accent, Offset(cLeft, cBottom), Offset(cLeft, cBottom - arm), stroke, cap = StrokeCap.Round)
      // Bottom-right
      drawLine(accent, Offset(cRight, cBottom), Offset(cRight - arm, cBottom), stroke, cap = StrokeCap.Round)
      drawLine(accent, Offset(cRight, cBottom), Offset(cRight, cBottom - arm), stroke, cap = StrokeCap.Round)

      // Mid-edge grip bars
      val barHalf = min(14.dp.toPx(), min(cW, cH) * 0.18f)
      val midX = cLeft + cW / 2f
      val midY = cTop + cH / 2f
      drawLine(Color.White, Offset(midX - barHalf, cTop), Offset(midX + barHalf, cTop), 3.dp.toPx(), StrokeCap.Round)
      drawLine(Color.White, Offset(midX - barHalf, cBottom), Offset(midX + barHalf, cBottom), 3.dp.toPx(), StrokeCap.Round)
      drawLine(Color.White, Offset(cLeft, midY - barHalf), Offset(cLeft, midY + barHalf), 3.dp.toPx(), StrokeCap.Round)
      drawLine(Color.White, Offset(cRight, midY - barHalf), Offset(cRight, midY + barHalf), 3.dp.toPx(), StrokeCap.Round)
    }
  }
}

private fun computeFittedRect(
  containerW: Float,
  containerH: Float,
  bitmapW: Float,
  bitmapH: Float,
): Rect {
  val safeW = bitmapW.coerceAtLeast(1f)
  val safeH = bitmapH.coerceAtLeast(1f)
  val scale = min(containerW / safeW, containerH / safeH)
  val drawW = safeW * scale
  val drawH = safeH * scale
  val left = (containerW - drawW) / 2f
  val top = (containerH - drawH) / 2f
  return Rect(left, top, left + drawW, top + drawH)
}

private fun detectHandle(
  pos: Offset,
  imgRect: Rect,
  crop: CropRect,
  hitRadius: Float,
): CropDragHandle {
  val l = imgRect.left + crop.left * imgRect.width
  val t = imgRect.top + crop.top * imgRect.height
  val r = imgRect.left + crop.right * imgRect.width
  val b = imgRect.top + crop.bottom * imgRect.height

  fun near(a: Offset, b: Offset): Boolean = (a - b).getDistance() <= hitRadius

  return when {
    near(pos, Offset(l, t)) -> CropDragHandle.TOP_LEFT
    near(pos, Offset(r, t)) -> CropDragHandle.TOP_RIGHT
    near(pos, Offset(l, b)) -> CropDragHandle.BOTTOM_LEFT
    near(pos, Offset(r, b)) -> CropDragHandle.BOTTOM_RIGHT
    abs(pos.x - l) <= hitRadius && pos.y in t..b -> CropDragHandle.LEFT
    abs(pos.x - r) <= hitRadius && pos.y in t..b -> CropDragHandle.RIGHT
    abs(pos.y - t) <= hitRadius && pos.x in l..r -> CropDragHandle.TOP
    abs(pos.y - b) <= hitRadius && pos.x in l..r -> CropDragHandle.BOTTOM
    pos.x in l..r && pos.y in t..b -> CropDragHandle.MOVE
    else -> CropDragHandle.NONE
  }
}

private fun applyHandleDrag(
  crop: CropRect,
  handle: CropDragHandle,
  dx: Float,
  dy: Float,
  minSpan: Float = 0.14f,
): CropRect {
  return when (handle) {
    CropDragHandle.NONE -> crop
    CropDragHandle.TOP_LEFT ->
      crop.copy(
        left = (crop.left + dx).coerceIn(0f, crop.right - minSpan),
        top = (crop.top + dy).coerceIn(0f, crop.bottom - minSpan),
      )
    CropDragHandle.TOP_RIGHT ->
      crop.copy(
        right = (crop.right + dx).coerceIn(crop.left + minSpan, 1f),
        top = (crop.top + dy).coerceIn(0f, crop.bottom - minSpan),
      )
    CropDragHandle.BOTTOM_LEFT ->
      crop.copy(
        left = (crop.left + dx).coerceIn(0f, crop.right - minSpan),
        bottom = (crop.bottom + dy).coerceIn(crop.top + minSpan, 1f),
      )
    CropDragHandle.BOTTOM_RIGHT ->
      crop.copy(
        right = (crop.right + dx).coerceIn(crop.left + minSpan, 1f),
        bottom = (crop.bottom + dy).coerceIn(crop.top + minSpan, 1f),
      )
    CropDragHandle.LEFT -> crop.copy(left = (crop.left + dx).coerceIn(0f, crop.right - minSpan))
    CropDragHandle.RIGHT -> crop.copy(right = (crop.right + dx).coerceIn(crop.left + minSpan, 1f))
    CropDragHandle.TOP -> crop.copy(top = (crop.top + dy).coerceIn(0f, crop.bottom - minSpan))
    CropDragHandle.BOTTOM -> crop.copy(bottom = (crop.bottom + dy).coerceIn(crop.top + minSpan, 1f))
    CropDragHandle.MOVE -> {
      val w = crop.right - crop.left
      val h = crop.bottom - crop.top
      val newL = (crop.left + dx).coerceIn(0f, 1f - w)
      val newT = (crop.top + dy).coerceIn(0f, 1f - h)
      CropRect(newL, newT, newL + w, newT + h)
    }
  }
}
