package tipz.openquestionsbase.explorer.yaml

/**
 * A deliberately small YAML parser covering the constructs used by the
 * OpenExamBase question bank:
 *
 *  - indentation-based mappings and sequences
 *  - plain, single-quoted and double-quoted scalars
 *  - literal (`|`) and folded (`>`) block scalars, including chomping
 *  - inline sequences (`[a, b]`) and inline mappings (`{a: b}`)
 *  - comments and blank lines
 *
 * It is not a complete YAML 1.2 implementation, but it is intentionally
 * predictable and works on every Kotlin Multiplatform target without a
 * platform-specific dependency.
 */
class YamlParser(private val source: String) {

    private data class Line(
        val number: Int,
        val indent: Int,
        val content: String,
    )

    private val lines: List<Line> = source
        .replace("\r\n", "\n")
        .replace('\r', '\n')
        .split('\n')
        .mapIndexed { index, raw ->
            val indent = raw.indexOfFirst { it != ' ' }.let { if (it == -1) raw.length else it }
            if (indent < raw.length && raw[indent] == '\t') {
                throw YamlParseException("Tabs are not supported for indentation", index + 1)
            }
            Line(
                number = index + 1,
                indent = indent,
                content = raw.substring(indent),
            )
        }

    private var index = 0

    fun parse(): YamlValue {
        skipIgnorable()
        if (index >= lines.size) return YamlValue.Null

        val first = lines[index]
        val value = parseBlock(first.indent)

        skipIgnorable()
        if (index < lines.size) {
            val leftover = lines[index]
            throw YamlParseException(
                "Unexpected content '${leftover.content.take(40)}'",
                leftover.number,
            )
        }
        return value
    }

    private fun parseBlock(indent: Int): YamlValue {
        skipIgnorable()
        if (index >= lines.size) return YamlValue.Null

        val line = lines[index]
        if (line.indent < indent) return YamlValue.Null

        return when {
            isSequenceEntry(line.content) -> parseSequence(line.indent)
            splitKeyValue(line.content) != null -> parseMapping(line.indent)
            else -> parsePlainBlock(line.indent)
        }
    }

    private fun parseMapping(
        indent: Int,
        firstContent: String? = null,
        firstLineNumber: Int? = null,
    ): YamlValue.Mapping {
        val entries = linkedMapOf<String, YamlValue>()
        var pendingFirst: String? = firstContent
        var pendingLineNumber: Int? = firstLineNumber

        while (true) {
            skipIgnorable()

            val content: String
            val lineNumber: Int

            if (pendingFirst != null) {
                content = pendingFirst
                lineNumber = pendingLineNumber ?: 0
                pendingFirst = null
                pendingLineNumber = null
            } else {
                if (index >= lines.size) break
                val line = lines[index]
                if (line.indent < indent) break
                if (line.indent > indent) {
                    throw YamlParseException("Unexpected indentation", line.number)
                }
                if (isSequenceEntry(line.content)) break
                index++
                content = line.content
                lineNumber = line.number
            }

            val split = splitKeyValue(content)
                ?: throw YamlParseException("Expected 'key: value' but found '$content'", lineNumber)

            val key = unquote(split.first).trim()
            if (key.isEmpty()) {
                throw YamlParseException("Mapping key must not be empty", lineNumber)
            }

            val valueText = split.second.trim()
            val value = when {
                valueText.isEmpty() -> parseNestedValue(indent)
                valueText.startsWith("|") || valueText.startsWith(">") ->
                    parseBlockScalar(indent, valueText, lineNumber)
                else -> parseInline(valueText)
            }

            entries[key] = value
        }

        return YamlValue.Mapping(entries)
    }

    private fun parseNestedValue(parentIndent: Int): YamlValue {
        skipIgnorable()
        if (index >= lines.size) return YamlValue.Null

        val next = lines[index]
        return when {
            next.indent > parentIndent -> parseBlock(next.indent)
            next.indent == parentIndent && isSequenceEntry(next.content) -> parseSequence(parentIndent)
            else -> YamlValue.Null
        }
    }

    private fun parseSequence(indent: Int): YamlValue.Sequence {
        val items = mutableListOf<YamlValue>()

        while (true) {
            skipIgnorable()
            if (index >= lines.size) break

            val line = lines[index]
            if (line.indent != indent || !isSequenceEntry(line.content)) {
                if (line.indent > indent) {
                    throw YamlParseException("Unexpected indentation in sequence", line.number)
                }
                break
            }

            index++
            val afterDash = line.content.substring(1)
            val spacesAfterDash = afterDash.length - afterDash.trimStart().length
            val rest = afterDash.trimStart()
            val itemIndent = indent + 1 + spacesAfterDash

            val item = when {
                rest.isEmpty() -> {
                    skipIgnorable()
                    if (index < lines.size && lines[index].indent > indent) {
                        parseBlock(lines[index].indent)
                    } else {
                        YamlValue.Null
                    }
                }

                rest.startsWith("|") || rest.startsWith(">") ->
                    parseBlockScalar(indent, rest, line.number)

                splitKeyValue(rest) != null ->
                    parseMapping(itemIndent, rest, line.number)

                else -> parseInline(rest)
            }

            items += item
        }

        return YamlValue.Sequence(items)
    }

    private fun parsePlainBlock(indent: Int): YamlValue.Scalar {
        val collected = mutableListOf<String>()

        while (index < lines.size) {
            val line = lines[index]
            if (line.content.isBlank()) {
                collected += ""
                index++
                continue
            }
            if (line.indent < indent) break
            collected += line.content.trim()
            index++
        }

        while (collected.isNotEmpty() && collected.last().isBlank()) {
            collected.removeAt(collected.lastIndex)
        }

        return YamlValue.Scalar(foldLines(collected))
    }

    private fun parseBlockScalar(
        parentIndent: Int,
        headerText: String,
        headerLine: Int,
    ): YamlValue.Scalar {
        val header = headerText.trim().substringBefore(" #").trim()
        val style = header.firstOrNull()
            ?: throw YamlParseException("Missing block scalar indicator", headerLine)

        if (style != '|' && style != '>') {
            throw YamlParseException("Unsupported block scalar indicator '$style'", headerLine)
        }

        val modifiers = header.drop(1)
        val chomp = when {
            modifiers.contains('-') -> '-'
            modifiers.contains('+') -> '+'
            else -> ' '
        }
        val explicitIndent = modifiers.firstOrNull { it in '1'..'9' }?.digitToInt()
        var contentIndent = explicitIndent?.let { parentIndent + it } ?: -1

        val collected = mutableListOf<String>()

        while (index < lines.size) {
            val line = lines[index]

            if (line.content.isBlank()) {
                collected += ""
                index++
                continue
            }

            if (contentIndent == -1) {
                if (line.indent <= parentIndent) break
                contentIndent = line.indent
            }

            if (line.indent < contentIndent) break

            val relativeIndent = line.indent - contentIndent
            collected += " ".repeat(relativeIndent) + line.content
            index++
        }

        if (chomp != '+') {
            while (collected.isNotEmpty() && collected.last().isBlank()) {
                collected.removeAt(collected.lastIndex)
            }
        }

        val body = if (style == '|') {
            collected.joinToString("\n")
        } else {
            foldLines(collected)
        }

        val text = when (chomp) {
            '-' -> body.trimEnd('\n')
            '+' -> if (body.isEmpty()) "" else "$body\n"
            else -> if (body.isEmpty()) "" else "$body\n"
        }

        return YamlValue.Scalar(text)
    }

    private fun parseInline(text: String): YamlValue {
        val value = stripComment(text.trim()).trim()
        if (value.isEmpty()) return YamlValue.Null

        return when {
            value.startsWith("[") && value.endsWith("]") -> parseInlineSequence(value)
            value.startsWith("{") && value.endsWith("}") -> parseInlineMapping(value)
            value.startsWith("\"") -> YamlValue.Scalar(parseDoubleQuoted(value))
            value.startsWith("'") -> YamlValue.Scalar(parseSingleQuoted(value))
            else -> YamlValue.Scalar(value)
        }
    }

    private fun parseInlineSequence(text: String): YamlValue.Sequence {
        val inner = text.substring(1, text.length - 1).trim()
        if (inner.isEmpty()) return YamlValue.Sequence(emptyList())

        return YamlValue.Sequence(
            splitTopLevel(inner, ',').mapNotNull { part ->
                val item = part.trim()
                if (item.isEmpty()) null else parseInline(item)
            },
        )
    }

    private fun parseInlineMapping(text: String): YamlValue.Mapping {
        val inner = text.substring(1, text.length - 1).trim()
        if (inner.isEmpty()) return YamlValue.Mapping(emptyMap())

        val entries = linkedMapOf<String, YamlValue>()
        for (part in splitTopLevel(inner, ',')) {
            val item = part.trim()
            if (item.isEmpty()) continue
            val split = splitKeyValue(item) ?: continue
            val key = unquote(split.first).trim()
            if (key.isNotEmpty()) {
                entries[key] = parseInline(split.second)
            }
        }
        return YamlValue.Mapping(entries)
    }

    private fun foldLines(lines: List<String>): String {
        val builder = StringBuilder()
        var previousWasBlank = true

        for (line in lines) {
            if (line.isBlank()) {
                builder.append('\n')
                previousWasBlank = true
            } else {
                if (!previousWasBlank) builder.append(' ')
                builder.append(line)
                previousWasBlank = false
            }
        }

        return builder.toString()
    }

    private fun isSequenceEntry(content: String): Boolean =
        content == "-" || content.startsWith("- ")

    private fun splitKeyValue(content: String): Pair<String, String>? {
        var inSingle = false
        var inDouble = false
        var i = 0

        while (i < content.length) {
            val c = content[i]
            when {
                inDouble -> {
                    if (c == '\\') i++ else if (c == '"') inDouble = false
                }

                inSingle -> {
                    if (c == '\'') {
                        if (i + 1 < content.length && content[i + 1] == '\'') i++ else inSingle = false
                    }
                }

                c == '"' -> inDouble = true
                c == '\'' -> inSingle = true
                c == ':' && (i + 1 == content.length || content[i + 1].isWhitespace()) ->
                    return content.substring(0, i) to content.substring(i + 1)
            }
            i++
        }

        return null
    }

    private fun splitTopLevel(text: String, delimiter: Char): List<String> {
        val result = mutableListOf<String>()
        var inSingle = false
        var inDouble = false
        var squareDepth = 0
        var curlyDepth = 0
        var start = 0
        var i = 0

        while (i < text.length) {
            val c = text[i]
            when {
                inDouble -> {
                    if (c == '\\') i++ else if (c == '"') inDouble = false
                }

                inSingle -> {
                    if (c == '\'') {
                        if (i + 1 < text.length && text[i + 1] == '\'') i++ else inSingle = false
                    }
                }

                c == '"' -> inDouble = true
                c == '\'' -> inSingle = true
                c == '[' -> squareDepth++
                c == ']' -> squareDepth--
                c == '{' -> curlyDepth++
                c == '}' -> curlyDepth--
                c == delimiter && squareDepth == 0 && curlyDepth == 0 -> {
                    result += text.substring(start, i)
                    start = i + 1
                }
            }
            i++
        }

        result += text.substring(start)
        return result
    }

    private fun unquote(text: String): String {
        val value = text.trim()
        return when {
            value.length >= 2 && value.startsWith("\"") && value.endsWith("\"") ->
                parseDoubleQuoted(value)

            value.length >= 2 && value.startsWith("'") && value.endsWith("'") ->
                parseSingleQuoted(value)

            else -> value
        }
    }

    private fun parseSingleQuoted(text: String): String {
        val builder = StringBuilder()
        var i = 1

        while (i < text.length) {
            val c = text[i]
            if (c == '\'') {
                if (i + 1 < text.length && text[i + 1] == '\'') {
                    builder.append('\'')
                    i += 2
                    continue
                }
                break
            }
            builder.append(c)
            i++
        }

        return builder.toString()
    }

    private fun parseDoubleQuoted(text: String): String {
        val builder = StringBuilder()
        var i = 1

        while (i < text.length) {
            val c = text[i]
            if (c == '"') break
            if (c == '\\' && i + 1 < text.length) {
                i++
                when (val escaped = text[i]) {
                    'n' -> builder.append('\n')
                    'r' -> builder.append('\r')
                    't' -> builder.append('\t')
                    'b' -> builder.append('\b')
                    'f' -> builder.append('\u000C')
                    '0' -> builder.append('\u0000')
                    '"' -> builder.append('"')
                    '\\' -> builder.append('\\')
                    '/' -> builder.append('/')
                    'u' -> {
                        if (i + 4 < text.length) {
                            val hex = text.substring(i + 1, i + 5)
                            val codePoint = hex.toIntOrNull(16)
                            if (codePoint != null) {
                                builder.append(codePoint.toChar())
                                i += 4
                            } else {
                                builder.append(escaped)
                            }
                        } else {
                            builder.append(escaped)
                        }
                    }

                    else -> builder.append(escaped)
                }
            } else {
                builder.append(c)
            }
            i++
        }

        return builder.toString()
    }

    private fun stripComment(text: String): String {
        var inSingle = false
        var inDouble = false
        var i = 0

        while (i < text.length) {
            val c = text[i]
            when {
                inDouble -> {
                    if (c == '\\') i++ else if (c == '"') inDouble = false
                }

                inSingle -> {
                    if (c == '\'') {
                        if (i + 1 < text.length && text[i + 1] == '\'') i++ else inSingle = false
                    }
                }

                c == '"' -> inDouble = true
                c == '\'' -> inSingle = true
                c == '#' && (i == 0 || text[i - 1].isWhitespace()) ->
                    return text.substring(0, i).trimEnd()
            }
            i++
        }

        return text
    }

    private fun skipIgnorable() {
        while (index < lines.size) {
            val line = lines[index]
            if (line.content.isBlank() || line.content.trimStart().startsWith("#")) {
                index++
            } else {
                break
            }
        }
    }
}
