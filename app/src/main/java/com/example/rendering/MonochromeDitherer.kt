package com.example.rendering

import android.graphics.Bitmap
import android.graphics.Color
import com.example.domain.DitherMode
import kotlin.math.min

/**
 * Converts ARGB Bitmaps into packed 1-bit monochrome raster rows (1 = black dot, 0 = white)
 * suitable for ESC/POS `GS v 0` thermal printing.
 */
object MonochromeDitherer {
  data class RasterData(
    val widthPixels: Int,
    val heightPixels: Int,
    val widthBytes: Int,
    val packedBytes: ByteArray,
  ) {
    override fun equals(other: Any?): Boolean {
      if (this === other) return true
      if (other !is RasterData) return false
      return widthPixels == other.widthPixels &&
        heightPixels == other.heightPixels &&
        widthBytes == other.widthBytes &&
        packedBytes.contentEquals(other.packedBytes)
    }

    override fun hashCode(): Int {
      var result = widthPixels
      result = 31 * result + heightPixels
      result = 31 * result + widthBytes
      result = 31 * result + packedBytes.contentHashCode()
      return result
    }
  }

  fun toMonochromeRaster(
    bitmap: Bitmap,
    mode: DitherMode,
    threshold: Int = 160,
  ): RasterData {
    val width = bitmap.width
    val height = bitmap.height
    val widthBytes = (width + 7) / 8
    val packed = ByteArray(widthBytes * height)

    val pixels = IntArray(width * height)
    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)

    val luma = FloatArray(width * height)
    for (i in pixels.indices) {
      val c = pixels[i]
      val a = Color.alpha(c)
      if (a < 128) {
        luma[i] = 255f // Transparent renders as white paper
      } else {
        val r = Color.red(c)
        val g = Color.green(c)
        val b = Color.blue(c)
        luma[i] = 0.299f * r + 0.587f * g + 0.114f * b
      }
    }

    if (mode == DitherMode.FLOYD_STEINBERG) {
      for (y in 0 until height) {
        for (x in 0 until width) {
          val idx = y * width + x
          val oldPixel = luma[idx]
          val newPixel = if (oldPixel < threshold) 0f else 255f
          val error = oldPixel - newPixel
          luma[idx] = newPixel

          if (x + 1 < width) {
            luma[idx + 1] = (luma[idx + 1] + error * 7f / 16f).coerceIn(0f, 255f)
          }
          if (y + 1 < height) {
            val nextRow = (y + 1) * width
            if (x > 0) {
              luma[nextRow + x - 1] = (luma[nextRow + x - 1] + error * 3f / 16f).coerceIn(0f, 255f)
            }
            luma[nextRow + x] = (luma[nextRow + x] + error * 5f / 16f).coerceIn(0f, 255f)
            if (x + 1 < width) {
              luma[nextRow + x + 1] = (luma[nextRow + x + 1] + error * 1f / 16f).coerceIn(0f, 255f)
            }
          }
        }
      }
    }

    for (y in 0 until height) {
      val rowOffset = y * widthBytes
      val pixRowOffset = y * width
      for (x in 0 until width) {
        val isBlack = luma[pixRowOffset + x] < threshold
        if (isBlack) {
          val byteIndex = rowOffset + (x shr 3)
          val bitMask = 1 shl (7 - (x and 7))
          packed[byteIndex] = (packed[byteIndex].toInt() or bitMask).toByte()
        }
      }
    }

    return RasterData(
      widthPixels = width,
      heightPixels = height,
      widthBytes = widthBytes,
      packedBytes = packed,
    )
  }

  /** Scales a bitmap down proportionally so width matches targetWidthPx (never exceeds maxHeightPx per band). */
  fun scaleToWidth(source: Bitmap, targetWidthPx: Int): Bitmap {
    val safeTarget = ((targetWidthPx / 8).coerceAtLeast(8)) * 8
    if (source.width == safeTarget) return source
    val ratio = safeTarget.toFloat() / source.width.toFloat()
    val targetHeight = (source.height * ratio).toInt().coerceAtLeast(1)
    return Bitmap.createScaledBitmap(source, safeTarget, targetHeight, true)
  }

  fun sliceHeight(source: Bitmap, startY: Int, bandHeight: Int): Bitmap {
    val actualHeight = min(bandHeight, source.height - startY)
    return Bitmap.createBitmap(source, 0, startY, source.width, actualHeight)
  }

  /**
   * Produces a visual ARGB Bitmap representing the exact 1-bit black/white dots
   * emitted by the thermal ESC/POS rasterizer.
   */
  fun renderThermalPreview(
    source: Bitmap,
    mode: DitherMode,
    threshold: Int = 160,
  ): Bitmap {
    val raster = toMonochromeRaster(source, mode, threshold.coerceIn(80, 220))
    val w = raster.widthPixels
    val h = raster.heightPixels
    val outPixels = IntArray(w * h)
    val packed = raster.packedBytes
    val wb = raster.widthBytes
    for (y in 0 until h) {
      val rowByteOffset = y * wb
      val rowPixOffset = y * w
      for (x in 0 until w) {
        val byteVal = packed[rowByteOffset + (x shr 3)].toInt() and 0xFF
        val bitMask = 1 shl (7 - (x and 7))
        outPixels[rowPixOffset + x] =
          if ((byteVal and bitMask) != 0) Color.BLACK else Color.WHITE
      }
    }
    return Bitmap.createBitmap(outPixels, w, h, Bitmap.Config.ARGB_8888)
  }
}
