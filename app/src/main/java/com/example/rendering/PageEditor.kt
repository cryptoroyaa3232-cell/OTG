package com.example.rendering

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import com.example.domain.PageEditOptions
import com.example.domain.PageOrientation
import com.example.domain.PageScaleMode
import com.example.domain.PaperSize
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Applies real non-destructive page & paper transformations to a rendered Bitmap:
 * - Optional automatic whitespace margin trimming
 * - Orientation (Portrait / Landscape)
 * - Rotation (0 / 90 / 180 / 270) & Horizontal Mirror
 * - Brightness, Contrast & Invert ColorMatrix (optimized for thermal clarity)
 * - Millimeter-derived margins, Scale Mode (Fit / Fill / Actual)
 * - Optional crisp RTL/LTR header text stamp, alignment border & page number footer
 *
 * Output width is always aligned to a multiple of 8 pixels for ESC/POS GS v 0 compatibility.
 */
object PageEditor {

  fun applyEdits(
    source: Bitmap,
    options: PageEditOptions,
    paperSize: PaperSize,
    dpi: Int,
    pageIndex: Int,
    totalPages: Int,
    maxWidthPx: Int = 1024,
  ): Bitmap {
    if (!options.hasEdits) {
      return ensureWidthMultipleOf8(source)
    }

    // 0. Optional real whitespace trimming & manual normalized crop before geometry/scaling
    val trimmed = if (options.autoTrimMargins) autoTrimWhitespace(source) else source
    val cropped =
      if (options.hasCrop) {
        applyCrop(trimmed, options.cropLeft, options.cropTop, options.cropRight, options.cropBottom)
      } else {
        trimmed
      }
    if (trimmed !== source && trimmed !== cropped) {
      trimmed.recycle()
    }

    // 1. Apply rotation and horizontal mirror
    val transformed = applyGeometry(cropped, options.rotationDegrees, options.mirrorHorizontal)
    if (cropped !== source && cropped !== transformed) {
      cropped.recycle()
    }

    // 2. Determine target canvas width (byte-aligned) respecting orientation
    val baseWidthPx =
      if (options.orientation == PageOrientation.LANDSCAPE && !paperSize.isContinuousRoll) {
        val rawLandscapeW = (paperSize.heightMm / 25.4 * dpi).roundToInt()
        rawLandscapeW.coerceAtMost(maxWidthPx)
      } else {
        paperSize.safeRenderWidthPx(dpi, maxPx = maxWidthPx)
      }
    val canvasW = ((baseWidthPx + 4) / 8).coerceAtLeast(8) * 8

    // Real physical margin derived from millimeters and DPI (scaled safely with preview width)
    val effectivePaperWidthMm =
      if (options.orientation == PageOrientation.LANDSCAPE && !paperSize.isContinuousRoll) paperSize.heightMm
      else paperSize.widthMm
    val pxPerMm = canvasW.toFloat() / effectivePaperWidthMm.coerceAtLeast(10.0).toFloat()
    val maxMarginPx = (canvasW * 0.22f).roundToInt()
    val marginPx = (options.marginMm.coerceIn(0, 25) * pxPerMm).roundToInt().coerceIn(0, maxMarginPx)
    val footerPx = if (options.showPageNumber) (canvasW * 0.065f).roundToInt().coerceIn(24, 52) else 0

    // Measure optional RTL/LTR header text stamp via StaticLayout so Persian shaping stays intact
    val fgColor = if (options.invertColors) Color.WHITE else Color.BLACK
    val cleanHeader = options.headerText.trim().take(60)
    val headerSidePad = marginPx + (canvasW * 0.02f).roundToInt().coerceAtLeast(6)
    val headerMaxW = (canvasW - headerSidePad * 2).coerceAtLeast(32)
    val headerLayout =
      if (cleanHeader.isNotEmpty()) {
        val headerPaint =
          TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = fgColor
            isFakeBoldText = true
            textSize = (canvasW * 0.044f).coerceIn(16f, 34f)
          }
        StaticLayout.Builder.obtain(cleanHeader, 0, cleanHeader.length, headerPaint, headerMaxW)
          .setAlignment(Layout.Alignment.ALIGN_CENTER)
          .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
          .setLineSpacing(2f, 1.1f)
          .setIncludePad(true)
          .setMaxLines(2)
          .build()
      } else {
        null
      }
    val headerBottomGap = if (headerLayout != null) (canvasW * 0.022f).roundToInt().coerceIn(8, 18) else 0
    val headerPx = if (headerLayout != null) headerLayout.height + headerBottomGap else 0

    val innerW = (canvasW - marginPx * 2).coerceAtLeast(16)

    // 3. Determine canvas height
    val naturalInnerH =
      if (!paperSize.isContinuousRoll) {
        val aspect =
          if (options.orientation == PageOrientation.LANDSCAPE) {
            paperSize.widthMm / paperSize.heightMm
          } else {
            paperSize.heightMm / paperSize.widthMm
          }
        (canvasW * aspect - marginPx * 2 - headerPx - footerPx)
          .roundToInt()
          .coerceIn(64, DocumentRenderer.MAX_BITMAP_HEIGHT_PX)
      } else {
        val fitScale = innerW.toFloat() / transformed.width.coerceAtLeast(1).toFloat()
        (transformed.height * fitScale).roundToInt().coerceIn(64, DocumentRenderer.MAX_BITMAP_HEIGHT_PX)
      }

    val canvasH = (naturalInnerH + marginPx * 2 + headerPx + footerPx).coerceIn(64, DocumentRenderer.MAX_BITMAP_HEIGHT_PX)
    val innerH = (canvasH - marginPx * 2 - headerPx - footerPx).coerceAtLeast(16)
    val contentTop = marginPx + headerPx

    val output = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    canvas.drawColor(if (options.invertColors) Color.BLACK else Color.WHITE)

    // 4. Compute placement RectF inside the printable box based on ScaleMode
    val srcW = transformed.width.toFloat().coerceAtLeast(1f)
    val srcH = transformed.height.toFloat().coerceAtLeast(1f)
    val scale =
      when (options.scaleMode) {
        PageScaleMode.FIT -> min(innerW / srcW, innerH / srcH)
        PageScaleMode.FILL -> max(innerW / srcW, innerH / srcH)
        PageScaleMode.ACTUAL -> min(1f, min(innerW / srcW, innerH / srcH))
      }
    val drawW = srcW * scale
    val drawH = srcH * scale
    val left = marginPx + (innerW - drawW) / 2f
    val top = contentTop + (innerH - drawH) / 2f
    val destRect = RectF(left, top, left + drawW, top + drawH)

    // 5. Build combined ColorMatrix (contrast + brightness + optional invert)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    val colorMatrix = buildColorMatrix(options.brightness, options.contrast, options.invertColors)
    if (colorMatrix != null) {
      paint.colorFilter = ColorMatrixColorFilter(colorMatrix)
    }

    canvas.save()
    canvas.clipRect(
      marginPx.toFloat(),
      contentTop.toFloat(),
      (canvasW - marginPx).toFloat(),
      (contentTop + innerH).toFloat(),
    )
    canvas.drawBitmap(transformed, null, destRect, paint)
    canvas.restore()

    if (transformed !== source) {
      transformed.recycle()
    }

    // 5b. Draw crisp RTL/LTR header text stamp + subtle separator rule
    if (headerLayout != null) {
      canvas.save()
      val headerLeft = (canvasW - headerMaxW) / 2f
      canvas.translate(headerLeft, marginPx.toFloat())
      headerLayout.draw(canvas)
      canvas.restore()

      val dividerY = marginPx + headerLayout.height + headerBottomGap / 2f
      val dividerPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = fgColor
          strokeWidth = max(1.5f, canvasW / 320f)
        }
      canvas.drawLine(
        headerSidePad.toFloat(),
        dividerY,
        (canvasW - headerSidePad).toFloat(),
        dividerY,
        dividerPaint,
      )
    }

    // 6. Optional thin alignment / cut border
    if (options.showBorder) {
      val inset = max(1f, marginPx.toFloat().coerceAtLeast(2f))
      val borderPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = fgColor
          style = Paint.Style.STROKE
          strokeWidth = max(2f, canvasW / 240f)
        }
      canvas.drawRect(
        inset,
        inset,
        canvasW - inset,
        (canvasH - inset - footerPx).coerceAtLeast(inset + 8f),
        borderPaint,
      )
    }

    // 7. Optional footer page number stamp
    if (options.showPageNumber && totalPages > 0) {
      val textPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
          color = fgColor
          textAlign = Paint.Align.CENTER
          textSize = (footerPx * 0.52f).coerceIn(13f, 26f)
        }
      val label = "${pageIndex + 1} / $totalPages"
      val baselineY = canvasH - footerPx * 0.32f
      canvas.drawText(label, canvasW / 2f, baselineY, textPaint)
    }

    return output
  }

  /**
   * Scans the outer whitespace bounding box of the source bitmap (luma < 245 & non-transparent)
   * and crops redundant margins with a small safety pad. Returns the original bitmap if empty or full.
   */
  fun autoTrimWhitespace(source: Bitmap, lumaThreshold: Int = 245, padPx: Int = 4): Bitmap {
    val w = source.width
    val h = source.height
    if (w <= 8 || h <= 8) return source

    val pixels = IntArray(w * h)
    source.getPixels(pixels, 0, w, 0, 0, w, h)

    var minX = w
    var maxX = -1
    var minY = h
    var maxY = -1

    for (y in 0 until h) {
      val rowOffset = y * w
      for (x in 0 until w) {
        val c = pixels[rowOffset + x]
        val a = Color.alpha(c)
        if (a < 32) continue
        val luma = (0.299f * Color.red(c) + 0.587f * Color.green(c) + 0.114f * Color.blue(c))
        if (luma < lumaThreshold) {
          if (x < minX) minX = x
          if (x > maxX) maxX = x
          if (y < minY) minY = y
          if (y > maxY) maxY = y
        }
      }
    }

    // All-white / blank image: leave unchanged safely
    if (maxX < minX || maxY < minY) return source

    val left = (minX - padPx).coerceAtLeast(0)
    val top = (minY - padPx).coerceAtLeast(0)
    val right = (maxX + padPx).coerceAtMost(w - 1)
    val bottom = (maxY + padPx).coerceAtMost(h - 1)
    val cropW = (right - left + 1).coerceAtLeast(1)
    val cropH = (bottom - top + 1).coerceAtLeast(1)

    if (cropW >= w && cropH >= h) return source
    return Bitmap.createBitmap(source, left, top, cropW, cropH)
  }

  /**
   * Crops the source bitmap using normalized coordinates (0f..1f), clamping to a safe minimum size
   * so invalid drag ranges can never collapse or throw IllegalArgumentException.
   */
  fun applyCrop(
    source: Bitmap,
    leftRatio: Float,
    topRatio: Float,
    rightRatio: Float,
    bottomRatio: Float,
  ): Bitmap {
    val w = source.width
    val h = source.height
    if (w <= 8 || h <= 8) return source
    val l = leftRatio.coerceIn(0f, 0.90f)
    val t = topRatio.coerceIn(0f, 0.90f)
    val r = rightRatio.coerceIn((l + 0.08f).coerceAtMost(1f), 1f)
    val b = bottomRatio.coerceIn((t + 0.08f).coerceAtMost(1f), 1f)
    val x = (l * w).roundToInt().coerceIn(0, w - 4)
    val y = (t * h).roundToInt().coerceIn(0, h - 4)
    val cropW = ((r - l) * w).roundToInt().coerceIn(4, w - x)
    val cropH = ((b - t) * h).roundToInt().coerceIn(4, h - y)
    if (x == 0 && y == 0 && cropW == w && cropH == h) return source
    return Bitmap.createBitmap(source, x, y, cropW, cropH)
  }

  private fun applyGeometry(source: Bitmap, rotationDegrees: Int, mirrorHorizontal: Boolean): Bitmap {
    val normRot = ((rotationDegrees % 360) + 360) % 360
    if (normRot == 0 && !mirrorHorizontal) return source
    val matrix = Matrix()
    if (mirrorHorizontal) {
      matrix.postScale(-1f, 1f)
    }
    if (normRot != 0) {
      matrix.postRotate(normRot.toFloat())
    }
    return Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
  }

  private fun buildColorMatrix(brightness: Int, contrast: Int, invert: Boolean): ColorMatrix? {
    if (brightness == 0 && contrast == 0 && !invert) return null
    val result = ColorMatrix()

    if (contrast != 0 || brightness != 0) {
      // Map contrast -50..+50 -> factor 0.5..1.9
      val c = (1f + (contrast.coerceIn(-50, 50) / 55f)).coerceIn(0.45f, 1.95f)
      // Map brightness -50..+50 -> offset -95..+95
      val b = brightness.coerceIn(-50, 50) * 1.9f
      val translate = (-0.5f * c + 0.5f) * 255f + b
      result.postConcat(
        ColorMatrix(
          floatArrayOf(
            c, 0f, 0f, 0f, translate,
            0f, c, 0f, 0f, translate,
            0f, 0f, c, 0f, translate,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      )
    }

    if (invert) {
      result.postConcat(
        ColorMatrix(
          floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f,
          )
        )
      )
    }

    return result
  }

  private fun ensureWidthMultipleOf8(source: Bitmap): Bitmap {
    if (source.width % 8 == 0) return source
    val alignedW = ((source.width + 4) / 8).coerceAtLeast(8) * 8
    val ratio = alignedW.toFloat() / source.width.coerceAtLeast(1).toFloat()
    val h = (source.height * ratio).roundToInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, alignedW, h, true)
  }
}
