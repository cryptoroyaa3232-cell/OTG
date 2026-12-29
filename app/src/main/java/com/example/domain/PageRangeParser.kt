package com.example.domain

/**
 * Parses 1-based page range specs like "1-3, 5, 7-8" into ordered distinct 0-based page indices.
 */
object PageRangeParser {
  sealed class ParseResult {
    data class Valid(val zeroBasedIndices: List<Int>) : ParseResult()

    data class Invalid(val reason: String) : ParseResult()
  }

  fun parse(rangeSpec: String, totalPages: Int, printAll: Boolean): ParseResult {
    if (totalPages <= 0) {
      return ParseResult.Invalid("Document has no printable pages.")
    }
    if (printAll) {
      return ParseResult.Valid((0 until totalPages).toList())
    }
    if (rangeSpec.isBlank()) {
      return ParseResult.Invalid("Page range cannot be empty.")
    }

    val normalized =
      rangeSpec
        .replace('،', ',') // Persian comma support
        .replace('–', '-') // En-dash support
        .replace('—', '-')
        .map { ch ->
          when (ch) {
            in '۰'..'۹' -> ('0' + (ch - '۰'))
            in '٠'..'٩' -> ('0' + (ch - '٠'))
            else -> ch
          }
        }
        .joinToString("")
        .trim()

    if (normalized.isEmpty()) {
      return ParseResult.Invalid("Page range cannot be empty.")
    }

    val result = linkedSetOf<Int>()
    val tokens = normalized.split(',').map { it.trim() }
    for (token in tokens) {
      if (token.isEmpty()) {
        return ParseResult.Invalid("Empty token in page range.")
      }
      if ('-' in token) {
        val parts = token.split('-')
        if (parts.size != 2 || parts[0].isBlank() || parts[1].isBlank()) {
          return ParseResult.Invalid("Malformed range: $token")
        }
        val start = parts[0].trim().toIntOrNull()
        val end = parts[1].trim().toIntOrNull()
        if (start == null || end == null || start < 1 || end < 1 || start > end || end > totalPages) {
          return ParseResult.Invalid("Range out of bounds (1-$totalPages): $token")
        }
        for (page in start..end) {
          result.add(page - 1)
        }
      } else {
        val single = token.toIntOrNull()
        if (single == null || single < 1 || single > totalPages) {
          return ParseResult.Invalid("Page out of bounds (1-$totalPages): $token")
        }
        result.add(single - 1)
      }
    }

    if (result.isEmpty()) {
      return ParseResult.Invalid("No pages selected.")
    }
    return ParseResult.Valid(result.toList())
  }
}
