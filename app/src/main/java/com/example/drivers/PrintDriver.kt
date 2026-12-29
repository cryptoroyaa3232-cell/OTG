package com.example.drivers

import android.graphics.Bitmap
import com.example.domain.DriverId
import com.example.domain.PrintConfig

interface PrintDriver {
  val id: DriverId
  val isImplemented: Boolean

  /** Build initialization sequence (sent once before the first page). */
  fun buildInitBytes(config: PrintConfig): ByteArray

  /** Encode a rendered ARGB Bitmap page into real printer protocol bytes. */
  fun encodePageBitmap(bitmap: Bitmap, config: PrintConfig): ByteArray

  /** Build job finish sequence (e.g. paper feed & optional cutter). */
  fun buildFinishBytes(config: PrintConfig): ByteArray
}
