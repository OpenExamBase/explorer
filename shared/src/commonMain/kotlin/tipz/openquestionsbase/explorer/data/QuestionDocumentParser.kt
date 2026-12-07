package tipz.openquestionsbase.explorer.data

import tipz.openquestionsbase.explorer.model.DocumentMetadata
import tipz.openquestionsbase.explorer.model.Question
import tipz.openquestionsbase.explorer.model.QuestionDocument
import tipz.openquestionsbase.explorer.model.QuestionPart
import tipz.openquestionsbase.explorer.yaml.YamlParseException
import tipz.openquestionsbase.explorer.yaml.YamlParser
import tipz.openquestionsbase.explorer.yaml.YamlValue
import tipz.openquestionsbase.explorer.yaml.asMapping
import tipz.openquestionsbase.explorer.yaml.boolean
import tipz.openquestionsbase.explorer.yaml.int
import tipz.openquestionsbase.explorer.yaml.map
import tipz.openquestionsbase.explorer.yaml.sequence
import tipz.openquestionsbase.explorer.yaml.string
import tipz.openquestionsbase.explorer.yaml.stringMap

/**
 * Maps the generic YAML tree onto the question-bank model.
 */
object QuestionDocumentParser {

    fun parse(yaml: String, sourceName: String): QuestionDocument {
        val root = YamlParser(yaml).parse().asMapping()
        if (root.isEmpty()) {
            throw YamlParseException("The document is empty or is not a YAML mapping")
        }

        val metadataMap = root.map("metadata")
        val metadata = DocumentMetadata(
            title = metadataMap.string("title")?.trim()?.takeIf { it.isNotEmpty() },
            topic = metadataMap.string("topic")?.trim()?.takeIf { it.isNotEmpty() },
            publisher = metadataMap.string("publisher")?.trim()?.takeIf { it.isNotEmpty() },
            date = metadataMap.string("date")?.trim()?.takeIf { it.isNotEmpty() },
            timeLimit = metadataMap.string("time_limit")?.trim()?.takeIf { it.isNotEmpty() },
        )

        // Parse document-level settings (e.g., randomize_order)
        val settingsMap = root.map("settings")
        val randomizeOrder = settingsMap.boolean("randomize_order") ?: false

        val questionNodes = root.sequence("questions")
        if (questionNodes.isEmpty()) {
            throw YamlParseException("No 'questions' list was found in this document")
        }

        // Collect explicitly defined ids first so auto-generated ids never
        // collide with them (auto-generated ids cannot collide with each
        // other because every index yields a distinct base).
        val explicitIds = questionNodes
            .mapIndexedNotNull { _, node ->
                node.asMapping().string("id")?.trim()?.takeIf { it.isNotEmpty() }
            }
            .toSet()

        val questions = questionNodes.mapIndexed { index, node ->
            parseQuestion(node, index, explicitIds)
        }

        val duplicateId = questions
            .groupBy { it.id }
            .entries
            .firstOrNull { it.value.size > 1 }
            ?.key
        if (duplicateId != null) {
            throw YamlParseException("Duplicate question id '$duplicateId'")
        }

        return QuestionDocument(
            id = buildDocumentId(sourceName),
            identifier = root.string("identifier")?.trim()?.takeIf { it.isNotEmpty() },
            type = root.string("type")?.trim()?.takeIf { it.isNotEmpty() },
            sourceName = sourceName,
            metadata = metadata,
            questions = questions,
            rawYaml = yaml,
            randomizeOrder = randomizeOrder,
        )
    }

    private fun parseQuestion(node: YamlValue, index: Int, explicitIds: Set<String>): Question {
        val map = node.asMapping()
        val id = map.string("id")?.trim()?.takeIf { it.isNotEmpty() }
            ?: generateQuestionId(index, explicitIds)
        val prompt = normalizePrompt(map.string("prompt").orEmpty())
        if (prompt.isBlank()) {
            throw YamlParseException("Question '$id' has no prompt")
        }

        val parts = map.sequence("parts").mapIndexed { partIndex, part ->
            parsePart(part, id, partIndex)
        }
        val options = map.stringMap("options")
            .mapValues { (_, text) -> normalizePrompt(text) }
            .filterValues { it.isNotBlank() }
        val answer = map.string("answer")
            ?.let(::normalizePrompt)
            ?.takeIf { it.isNotBlank() }
        val vignette = map.string("vignette")
            ?.let(::normalizePrompt)
            ?.takeIf { it.isNotBlank() }

        return Question(
            id = id,
            prompt = prompt,
            marks = map.int("marks"),
            parts = parts,
            options = options,
            answer = answer,
            vignette = vignette,
        )
    }

    /**
     * Generates an id for a question that omitted one. Prefers `q<index+1>`
     * and, when that clashes with an explicitly defined id, appends a numeric
     * suffix until the id is unique.
     */
    private fun generateQuestionId(index: Int, explicitIds: Set<String>): String {
        val base = "q${index + 1}"
        if (base !in explicitIds) return base
        var suffix = 2
        while ("$base-$suffix" in explicitIds) suffix++
        return "$base-$suffix"
    }

    private fun parsePart(node: YamlValue, questionId: String, index: Int): QuestionPart {
        val map = node.asMapping()
        val prompt = normalizePrompt(map.string("prompt").orEmpty())
        if (prompt.isBlank()) {
            throw YamlParseException("Part ${index + 1} of question '$questionId' has no prompt")
        }

        return QuestionPart(
            prompt = prompt,
            marks = map.int("marks"),
        )
    }

    /**
     * YAML block scalars in the question bank are wrapped for source-file
     * readability. Fold single line breaks into spaces so the app can flow the
     * text naturally, but keep blank lines as paragraph breaks.
     */
    private fun normalizePrompt(text: String): String {
        val paragraphs = mutableListOf<String>()
        val current = StringBuilder()
        var paragraphIndent = ""

        fun flushParagraph() {
            val paragraph = current.toString().trim()
            if (paragraph.isNotEmpty()) {
                paragraphs += paragraphIndent + paragraph
            }
            current.setLength(0)
            paragraphIndent = ""
        }

        text.lineSequence().forEach { rawLine ->
            if (rawLine.isBlank()) {
                flushParagraph()
            } else {
                val line = rawLine.trim()
                if (current.isEmpty()) {
                    paragraphIndent = rawLine.takeWhile { it == ' ' }
                    current.append(line)
                } else {
                    current.append(' ').append(line)
                }
            }
        }
        flushParagraph()

        return paragraphs.joinToString("\n\n")
    }

    private fun buildDocumentId(sourceName: String): String {
        val withoutExtension = sourceName.substringBeforeLast('.')
        val slug = withoutExtension
            .replace('/', '-')
            .replace('\\', '-')
            .replace(' ', '-')
            .trim('-')
        return slug.ifBlank { "document" }
    }
}
