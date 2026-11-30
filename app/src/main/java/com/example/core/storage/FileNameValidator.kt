package com.example.core.storage

object FileNameValidator {

  private val forbiddenChars = setOf('/', '\\', '\u0000', '*', '?', '"', '<', '>', '|', ':')

  sealed interface ValidationResult {
    data class Valid(val sanitized: String) : ValidationResult
    data class Invalid(val reason: String) : ValidationResult
  }

  fun validate(rawName: String): ValidationResult {
    val trimmed = rawName.trim()
    if (trimmed.isEmpty()) {
      return ValidationResult.Invalid("Name cannot be empty.")
    }
    if (trimmed == "." || trimmed == "..") {
      return ValidationResult.Invalid("Name cannot be '.' or '..'.")
    }
    if (trimmed.any { it in forbiddenChars || it.code < 32 }) {
      return ValidationResult.Invalid("Name contains unsupported characters.")
    }
    if (trimmed.length > 255) {
      return ValidationResult.Invalid("Name must be 255 characters or fewer.")
    }
    return ValidationResult.Valid(trimmed)
  }

  fun resolveUniqueName(
    desiredName: String,
    existingNames: Set<String>,
    isDirectory: Boolean,
  ): String {
    val normalizedExisting = existingNames.map { it.lowercase() }.toSet()
    if (desiredName.lowercase() !in normalizedExisting) return desiredName

    val dotIndex = if (!isDirectory) desiredName.lastIndexOf('.') else -1
    val base = if (dotIndex > 0) desiredName.substring(0, dotIndex) else desiredName
    val ext = if (dotIndex > 0) desiredName.substring(dotIndex) else ""

    var counter = 1
    while (counter < 10_000) {
      val candidate = "$base ($counter)$ext"
      if (candidate.lowercase() !in normalizedExisting) {
        return candidate
      }
      counter++
    }
    return "${base}_${System.currentTimeMillis()}$ext"
  }
}
