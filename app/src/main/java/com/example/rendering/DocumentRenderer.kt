package com.example.rendering

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import com.example.domain.DocumentType
import com.example.domain.PaperSize
import com.example.domain.SelectedDocument
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Unified local document inspector and page renderer with 3-layer reliability:
 * 1. Copies picked SAF/content:// URIs once into app-private cache (cacheDir/active_doc/)
 *    using a 3-step open fallback (openInputStream -> AssetFileDescriptor -> FileDescriptor)
 *    so temporary OEM/Gallery/Telegram read grants can never expire mid-session or on retry.
 * 2. Decodes images from the local File in one pass using ImageDecoder on API 28+
 *    (automatic EXIF rotation + WebP/JPEG/PNG support) or BitmapFactory.decodeFile on API 24-27.
 * 3. Uses Android PdfRenderer for PDFs and bounded-memory UTF-8/UTF-16/Windows-1256 TXT decoding.
 */
class DocumentRenderer(private val context: Context) {
  private val appContext = context.applicationContext
  private val contentResolver = appContext.contentResolver
  private val rtlTextRasterizer = RtlTextRasterizer(appContext)
  private val activeDocDir: File
    get() = File(appContext.cacheDir, ACTIVE_DOC_DIR)
  private val pdfLock = Any()

  private data class ReadTextResult(val text: String, val isTruncated: Boolean)

  fun clearActiveCache() {
    runCatching {
      val dir = activeDocDir
      if (dir.exists()) {
        dir.listFiles()?.forEach { it.delete() }
      }
    }
  }

  fun inspectDocument(
    uri: Uri,
    paperSize: PaperSize = PaperSize.THERMAL_80,
    dpi: Int = 203,
  ): Result<SelectedDocument> = runCatching {
    val (displayName, reportedSize) = queryMetadata(uri)
    val rawMime =
      if (uri.scheme == "file") ""
      else runCatching { contentResolver.getType(uri).orEmpty().lowercase() }.getOrDefault("")
    val lowerName = displayName.lowercase()

    val type =
      when {
        rawMime == "application/pdf" || lowerName.endsWith(".pdf") -> DocumentType.PDF
        rawMime.startsWith("image/") ||
          lowerName.endsWith(".jpg") ||
          lowerName.endsWith(".jpeg") ||
          lowerName.endsWith(".png") ||
          lowerName.endsWith(".webp") -> DocumentType.IMAGE
        rawMime.startsWith("text/") || lowerName.endsWith(".txt") -> DocumentType.TEXT
        else -> throw IllegalArgumentException("Unsupported file type: $rawMime ($displayName)")
      }

    val effectiveMime =
      when {
        rawMime.isNotBlank() -> rawMime
        type == DocumentType.PDF -> "application/pdf"
        type == DocumentType.TEXT -> "text/plain"
        lowerName.endsWith(".png") -> "image/png"
        lowerName.endsWith(".webp") -> "image/webp"
        else -> "image/jpeg"
      }

    // Layer 1: Materialize into reliable app-private cache file while the grant is guaranteed live
    val maxCopyBytes = if (type == DocumentType.TEXT) MAX_TEXT_BYTES.toLong() + 1L else MAX_CACHE_FILE_BYTES
    val localFile =
      if (uri.scheme == "file" && uri.path != null) {
        val existing = File(uri.path!!)
        if (!existing.exists() || !existing.canRead()) {
          throw IOException("Selected file is no longer accessible. Please pick the file again.")
        }
        existing
      } else {
        copyUriToPrivateCache(uri, displayName, type, maxCopyBytes)
      }

    val actualSize = if (localFile.length() > 0L) localFile.length() else reportedSize
    val localUri = Uri.fromFile(localFile)

    var isTruncated = false
    val pageCount =
      when (type) {
        DocumentType.PDF -> getPdfPageCount(localFile)
        DocumentType.IMAGE -> {
          // Validate image header immediately so corrupted files fail cleanly at pick time
          validateImageReadable(localFile)
          1
        }
        DocumentType.TEXT -> {
          val read = readTextSafely(localFile)
          isTruncated = read.isTruncated || reportedSize > MAX_TEXT_BYTES
          val width = paperSize.safeRenderWidthPx(dpi, maxPx = 832)
          val maxH =
            if (paperSize.isContinuousRoll) (width * 2.2f).toInt()
            else paperSize.heightPixels(dpi).coerceAtMost(1400)
          rtlTextRasterizer.countPages(read.text, width, maxH)
        }
      }

    SelectedDocument(
      uriString = localUri.toString(),
      displayName = displayName,
      mimeType = effectiveMime,
      sizeBytes = actualSize,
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
    val localFile = resolveReadableFileOrCopy(uri, document.displayName, document.type)
    val targetWidth = paperSize.safeRenderWidthPx(dpi, maxPx = maxWidthPx)
    val baseBitmap =
      when (document.type) {
        DocumentType.PDF -> renderPdfPage(localFile, pageIndex, targetWidth)
        DocumentType.IMAGE -> renderImageFitted(localFile, targetWidth)
        DocumentType.TEXT -> {
          val read = readTextSafely(localFile)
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

  /** Fast low-resolution page thumbnail renderer sharing the same thread-safe PDF lock. */
  fun renderThumbnail(
    document: SelectedDocument,
    pageIndex: Int,
    paperSize: PaperSize,
    dpi: Int,
    thumbWidthPx: Int = 144,
  ): Result<Bitmap> =
    renderPage(
      document = document,
      pageIndex = pageIndex,
      paperSize = paperSize,
      dpi = dpi,
      maxWidthPx = thumbWidthPx,
      editOptions = com.example.domain.PageEditOptions.Default,
    )

  fun recountPagesForPaper(
    document: SelectedDocument,
    paperSize: PaperSize,
    dpi: Int,
  ): Int {
    if (document.type != DocumentType.TEXT) return document.pageCount
    return runCatching {
        val localFile = resolveReadableFileOrCopy(Uri.parse(document.uriString), document.displayName, document.type)
        val read = readTextSafely(localFile)
        val targetWidth = paperSize.safeRenderWidthPx(dpi, maxPx = 832)
        val maxH =
          if (paperSize.isContinuousRoll) (targetWidth * 2.2f).toInt().coerceAtLeast(600)
          else (targetWidth * (paperSize.heightMm / paperSize.widthMm)).roundToInt().coerceIn(240, 1800)
        rtlTextRasterizer.countPages(read.text, targetWidth, maxH)
      }
      .getOrDefault(document.pageCount)
  }

  /** Resolves a file:// URI directly, or falls back to copying a legacy content:// URI once. */
  private fun resolveReadableFileOrCopy(uri: Uri, displayName: String, type: DocumentType): File {
    if (uri.scheme == "file" && uri.path != null) {
      val file = File(uri.path!!)
      if (!file.exists() || !file.canRead() || file.length() == 0L) {
        throw IOException("Cached file is missing or expired. Please select the file again.")
      }
      return file
    }
    val maxCopyBytes = if (type == DocumentType.TEXT) MAX_TEXT_BYTES.toLong() + 1L else MAX_CACHE_FILE_BYTES
    return copyUriToPrivateCache(uri, displayName, type, maxCopyBytes)
  }

  /**
   * 3-step fallback reader for picky OEM/Gallery/Cloud/FileProvider content URIs.
   */
  private fun openInputStreamWithFallback(uri: Uri): InputStream {
    runCatching { contentResolver.openInputStream(uri) }.getOrNull()?.let { return it }
    runCatching { contentResolver.openAssetFileDescriptor(uri, "r")?.createInputStream() }
      .getOrNull()
      ?.let { return it }
    runCatching {
        contentResolver.openFileDescriptor(uri, "r")?.let { pfd ->
          ParcelFileDescriptor.AutoCloseInputStream(pfd)
        }
      }
      .getOrNull()
      ?.let { return it }
    throw IOException("Unable to read selected file stream (permission expired or virtual file).")
  }

  private fun copyUriToPrivateCache(
    uri: Uri,
    displayName: String,
    type: DocumentType,
    maxBytes: Long,
  ): File {
    val dir = activeDocDir.apply { mkdirs() }
    val safeExt =
      when {
        displayName.lowercase().endsWith(".pdf") || type == DocumentType.PDF -> "pdf"
        displayName.lowercase().endsWith(".png") -> "png"
        displayName.lowercase().endsWith(".webp") -> "webp"
        displayName.lowercase().endsWith(".txt") || type == DocumentType.TEXT -> "txt"
        else -> "jpg"
      }
    val tempFile = File(dir, "doc_${System.currentTimeMillis()}.$safeExt")
    var copied = 0L
    try {
      openInputStreamWithFallback(uri).use { input ->
        FileOutputStream(tempFile).use { output ->
          val buffer = ByteArray(16 * 1024)
          while (true) {
            val read = input.read(buffer)
            if (read == -1) break
            copied += read
            if (copied > maxBytes) {
              if (type == DocumentType.TEXT) {
                // Keep exact bounded prefix for TXT files
                val excess = (copied - maxBytes).toInt()
                val keep = (read - excess).coerceAtLeast(0)
                if (keep > 0) output.write(buffer, 0, keep)
                break
              } else {
                throw IOException("Selected file exceeds the 50 MB safety limit.")
              }
            }
            output.write(buffer, 0, read)
          }
        }
      }
      if (copied == 0L || !tempFile.exists() || tempFile.length() == 0L) {
        tempFile.delete()
        throw IOException("Selected file appears to be empty.")
      }
      // Remove stale previously cached documents only after new copy succeeds
      dir.listFiles()?.forEach { existing ->
        if (existing != tempFile) existing.delete()
      }
      return tempFile
    } catch (t: Throwable) {
      tempFile.delete()
      throw t
    }
  }

  private fun queryMetadata(uri: Uri): Pair<String, Long> {
    if (uri.scheme == "file" && uri.path != null) {
      val f = File(uri.path!!)
      return f.name to f.length()
    }
    var name = uri.lastPathSegment ?: "document"
    var size = 0L
    runCatching {
      contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { cursor ->
        if (cursor.moveToFirst()) {
          val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
          val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
          if (nameIdx >= 0) cursor.getString(nameIdx)?.let { name = it }
          if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
        }
      }
    }
    return name to size
  }

  private fun validateImageReadable(file: File) {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        // Double-check via ImageDecoder (handles HEIF/WebP formats BitmapFactory may skip)
        val src = ImageDecoder.createSource(file)
        ImageDecoder.decodeDrawable(src) { _, info, _ ->
          if (info.size.width <= 0 || info.size.height <= 0) {
            throw IOException("Invalid or corrupted image file.")
          }
        }
      } else {
        throw IOException("Invalid or corrupted image file.")
      }
    }
  }

  private fun getPdfPageCount(file: File): Int =
    synchronized(pdfLock) {
      val pfd =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
          ?: throw IOException("Unable to open PDF file descriptor.")
      pfd.use { descriptor ->
        PdfRenderer(descriptor).use { renderer ->
          renderer.pageCount.coerceAtLeast(1)
        }
      }
    }

  private fun renderPdfPage(file: File, pageIndex: Int, targetWidthPx: Int): Bitmap =
    synchronized(pdfLock) {
      val pfd =
        ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
          ?: throw IOException("Unable to open PDF file descriptor.")
      pfd.use { descriptor ->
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

  private fun renderImageFitted(file: File, targetWidthPx: Int): Bitmap {
    val rawBitmap =
      if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        runCatching {
          val source = ImageDecoder.createSource(file)
          ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            decoder.isMutableRequired = true
            val srcW = info.size.width.coerceAtLeast(1).toFloat()
            val srcH = info.size.height.coerceAtLeast(1).toFloat()
            val (decW, decH) = fitWithinBoundsPreservingAspect(srcW, srcH, targetWidthPx, MAX_BITMAP_HEIGHT_PX)
            decoder.setTargetSize(decW, decH)
          }
        }.getOrElse {
          decodeImageLegacy(file, targetWidthPx)
        }
      } else {
        decodeImageLegacy(file, targetWidthPx)
      }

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
    val scaled =
      if (rawBitmap.width == outWidth && rawBitmap.height == outHeight) rawBitmap
      else Bitmap.createScaledBitmap(rawBitmap, outWidth, outHeight, true)
    canvas.drawBitmap(scaled, 0f, 0f, null)
    if (scaled !== rawBitmap) scaled.recycle()
    if (rawBitmap !== output) rawBitmap.recycle()
    return output
  }

  private fun decodeImageLegacy(file: File, targetWidthPx: Int): Bitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.absolutePath, bounds)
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
    return BitmapFactory.decodeFile(file.absolutePath, decodeOptions)
      ?: throw IOException("Failed to decode image bitmap.")
  }

  /** Reads strictly up to maxBytes from the local file without risking OOM. */
  private fun readTextSafely(file: File, maxBytes: Int = MAX_TEXT_BYTES): ReadTextResult {
    file.inputStream().use { input ->
      val out = ByteArrayOutputStream()
      val buf = ByteArray(8192)
      var total = 0
      var truncated = false
      while (true) {
        val remaining = maxBytes - total
        if (remaining <= 0) {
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
    }
  }

  companion object {
    const val ACTIVE_DOC_DIR = "active_doc"
    const val MAX_TEXT_BYTES = 256 * 1024
    const val MAX_CACHE_FILE_BYTES = 50L * 1024L * 1024L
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
