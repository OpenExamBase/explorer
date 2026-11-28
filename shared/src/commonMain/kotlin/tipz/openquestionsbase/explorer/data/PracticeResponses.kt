package tipz.openquestionsbase.explorer.data

import kotlin.random.Random
import tipz.openquestionsbase.explorer.model.QuestionDocument

/**
 * Helpers for practice sessions. Time limits are optional; a null/blank
 * `time_limit` means the session is untimed.
 */
object PracticeTime {

    fun parseSeconds(value: String?): Long? {
        val text = value?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return null

        if (text.contains(':')) {
            val parts = text.split(':').map { it.trim().toLongOrNull() }
            if (parts.size in 2..3 && parts.all { it != null }) {
                return when (parts.size) {
                    2 -> parts[0]!! * 60 + parts[1]!!
                    else -> parts[0]!! * 3600 + parts[1]!! * 60 + parts[2]!!
                }
            }
        }

        val unitPattern = Regex(
            """(\d+)\s*(hours?|hrs?|h|minutes?|mins?|m|seconds?|secs?|s)\b""",
            RegexOption.IGNORE_CASE,
        )

        var total = 0L
        var found = false
        unitPattern.findAll(text).forEach { match ->
            val amount = match.groupValues[1].toLong()
            val unit = match.groupValues[2].first()
            total += when (unit) {
                'h' -> amount * 3600
                'm' -> amount * 60
                else -> amount
            }
            found = true
        }

        if (found) return total

        // A bare number is treated as minutes, matching the common `90` form.
        return text.toLongOrNull()?.times(60)
    }

    fun format(seconds: Long): String {
        val safe = seconds.coerceAtLeast(0)
        val hours = safe / 3600
        val minutes = (safe % 3600) / 60
        val remainder = safe % 60

        return when {
            hours > 0 && minutes > 0 -> "${hours}h ${minutes}m"
            hours > 0 -> "${hours}h"
            minutes > 0 && remainder > 0 -> "${minutes}m ${remainder}s"
            minutes > 0 -> "${minutes}m"
            else -> "${remainder}s"
        }
    }
}

object ResponseYamlWriter {

    fun write(
        document: QuestionDocument,
        responses: Map<String, String>,
        identifier: String = randomUuid(),
    ): String = buildString {
        appendLine("identifier: ${yamlScalar(identifier)}")
        appendLine("type: ${yamlScalar(document.responseType)}")
        appendLine()
        appendLine("questions:")

        document.questions.forEach { question ->
            val response = responses[question.id]
                ?.replace("\r\n", "\n")
                ?.replace('\r', '\n')
                ?.trim('\n')
                ?.takeIf { it.isNotBlank() }
                ?: return@forEach
            appendLine("  - id: ${yamlScalar(question.id)}")
            if (question.isMultipleChoice) {
                appendLine("    choice: ${yamlScalar(response.trim())}")
            } else {
                appendLine("    response: |")
                response
                    .lineSequence()
                    .forEach { line ->
                        if (line.isEmpty()) {
                            appendLine()
                        } else {
                            appendLine("      $line")
                        }
                    }
            }
        }
    }

    fun randomUuid(): String {
        val bytes = ByteArray(16).also(Random::nextBytes)
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x40).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()

        val hex = "0123456789abcdef"
        val chars = CharArray(32)
        for (index in bytes.indices) {
            val value = bytes[index].toInt() and 0xFF
            chars[index * 2] = hex[value shr 4]
            chars[index * 2 + 1] = hex[value and 0x0F]
        }

        return buildString(36) {
            appendRange(chars, 0, 8)
            append('-')
            appendRange(chars, 8, 12)
            append('-')
            appendRange(chars, 12, 16)
            append('-')
            appendRange(chars, 16, 20)
            append('-')
            appendRange(chars, 20, 32)
        }
    }

    private fun yamlScalar(value: String): String {
        val needsQuotes = value.isEmpty() ||
            value != value.trim() ||
            value.contains('\n') ||
            value.first() in "-?:,[]{}#&*!|>'\"%@`" ||
            value.any { it in ":{}[],#" }

        if (!needsQuotes) return value

        val escaped = value
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
        return "\"$escaped\""
    }
}
