package tipz.openquestionsbase.explorer.data

import tipz.openquestionsbase.explorer.model.DocumentMetadata
import tipz.openquestionsbase.explorer.model.Question
import tipz.openquestionsbase.explorer.model.QuestionDocument
import tipz.openquestionsbase.explorer.model.QuestionPart
import tipz.openquestionsbase.explorer.model.Vignette
import tipz.openquestionsbase.explorer.yaml.YamlParseException
import tipz.openquestionsbase.explorer.yaml.YamlParser
import tipz.openquestionsbase.explorer.yaml.YamlValue
import tipz.openquestionsbase.explorer.yaml.asMapping
import tipz.openquestionsbase.explorer.yaml.asString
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

        // Parse top-level questions (questions not in any vignette)
        val questionNodes = root.sequence("questions")

        // Parse grouped vignettes (clinical scenarios with their questions)
        val vignetteNodes = root.sequence("vignettes")
        
        // It's ok to have no top-level questions if we have vignettes with questions
        val allQuestionNodes = questionNodes + vignetteNodes.flatMap { it.asMapping().sequence("questions") }
        if (allQuestionNodes.isEmpty()) {
            throw YamlParseException("No 'questions' list was found in this document")
        }

        // Collect explicitly defined ids from all questions (top-level + vignette questions)
        val explicitIds = allQuestionNodes
            .mapIndexedNotNull { _, node ->
                node.asMapping().string("id")?.trim()?.takeIf { it.isNotEmpty() }
            }
            .toSet()

        // Track used IDs globally to avoid collisions between top-level and vignette questions
        val usedIds = explicitIds.toMutableSet()
        // Global position counter for auto-generated IDs (position-based)
        var globalQuestionPosition = 0

        val questions = questionNodes.mapIndexed { index, node ->
            val question = parseQuestion(node, globalQuestionPosition, usedIds)
            usedIds.add(question.id)
            globalQuestionPosition++
            question
        }

        // Parse vignettes with shared usedIds and global position counter
        val positionHolder = IntArray(1)
        positionHolder[0] = globalQuestionPosition
        val vignettes = parseVignettes(vignetteNodes, usedIds, positionHolder)

        // Validate no duplicate IDs across all questions (explicit duplicates)
        val allQuestions = questions + vignettes.flatMap { it.questions }
        val allDuplicateId = allQuestions
            .groupBy { it.id }
            .entries
            .firstOrNull { it.value.size > 1 }
            ?.key
        if (allDuplicateId != null) {
            throw YamlParseException("Duplicate question id '$allDuplicateId'")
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
            vignettes = vignettes,
        )
    }

    private fun parseVignettes(
        vignetteNodes: List<YamlValue>,
        usedIds: MutableSet<String>,
        positionHolder: IntArray  // Mutable holder for the global question position counter
    ): List<Vignette> {
        
        return vignetteNodes.mapIndexed { index, node ->
            val map = node.asMapping()
            val id = map.string("id")?.trim()?.takeIf { it.isNotEmpty() } ?: "v${index + 1}"
            val text = map.string("text")
                ?.let(::normalizePrompt)
                ?.takeIf { it.isNotBlank() }
                ?: throw YamlParseException("Vignette '$id' has no text")
            val questionNodes = map.sequence("questions")
            if (questionNodes.isEmpty()) {
                throw YamlParseException("Vignette '$id' has no questions")
            }

            val questions = questionNodes.mapIndexed { qIndex, qNode ->
                val question = parseQuestion(qNode, positionHolder[0], usedIds)
                usedIds.add(question.id)
                positionHolder[0]++
                question
            }

            // Check for duplicates within this vignette (shouldn't happen with usedIds tracking)
            val dup = questions
                .groupBy { it.id }
                .entries
                .firstOrNull { it.value.size > 1 }
                ?.key
            if (dup != null) {
                throw YamlParseException("Duplicate question id '$dup' in vignette '$id'")
            }

            Vignette(id = id, text = text, questions = questions)
        }
    }

    private fun parseQuestion(node: YamlValue, globalPosition: Int, usedIds: Set<String>): Question {
        val map = node.asMapping()
        val id = map.string("id")?.trim()?.takeIf { it.isNotEmpty() }
            ?: generateQuestionId(globalPosition, usedIds)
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
        // Parse answer - supports both single string (backward compat) and list of strings (multiple correct answers)
        val answer = map["answer"]?.let { answerNode ->
            when (answerNode) {
                is YamlValue.Scalar -> {
                    val normalized = normalizePrompt(answerNode.value)
                    if (normalized.isNotBlank()) listOf(normalized) else emptyList()
                }
                is YamlValue.Sequence -> {
                    answerNode.items
                        .mapNotNull { it.asString()?.let(::normalizePrompt)?.takeIf { it.isNotBlank() } }
                }
                else -> emptyList()
            }
        } ?: emptyList()

        // Inline vignette (for backward compatibility or standalone questions with their own vignette)
        val inlineVignette = map.string("vignette")
            ?.let(::normalizePrompt)
            ?.takeIf { it.isNotBlank() }

        return Question(
            id = id,
            prompt = prompt,
            marks = map.int("marks"),
            parts = parts,
            options = options,
            answer = answer,
            vignette = inlineVignette,
        )
    }

    /**
     * Generates an id for a question that omitted one. Uses `globalPosition` (0-based)
     * to determine the preferred base number (1-based: q1, q2, ...), and when that
     * clashes with an already used id, appends a numeric suffix until the id is unique.
     */
    private fun generateQuestionId(globalPosition: Int, usedIds: Set<String>): String {
        val preferredBase = "q${globalPosition + 1}"
        if (preferredBase !in usedIds) return preferredBase
        var suffix = 2
        while ("$preferredBase-$suffix" in usedIds) suffix++
        return "$preferredBase-$suffix"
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
