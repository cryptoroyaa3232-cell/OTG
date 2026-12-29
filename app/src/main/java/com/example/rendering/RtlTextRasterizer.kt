package com.example.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.example.R
import kotlin.math.ceil

/**
 * Renders Persian/RTL or mixed Persian+English TXT content into crisp black-on-white ARGB Bitmaps
 * using Android's StaticLayout + Canvas so Arabic/Persian glyph shaping and RTL bidi order are preserved.
 */
class RtlTextRasterizer(private val context: Context) {
  private val typeface: Typeface by lazy {
    ResourcesCompat.getFont(context, R.font.vazirmatn) ?: Typeface.DEFAULT
  }

  fun paginateText(
    text: String,
    widthPx: Int,
    maxPageHeightPx: Int,
  ): List<StaticLayout> {
    val horizontalPadding = (widthPx * 0.05f).toInt().coerceIn(12, 48)
    val contentWidth = (widthPx - horizontalPadding * 2).coerceAtLeast(64)
    val fontSize = (widthPx * 0.048f).coerceIn(18f, 36f)

    val paint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = fontSize
        this.typeface = this@RtlTextRasterizer.typeface
      }

    val safeText = if (text.isBlank()) " " else text
    val fullLayout =
      StaticLayout.Builder.obtain(safeText, 0, safeText.length, paint, contentWidth)
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
        .setLineSpacing(6f, 1.18f)
        .setIncludePad(true)
        .build()

    val verticalPadding = (widthPx * 0.04f).toInt().coerceIn(12, 40)
    val availableHeight = (maxPageHeightPx - verticalPadding * 2).coerceAtLeast(120)

    if (fullLayout.height <= availableHeight) {
      return listOf(fullLayout)
    }

    val pages = mutableListOf<StaticLayout>()
    var startLine = 0
    val lineCount = fullLayout.lineCount
    while (startLine < lineCount) {
      val pageTop = fullLayout.getLineTop(startLine)
      var endLine = startLine
      while (endLine + 1 < lineCount && fullLayout.getLineBottom(endLine + 1) - pageTop <= availableHeight) {
        endLine++
      }
      val startOffset = fullLayout.getLineStart(startLine)
      val endOffset = fullLayout.getLineEnd(endLine)
      val chunk = safeText.substring(startOffset, endOffset)
      val pageLayout =
        StaticLayout.Builder.obtain(chunk, 0, chunk.length, paint, contentWidth)
          .setAlignment(Layout.Alignment.ALIGN_NORMAL)
          .setTextDirection(TextDirectionHeuristics.FIRSTSTRONG_RTL)
          .setLineSpacing(6f, 1.18f)
          .setIncludePad(true)
          .build()
      pages.add(pageLayout)
      startLine = endLine + 1
    }
    return pages
  }

  fun countPages(text: String, widthPx: Int, maxPageHeightPx: Int): Int {
    return paginateText(text, widthPx, maxPageHeightPx).size.coerceAtLeast(1)
  }

  fun renderPage(
    text: String,
    pageIndex: Int,
    widthPx: Int,
    maxPageHeightPx: Int,
    fillFullHeight: Boolean,
  ): Bitmap {
    val alignedWidth = ((widthPx / 8).coerceAtLeast(8)) * 8
    val pages = paginateText(text, alignedWidth, maxPageHeightPx)
    val layout = pages[pageIndex.coerceIn(0, pages.lastIndex)]
    val horizontalPadding = (alignedWidth * 0.05f).toInt().coerceIn(12, 48)
    val verticalPadding = (alignedWidth * 0.04f).toInt().coerceIn(12, 40)

    val desiredHeight =
      if (fillFullHeight) {
        maxPageHeightPx
      } else {
        ceil((layout.height + verticalPadding * 2).toDouble()).toInt().coerceIn(96, maxPageHeightPx)
      }

    val bitmap = Bitmap.createBitmap(alignedWidth, desiredHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)
    canvas.save()
    canvas.translate(horizontalPadding.toFloat(), verticalPadding.toFloat())
    layout.draw(canvas)
    canvas.restore()
    return bitmap
  }
}
