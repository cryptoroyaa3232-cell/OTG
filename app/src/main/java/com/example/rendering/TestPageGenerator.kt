package com.example.rendering

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.domain.PaperSize
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

/**
 * Generates an offline monochrome-friendly diagnostic print test sheet and provides
 * zero-permission PNG sharing via cache-only FileProvider.
 */
object TestPageGenerator {
  private const val SHARED_DIR = "shared"
  private const val TEST_PAGE_FILE = "otg_test_page.png"
  private const val EXPORT_PAGE_FILE = "otg_print_page.png"

  fun generateTestPageBitmap(paperSize: PaperSize, dpi: Int): Bitmap {
    val rawWidth = paperSize.safeRenderWidthPx(dpi, maxPx = 768)
    val width = ((rawWidth + 4) / 8).coerceAtLeast(48) * 8
    val height = (width * 1.42f).roundToInt().coerceIn(520, 1180)

    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(Color.WHITE)

    val pad = (width * 0.045f).roundToInt().coerceAtLeast(16)
    val contentW = width - pad * 2
    val linePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = 2.5f
      }
    val fillPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.FILL
      }

    // Outer calibration frame
    canvas.drawRect(8f, 8f, width - 8f, height - 8f, linePaint)

    // Corner alignment brackets
    val corner = (width * 0.06f).coerceIn(18f, 34f)
    val thickPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        strokeWidth = 5f
      }
    canvas.drawLine(8f, 8f, 8f + corner, 8f, thickPaint)
    canvas.drawLine(8f, 8f, 8f, 8f + corner, thickPaint)
    canvas.drawLine(width - 8f, 8f, width - 8f - corner, 8f, thickPaint)
    canvas.drawLine(width - 8f, 8f, width - 8f, 8f + corner, thickPaint)
    canvas.drawLine(8f, height - 8f, 8f + corner, height - 8f, thickPaint)
    canvas.drawLine(8f, height - 8f, 8f, height - 8f - corner, thickPaint)
    canvas.drawLine(width - 8f, height - 8f, width - 8f - corner, height - 8f, thickPaint)
    canvas.drawLine(width - 8f, height - 8f, width - 8f, height - 8f - corner, thickPaint)

    var y = pad.toFloat() + 14f

    // Title band
    val titleBandH = (width * 0.14f).coerceIn(58f, 92f)
    canvas.drawRect(pad.toFloat(), y, (width - pad).toFloat(), y + titleBandH, fillPaint)
    val titlePaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        typeface = Typeface.MONOSPACE
        isFakeBoldText = true
        textAlign = Paint.Align.CENTER
        textSize = (width * 0.072f).coerceIn(22f, 44f)
      }
    canvas.drawText("OTG PRINT · TEST", width / 2f, y + titleBandH * 0.64f, titlePaint)
    y += titleBandH + 22f

    // Metadata specs
    val monoPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        typeface = Typeface.MONOSPACE
        textAlign = Paint.Align.CENTER
        textSize = (width * 0.036f).coerceIn(13f, 22f)
      }
    canvas.drawText("${paperSize.displayNameEn}  |  ${paperSize.dimensionsMmLabel()}", width / 2f, y, monoPaint)
    y += monoPaint.textSize * 1.45f
    canvas.drawText("$dpi DPI  |  ${width} x $height px", width / 2f, y, monoPaint)
    y += 18f
    canvas.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, linePaint)
    y += 22f

    // Alignment ruler ticks across paper width
    val rulerLabelPaint =
      Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        typeface = Typeface.MONOSPACE
        textSize = (width * 0.025f).coerceIn(10f, 15f)
        textAlign = Paint.Align.CENTER
      }
    val rulerH = 26f
    canvas.drawLine(pad.toFloat(), y + rulerH, (width - pad).toFloat(), y + rulerH, linePaint)
    val ticks = 10
    for (i in 0..ticks) {
      val tx = pad + (contentW * i / ticks.toFloat())
      val tickH = if (i % 5 == 0) rulerH else if (i % 2 == 0) rulerH * 0.65f else rulerH * 0.4f
      canvas.drawLine(tx, y + rulerH - tickH, tx, y + rulerH, linePaint)
      if (i % 5 == 0) {
        canvas.drawText("${i * 10}%", tx, y + rulerH + rulerLabelPaint.textSize + 4f, rulerLabelPaint)
      }
    }
    y += rulerH + rulerLabelPaint.textSize + 24f

    // Grayscale density gradient bar (tests threshold vs Floyd-Steinberg dithering)
    val gradH = (width * 0.095f).coerceIn(38f, 64f)
    val steps = 16
    val stepW = contentW.toFloat() / steps
    val stepPaint = Paint().apply { style = Paint.Style.FILL }
    for (i in 0 until steps) {
      val shade = (255 * i / (steps - 1)).coerceIn(0, 255)
      stepPaint.color = Color.rgb(shade, shade, shade)
      val left = pad + i * stepW
      canvas.drawRect(left, y, left + stepW + 1f, y + gradH, stepPaint)
    }
    canvas.drawRect(pad.toFloat(), y, (width - pad).toFloat(), y + gradH, linePaint)
    y += gradH + 22f

    // Fine checkerboard pattern (tests print head dot sharpness)
    val checkerRows = 4
    val cell = (contentW / 16f).coerceIn(10f, 36f)
    val cols = (contentW / cell).toInt().coerceAtLeast(8)
    for (r in 0 until checkerRows) {
      for (c in 0 until cols) {
        if ((r + c) % 2 == 0) {
          val lx = pad + c * cell
          val ty = y + r * cell
          canvas.drawRect(lx, ty, lx + cell, ty + cell, fillPaint)
        }
      }
    }
    y += checkerRows * cell + 26f

    canvas.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, linePaint)
    y += 20f

    // Persian RTL shaping & letter-joining diagnostic block
    val rtlPaint =
      TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = (width * 0.044f).coerceIn(16f, 28f)
      }
    val sampleText =
      "آزمایش چاپ فارسی RTL · گ چ پ ژ\n" +
        "اتصال حروف و اعداد: ۱۲۳۴۵۶۷۸۹۰\n" +
        "اگر این متن خوانا است، رستر آماده چاپ است."
    val layout =
      StaticLayout.Builder.obtain(sampleText, 0, sampleText.length, rtlPaint, contentW)
        .setAlignment(Layout.Alignment.ALIGN_CENTER)
        .setTextDirection(TextDirectionHeuristics.RTL)
        .setLineSpacing(4f, 1.25f)
        .setIncludePad(true)
        .build()
    canvas.save()
    canvas.translate(pad.toFloat(), y)
    layout.draw(canvas)
    canvas.restore()
    y += layout.height + 24f

    // Bottom end-of-page marker
    canvas.drawLine(pad.toFloat(), y, (width - pad).toFloat(), y, linePaint)
    val endY = (height - pad).toFloat().coerceAtLeast(y + 24f)
    canvas.drawText("■ END OF CALIBRATION SHEET ■", width / 2f, endY, monoPaint)

    return bitmap
  }

  fun generateTestPageFile(context: Context, paperSize: PaperSize, dpi: Int): File {
    val bmp = generateTestPageBitmap(paperSize, dpi)
    val dir = File(context.cacheDir, DocumentRenderer.ACTIVE_DOC_DIR).apply { mkdirs() }
    val outFile = File(dir, TEST_PAGE_FILE)
    FileOutputStream(outFile).use { fos ->
      bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
    }
    bmp.recycle()
    return outFile
  }

  fun generateTestPageUri(context: Context, paperSize: PaperSize, dpi: Int): Uri {
    val bmp = generateTestPageBitmap(paperSize, dpi)
    val dir = File(context.cacheDir, SHARED_DIR).apply { mkdirs() }
    val outFile = File(dir, TEST_PAGE_FILE)
    FileOutputStream(outFile).use { fos ->
      bmp.compress(Bitmap.CompressFormat.PNG, 100, fos)
    }
    bmp.recycle()
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
  }

  fun shareBitmap(context: Context, bitmap: Bitmap, title: String) {
    runCatching {
      val dir = File(context.cacheDir, SHARED_DIR).apply { mkdirs() }
      val outFile = File(dir, EXPORT_PAGE_FILE)
      FileOutputStream(outFile).use { fos ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, fos)
      }
      val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
      val shareIntent =
        Intent(Intent.ACTION_SEND).apply {
          type = "image/png"
          putExtra(Intent.EXTRA_STREAM, uri)
          putExtra(Intent.EXTRA_SUBJECT, title)
          addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
      val chooser = Intent.createChooser(shareIntent, title)
      if (context !is android.app.Activity) {
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
      }
      context.startActivity(chooser)
    }
  }
}
