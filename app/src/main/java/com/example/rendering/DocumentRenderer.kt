package com.example.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import com.example.domain.DocumentType
import com.example.domain.PaperSize
import com.example.domain.SelectedDocument
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Unified local document inspector and page renderer using:
 * - Android PdfRenderer for PDF (aspect-ratio safe!)
 * - OOM-safe sampled BitmapFactory decoding for JPG/JPEG/PNG (aspect-ratio safe!)
 * - Bounded-memory TXT reader with UTF-8 + Windows-1256 Persian fallback + truncation reporting
 */
class DocumentRenderer(private val context: Context) {
  private val contentResolver = context.contentResolver
  private val rtlTextRasterizer = RtlTextRasterizer(context)

  private data class ReadTextResult(val text: String, val isTruncated: Boolean)

  fun inspectDocument(
    uri: Uri,
    paperSize: PaperSize = PaperSize.THERMAL_80,
    dpi: Int = 203,
  ): Result<SelectedDocument> = runCatching {
    val (displayName, sizeBytes) = queryMetadata(uri)
    val rawMime = contentResolver.getType(uri).orEmpty().lowercase()
    val lowerName = displayName.lowercase()

    val type =
      when {
        rawMime == "application/pdf" || lowerName.endsWith(".pdf") -> DocumentType.PDF
        rawMime.startsWith("image/jpeg") ||
          rawMime.startsWith("image/png") ||
          lowerName.endsWith(".jpg") ||
          lowerName.endsWith(".jpeg") ||
          lowerName.endsWith(".png") -> DocumentType.IMAGE
        rawMime.startsWith("text/") || lowerName.endsWith(".txt") -> DocumentType.TEXT
        else -> throw IllegalArgumentException("Unsupported file type: $rawMime ($displayName)")
      }

    val effectiveMime =
      when {
        rawMime.isNotBlank() -> rawMime
        type == DocumentType.PDF -> "application/pdf"
        type == DocumentType.TEXT -> "text/plain"
        lowerName.endsWith(".png") -> "image/png"
        else -> "image/jpeg"
      }

    var isTruncated = false
    val pageCount =
      when (type) {
        DocumentType.PDF -> getPdfPageCount(uri)
        DocumentType.IMAGE -> 1
        DocumentType.TEXT -> {
          val read = readTextSafely(uri)
          isTruncated = read.isTruncated
          val width = paperSize.safeRenderWidthPx(dpi, maxPx = 832)
          val maxH =
            if (paperSize.isContinuousRoll) (width * 2.2f).toInt()
            else paperSize.heightPixels(dpi).coerceAtMost(1400)
          rtlTextRasterizer.countPages(read.text, width, maxH)
        }
      }

    SelectedDocument(
      uriString = uri.toString(),
      displayName = displayName,
      mimeType = effectiveMime,
      sizeBytes = sizeBytes,
      type = type,
      pageCount = pageCount,
      isTruncated = isTruncated,
    )
  }

  fun renderPage(
    document: SelectedDocument,
    pageIndex: Int,
    paperSize: PaperSize,
    dpi: Int,
    maxWidthPx: Int = 1024,
    editOptions: com.example.domain.PageEditOptions = com.example.domain.PageEditOptions.Default,
  ): Result<Bitmap> = runCatching {
    val uri = Uri.parse(document.uriString)
    val targetWidth = paperSize.safeRenderWidthPx(dpi, maxPx = maxWidthPx)
    val baseBitmap =
      when (document.type) {
        DocumentType.PDF -> renderPdfPage(uri, pageIndex, targetWidth)
        DocumentType.IMAGE -> renderImageFitted(uri, targetWidth)
        DocumentType.TEXT -> {
          val read = readTextSafely(uri)
          val maxH =
            if (paperSize.isContinuousRoll) {
              (targetWidth * 2.2f).toInt().coerceAtLeast(600)
            } else {
              val aspect = paperSize.heightMm / paperSize.widthMm
              (targetWidth * aspect).roundToInt().coerceIn(240, 1800)
            }
          rtlTextRasterizer.renderPage(
            text = read.text,
            pageIndex = pageIndex,
            widthPx = targetWidth,
            maxPageHeightPx = maxH,
            fillFullHeight = !paperSize.isContinuousRoll,
          )
        }
      }
    if (!editOptions.hasEdits) {
      baseBitmap
    } else {
      val edited =
        PageEditor.applyEdits(
          source = baseBitmap,
          options = editOptions,
          paperSize = paperSize,
          dpi = dpi,
          pageIndex = pageIndex,
          totalPages = document.pageCount,
          maxWidthPx = maxWidthPx,
        )
      if (edited !== baseBitmap) baseBitmap.recycle()
      edited
    }
  }

  fun recountPagesForPaper(
    document: SelectedDocument,
    paperSize: PaperSize,
    dpi: Int,
  ): Int {
    if (document.type != DocumentType.TEXT) return document.pageCount
    return runCatching {
        val read = readTextSafely(Uri.parse(document.uriString))
        val targetWidth = paperSize.safeRenderWidthPx(dpi, maxPx = 832)
        val maxH =
          if (paperSize.isContinuousRoll) (targetWidth * 2.2f).toInt().coerceAtLeast(600)
          else (targetWidth * (paperSize.heightMm / paperSize.widthMm)).roundToInt().coerceIn(240, 1800)
        rtlTextRasterizer.countPages(read.text, targetWidth, maxH)
      }
      .getOrDefault(document.pageCount)
  }

  private fun queryMetadata(uri: Uri): Pair<String, Long> {
    var name = uri.lastPathSegment ?: "document"
    var size = 0L
    contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
      if (cursor.moveToFirst()) {
        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
        if (nameIdx >= 0) cursor.getString(nameIdx)?.let { name = it }
        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
      }
    }
    return name to size
  }

  private fun getPdfPageCount(uri: Uri): Int {
    val pfd =
      contentResolver.openFileDescriptor(uri, "r")
        ?: throw IOException("Unable to open PDF file descriptor.")
    return pfd.use { descriptor ->
      PdfRenderer(descriptor).use { renderer ->
        renderer.pageCount.coerceAtLeast(1)
      }
    }
  }

  private fun renderPdfPage(uri: Uri, pageIndex: Int, targetWidthPx: Int): Bitmap {
    val pfd =
      contentResolver.openFileDescriptor(uri, "r")
        ?: throw IOException("Unable to open PDF file descriptor.")
    return pfd.use { descriptor ->
      PdfRenderer(descriptor).use { renderer ->
        if (renderer.pageCount <= 0) {
          throw IOException("PDF contains no pages.")
        }
        val safeIndex = pageIndex.coerceIn(0, renderer.pageCount - 1)
        renderer.openPage(safeIndex).use { page ->
          val srcW = page.width.coerceAtLeast(1).toFloat()
          val srcH = page.height.coerceAtLeast(1).toFloat()
          val (outWidth, outHeight) = fitWithinBoundsPreservingAspect(srcW, srcH, targetWidthPx, MAX_BITMAP_HEIGHT_PX)
          val bitmap = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
          val canvas = Canvas(bitmap)
          canvas.drawColor(Color.WHITE)
          page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
          bitmap
        }
      }
    }
  }

  private fun renderImageFitted(uri: Uri, targetWidthPx: Int): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    contentResolver.openInputStream(uri)?.use { stream ->
      BitmapFactory.decodeStream(stream, null, bounds)
    } ?: throw IOException("Unable to open image input stream.")

    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
      throw IOException("Invalid or corrupted image file.")
    }

    var sampleSize = 1
    while (bounds.outWidth / (sampleSize * 2) >= targetWidthPx) {
      sampleSize *= 2
    }

    val decodeOptions =
      BitmapFactory.Options().apply {
        inSampleSize = max(1, sampleSize)
        inPreferredConfig = Bitmap.Config.ARGB_8888
      }

    val rawBitmap =
      contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream, null, decodeOptions)
      } ?: throw IOException("Failed to decode image bitmap.")

    val (outWidth, outHeight) =
      fitWithinBoundsPreservingAspect(
        rawBitmap.width.toFloat(),
        rawBitmap.height.toFloat(),
        targetWidthPx,
        MAX_BITMAP_HEIGHT_PX,
      )
    val output = Bitmap.createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(output)
    canvas.drawColor(Color.WHITE)
    val scaled = Bitmap.createScaledBitmap(rawBitmap, outWidth, outHeight, true)
    canvas.drawBitmap(scaled, 0f, 0f, null)
    if (scaled !== rawBitmap) scaled.recycle()
    if (rawBitmap !== output) rawBitmap.recycle()
    return output
  }

  /** Reads strictly up to maxBytes without loading a multi-megabyte file into heap RAM. */
  private fun readTextSafely(uri: Uri, maxBytes: Int = MAX_TEXT_BYTES): ReadTextResult {
    contentResolver.openInputStream(uri)?.use { input ->
      val out = ByteArrayOutputStream()
      val buf = ByteArray(8192)
      var total = 0
      var truncated = false
      while (true) {
        val remaining = maxBytes - total
        if (remaining <= 0) {
          // Check if there is at least one more byte beyond the cap
          if (input.read() != -1) truncated = true
          break
        }
        val toRead = buf.size.coerceAtMost(remaining)
        val read = input.read(buf, 0, toRead)
        if (read == -1) break
        out.write(buf, 0, read)
        total += read
      }
      val text = decodeTextBytes(out.toByteArray())
      return ReadTextResult(text = text, isTruncated = truncated)
    } ?: throw IOException("Unable to open text file stream.")
  }

  companion object {
    const val MAX_TEXT_BYTES = 256 * 1024
    const val MAX_BITMAP_HEIGHT_PX = 3200

    /**
     * Fits (srcW, srcH) into targetWidth while clamping height to maxHeight WITHOUT distorting aspect ratio.
     * Output width is byte-aligned (multiple of 8).
     */
    fun fitWithinBoundsPreservingAspect(
      srcW: Float,
      srcH: Float,
      targetWidthPx: Int,
      maxHeightPx: Int,
    ): Pair<Int, Int> {
      var scale = targetWidthPx.toFloat() / srcW.coerceAtLeast(1f)
      if (srcH * scale > maxHeightPx) {
        scale = maxHeightPx.toFloat() / srcH.coerceAtLeast(1f)
      }
      val rawW = (srcW * scale).roundToInt()
      val outW = ((rawW + 4) / 8).coerceAtLeast(8) * 8
      val outH = (srcH * scale).roundToInt().coerceIn(64, maxHeightPx)
      return outW to outH
    }

    /** Decodes UTF-16 BOM, strict UTF-8, or falls back to Windows-1256 for legacy Persian TXT files. */
    fun decodeTextBytes(bytes: ByteArray): String {
      if (bytes.size >= 2) {
        if (bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte()) {
          return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16LE"))
        }
        if (bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte()) {
          return String(bytes, 2, bytes.size - 2, Charset.forName("UTF-16BE"))
        }
      }
      if (bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()) {
        return String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
      }
      // Strict UTF-8 check: if invalid sequences exist, fall back to Windows-1256 (Arabic/Persian ANSI)
      return try {
        val decoder =
          Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
        decoder.decode(ByteBuffer.wrap(bytes)).toString()
      } catch (_: Exception) {
        val win1256 = runCatching { Charset.forName("windows-1256") }.getOrDefault(Charsets.UTF_8)
        String(bytes, win1256)
      }
    }
  }
}
