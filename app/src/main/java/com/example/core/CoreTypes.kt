package com.example.core

import java.util.Locale

enum class AppLanguage(val code: String, val isRtl: Boolean) {
  PERSIAN("fa", true),
  ENGLISH("en", false),
}

enum class ThemeMode {
  SYSTEM,
  LIGHT,
  DARK,
}

object ByteFormatters {
  fun formatBytes(bytes: Long, isPersian: Boolean): String {
    val kb = 1024.0
    val mb = kb * 1024.0
    val result =
      when {
        bytes < 1024 -> if (isPersian) "$bytes بایت" else "$bytes B"
        bytes < 1024 * 1024 -> {
          val v = String.format(Locale.US, "%.1f", bytes / kb)
          if (isPersian) "$v کیلوبایت" else "$v KB"
        }
        else -> {
          val v = String.format(Locale.US, "%.2f", bytes / mb)
          if (isPersian) "$v مگابایت" else "$v MB"
        }
      }
    return result
  }

  fun formatHex16(value: Int): String = String.format(Locale.US, "0x%04X", value and 0xFFFF)

  fun formatHex8(value: Int): String = String.format(Locale.US, "0x%02X", value and 0xFF)

  fun formatVidPid(vendorId: Int, productId: Int): String =
    "${formatHex16(vendorId)}:${formatHex16(productId)}"
}
