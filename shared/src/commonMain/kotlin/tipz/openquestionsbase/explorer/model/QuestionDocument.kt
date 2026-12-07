package tipz.openquestionsbase.explorer.model

/**
 * One parsed YAML question paper.
 */
data class QuestionDocument(
    val id: String,
    val identifier: String? = null,
    val type: String? = null,
    val sourceName: String,
    val metadata: DocumentMetadata,
    val questions: List<Question>,
    val rawYaml: String,
    /** Topic labels derived from the `sources` tree in the database config. */
    val configTopics: List<String> = emptyList(),
    /** Whether to randomize question order in practice mode. */
    val randomizeOrder: Boolean = false,
    /** Clinical scenarios (vignettes) each with their own grouped questions. */
    val vignettes: List<Vignette> = emptyList(),
) {
    val title: String
        get() = metadata.title?.takeIf { it.isNotBlank() } ?: sourceName.substringAfterLast('/')

    val responseType: String
        get() = "${type?.takeIf { it.isNotBlank() } ?: "question_paper"}_response"

    val displayTopic: String?
        get() = metadata.topic?.takeIf { it.isNotBlank() }
            ?: configTopics
                .joinToString(" · ")
                .takeIf { it.isNotBlank() }

    val questionCount: Int
        get() = questions.size + vignettes.sumOf { it.questionCount }

    val totalMarks: Int
        get() = questions.sumOf { it.totalMarks } + vignettes.sumOf { it.totalMarks }

    fun matches(query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true

        val metadataMatches = listOfNotNull(
            metadata.title,
            metadata.topic,
            metadata.publisher,
            metadata.date,
            metadata.timeLimit,
            sourceName,
        ).any { it.contains(needle, ignoreCase = true) } ||
            configTopics.any { it.contains(needle, ignoreCase = true) }

        return metadataMatches || questions.any { it.matches(needle) }
    }
}

data class DocumentMetadata(
    val title: String? = null,
    val topic: String? = null,
    val publisher: String? = null,
    val date: String? = null,
    val timeLimit: String? = null,
)

data class Question(
    val id: String,
    val prompt: String,
    val marks: Int? = null,
    val parts: List<QuestionPart> = emptyList(),
    val options: Map<String, String> = emptyMap(),
    /** Correct answer(s). Can be a single string or list of strings for multiple correct answers. */
    val answer: List<String> = emptyList(),
    /** Optional clinical scenario/vignette (inline). */
    val vignette: String? = null,
) {
    val displayId: String
        get() = id.replaceFirstChar { it.uppercase() }

    val isMultipleChoice: Boolean
        get() = options.isNotEmpty()

    val totalMarks: Int
        get() = if (parts.isEmpty()) marks ?: 0 else parts.sumOf { it.marks ?: 0 }

    fun matches(query: String): Boolean {
        val needle = query.trim()
        if (needle.isEmpty()) return true
        return id.contains(needle, ignoreCase = true) ||
            prompt.contains(needle, ignoreCase = true) ||
            parts.any { it.prompt.contains(needle, ignoreCase = true) } ||
            options.any { (key, text) ->
                key.contains(needle, ignoreCase = true) ||
                    text.contains(needle, ignoreCase = true)
            }
    }
}

data class QuestionPart(
    val prompt: String,
    val marks: Int? = null,
)

/**
 * A clinical scenario (vignette) with its associated questions grouped together.
 * This allows multiple questions to share the same clinical context.
 */
data class Vignette(
    val id: String,
    val text: String,
    val questions: List<Question>,
) {
    val displayId: String
        get() = id.replaceFirstChar { it.uppercase() }

    val totalMarks: Int
        get() = questions.sumOf { it.totalMarks }

    val questionCount: Int
        get() = questions.size
}
