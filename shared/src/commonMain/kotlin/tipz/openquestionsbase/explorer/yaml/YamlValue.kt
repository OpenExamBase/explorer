package tipz.openquestionsbase.explorer.yaml

/**
 * A tiny, dependency-free representation of the YAML subset used by the
 * OpenExamBase question files.
 *
 * Keeping the parser in commonMain means the same code runs on Android, iOS,
 * desktop, JS and Wasm.
 */
sealed interface YamlValue {
    data class Mapping(val entries: Map<String, YamlValue>) : YamlValue
    data class Sequence(val items: List<YamlValue>) : YamlValue
    data class Scalar(val value: String) : YamlValue
    data object Null : YamlValue
}

class YamlParseException(message: String, val lineNumber: Int? = null) : Exception(
    if (lineNumber != null) "Line $lineNumber: $message" else message,
)

fun YamlValue.asMapping(): Map<String, YamlValue> = (this as? YamlValue.Mapping)?.entries.orEmpty()

fun YamlValue.asSequence(): List<YamlValue> = (this as? YamlValue.Sequence)?.items.orEmpty()

fun YamlValue.asString(): String? = (this as? YamlValue.Scalar)?.value

fun YamlValue.asInt(): Int? = asString()?.trim()?.toIntOrNull()

fun Map<String, YamlValue>.string(key: String): String? = this[key]?.asString()

fun Map<String, YamlValue>.int(key: String): Int? = this[key]?.asInt()

fun Map<String, YamlValue>.boolean(key: String): Boolean? = this[key]?.asString()?.toBooleanStrictOrNull()

fun Map<String, YamlValue>.map(key: String): Map<String, YamlValue> = this[key]?.asMapping().orEmpty()

fun Map<String, YamlValue>.stringMap(key: String): Map<String, String> =
    this[key]
        ?.asMapping()
        .orEmpty()
        .mapNotNull { (entryKey, value) ->
            val trimmedKey = entryKey.trim()
            val trimmedValue = value.asString()?.trim()
            if (trimmedKey.isEmpty() || trimmedValue.isNullOrEmpty()) {
                null
            } else {
                trimmedKey to trimmedValue
            }
        }
        .toMap()

fun Map<String, YamlValue>.sequence(key: String): List<YamlValue> = this[key]?.asSequence().orEmpty()
