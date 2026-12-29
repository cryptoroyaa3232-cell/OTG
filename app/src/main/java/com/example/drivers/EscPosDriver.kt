package com.example.drivers

import android.graphics.Bitmap
import com.example.domain.DriverId
import com.example.domain.PaperSize
import com.example.domain.PrintConfig
import com.example.rendering.MonochromeDitherer
import java.io.ByteArrayOutputStream

/**
 * Real ESC/POS thermal printer driver implementing:
 * - ESC @ (0x1B 0x40) initialize
 * - GS v 0 (0x1D 0x76 0x30) raster bit image in safe 128-row bands
 * - ESC d n (0x1B 0x64 n) line feed
 * - GS V 66 0 (0x1D 0x56 0x42 0x00) partial cut (optional)
 *
 * Persian/Arabic RTL text is already rasterized to the input Bitmap upstream so glyph shaping is exact.
 */
class EscPosDriver : PrintDriver {
  override val id: DriverId = DriverId.ESC_POS
  override val isImplemented: Boolean = true

  override fun buildInitBytes(config: PrintConfig): ByteArray = byteArrayOf(0x1B, 0x40)

  override fun encodePageBitmap(bitmap: Bitmap, config: PrintConfig): ByteArray {
    val maxThermalWidth =
      when (config.paperSize) {
        PaperSize.THERMAL_58 -> if (config.dpi >= 300) 568 else 384
        PaperSize.THERMAL_72, PaperSize.THERMAL_80 -> if (config.dpi >= 300) 832 else 576
        PaperSize.THERMAL_110 -> 832
        PaperSize.LABEL_100X150, PaperSize.LABEL_100X100 -> 800
        PaperSize.LABEL_50X30 -> if (config.dpi >= 300) 592 else 400
        else -> 576 // Larger sheets scale safely to 80mm thermal dot width on ESC/POS
      }
    val targetWidth = config.paperSize.safeRenderWidthPx(config.dpi, maxPx = maxThermalWidth)
    val scaled = MonochromeDitherer.scaleToWidth(bitmap, targetWidth)
    val raster =
      MonochromeDitherer.toMonochromeRaster(
        bitmap = scaled,
        mode = config.ditherMode,
        threshold = config.pageEdit.ditherThreshold.coerceIn(80, 220),
      )
    if (scaled !== bitmap) {
      scaled.recycle()
    }

    val output = ByteArrayOutputStream()
    val widthBytes = raster.widthBytes
    val totalHeight = raster.heightPixels
    val xL = (widthBytes and 0xFF).toByte()
    val xH = ((widthBytes shr 8) and 0xFF).toByte()

    var startY = 0
    while (startY < totalHeight) {
      val bandHeight = (totalHeight - startY).coerceAtMost(BAND_HEIGHT_ROWS)
      val yL = (bandHeight and 0xFF).toByte()
      val yH = ((bandHeight shr 8) and 0xFF).toByte()

      // GS v 0 m xL xH yL yH d1...dk (m = 0 normal density)
      output.write(0x1D)
      output.write(0x76)
      output.write(0x30)
      output.write(0x00)
      output.write(xL.toInt())
      output.write(xH.toInt())
      output.write(yL.toInt())
      output.write(yH.toInt())

      val srcOffset = startY * widthBytes
      val length = bandHeight * widthBytes
      output.write(raster.packedBytes, srcOffset, length)
      startY += bandHeight
    }

    return output.toByteArray()
  }

  override fun buildFinishBytes(config: PrintConfig): ByteArray {
    val out = ByteArrayOutputStream()
    val lines = config.feedLines.coerceIn(0, 12)
    if (lines > 0) {
      out.write(0x1B)
      out.write(0x64)
      out.write(lines)
    }
    if (config.autoCut) {
      // Partial cut with feed (GS V B 0x00)
      out.write(0x1D)
      out.write(0x56)
      out.write(0x42)
      out.write(0x00)
    }
    return out.toByteArray()
  }

  companion object {
    const val BAND_HEIGHT_ROWS = 128

    /** Helper used by tests and diagnostics to verify GS v 0 header generation. */
    fun buildRasterHeader(widthBytes: Int, heightRows: Int): ByteArray =
      byteArrayOf(
        0x1D,
        0x76,
        0x30,
        0x00,
        (widthBytes and 0xFF).toByte(),
        ((widthBytes shr 8) and 0xFF).toByte(),
        (heightRows and 0xFF).toByte(),
        ((heightRows shr 8) and 0xFF).toByte(),
      )
  }
}
