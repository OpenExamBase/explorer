package tipz.openquestionsbase.explorer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import tipz.openquestionsbase.explorer.data.DatabasePickResult
import tipz.openquestionsbase.explorer.data.QuestionRepository
import tipz.openquestionsbase.explorer.getPlatform
import tipz.openquestionsbase.explorer.model.Question
import tipz.openquestionsbase.explorer.model.QuestionDocument
import tipz.openquestionsbase.explorer.model.QuestionPart

@Composable
fun ExplorerScreen(
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
) {
    val repository = remember { QuestionRepository() }
    val scope = rememberCoroutineScope()

    var documents by remember { mutableStateOf<List<QuestionDocument>>(emptyList()) }
    var databaseName by remember { mutableStateOf("No database open") }
    var databaseOrigin by remember { mutableStateOf("Nothing loaded") }
    var loading by remember { mutableStateOf(false) }
    var errors by remember { mutableStateOf<List<String>>(emptyList()) }
    var pickerNotice by remember { mutableStateOf<String?>(null) }
    var selectedDocumentId by remember { mutableStateOf<String?>(null) }
    var libraryQuery by remember { mutableStateOf("") }
    var questionQuery by remember { mutableStateOf("") }
    var showImport by remember { mutableStateOf(false) }
    var rawDocument by remember { mutableStateOf<QuestionDocument?>(null) }

    val picker = rememberDatabasePicker { result ->
        when (result) {
            DatabasePickResult.Cancelled -> Unit
            is DatabasePickResult.Failure -> pickerNotice = result.message
            is DatabasePickResult.Success -> {
                pickerNotice = null
                loading = true
                scope.launch {
                    val load = repository.load(result.source)
                    load.database?.let { database ->
                        documents = database.documents
                        databaseName = database.name
                        databaseOrigin = result.source.displayName
                        selectedDocumentId = null
                        libraryQuery = ""
                        questionQuery = ""
                    }
                    errors = load.errors
                    loading = false
                }
            }
        }
    }

    fun openDatabase() {
        pickerNotice = null
        picker.launch()
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 880.dp
        val activeDocument = documents.firstOrNull { it.id == selectedDocumentId }
            ?: documents.firstOrNull()

        Scaffold(
            topBar = {
                ExplorerTopBar(
                    title = "OpenQuestionsExplorer",
                    subtitle = if (loading) {
                        "Loading question bank…"
                    } else {
                        "$databaseName · ${documents.size} paper${if (documents.size == 1) "" else "s"}"
                    },
                    darkTheme = darkTheme,
                    onToggleTheme = onToggleTheme,
                    onImport = { showImport = true },
                    onOpenDatabase = ::openDatabase,
                    showBack = !wide && selectedDocumentId != null,
                    onBack = {
                        selectedDocumentId = null
                        questionQuery = ""
                    },
                )
            },
        ) { padding ->
            when {
                loading -> LoadingState(Modifier.fillMaxSize().padding(padding))

                wide -> Row(Modifier.fillMaxSize().padding(padding)) {
                    LibraryPane(
                        modifier = Modifier.width(348.dp).fillMaxHeight(),
                        documents = documents,
                        selectedId = activeDocument?.id,
                        query = libraryQuery,
                        onQueryChange = { libraryQuery = it },
                        onSelect = { document ->
                            selectedDocumentId = document.id
                            questionQuery = ""
                        },
                        errors = errors,
                        origin = databaseOrigin,
                        notice = pickerNotice,
                    )
                    VerticalDivider()
                    DocumentPane(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        document = activeDocument,
                        query = questionQuery,
                        onQueryChange = { questionQuery = it },
                        onShowRaw = { activeDocument?.let { rawDocument = it } },
                        onOpenImport = { showImport = true },
                        onOpenDatabase = ::openDatabase,
                    )
                }

                selectedDocumentId == null || activeDocument == null -> LibraryPane(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    documents = documents,
                    selectedId = null,
                    query = libraryQuery,
                    onQueryChange = { libraryQuery = it },
                    onSelect = { document ->
                        selectedDocumentId = document.id
                        questionQuery = ""
                    },
                    errors = errors,
                    origin = databaseOrigin,
                    notice = pickerNotice,
                )

                else -> DocumentPane(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    document = activeDocument,
                    query = questionQuery,
                    onQueryChange = { questionQuery = it },
                    onShowRaw = { rawDocument = activeDocument },
                    onOpenImport = { showImport = true },
                    onOpenDatabase = ::openDatabase,
                )
            }
        }
    }

    if (showImport) {
        ImportDialog(
            existingCount = documents.size,
            repository = repository,
            onDismiss = { showImport = false },
            onImported = { document ->
                documents = if (documents.any { it.id == document.id }) {
                    documents.map { if (it.id == document.id) document else it }
                } else {
                    documents + document
                }
                selectedDocumentId = document.id
                questionQuery = ""
                showImport = false
            },
        )
    }

    rawDocument?.let { document ->
        RawYamlDialog(
            document = document,
            onDismiss = { rawDocument = null },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExplorerTopBar(
    title: String,
    subtitle: String,
    darkTheme: Boolean,
    onToggleTheme: () -> Unit,
    onImport: () -> Unit,
    onOpenDatabase: () -> Unit,
    showBack: Boolean,
    onBack: () -> Unit,
) {
    TopAppBar(
        navigationIcon = {
            if (showBack) {
                TextButton(onClick = onBack) {
                    Text("← Library")
                }
            } else {
                Spacer(Modifier.width(8.dp))
            }
        },
        title = {
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        actions = {
            TextButton(onClick = onOpenDatabase) {
                Text("Open database")
            }
            TextButton(onClick = onImport) {
                Text("Paste YAML")
            }
            TextButton(onClick = onToggleTheme) {
                Text(if (darkTheme) "☀ Light" else "☾ Dark")
            }
            Spacer(Modifier.width(8.dp))
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

@Composable
private fun LoadingState(modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            CircularProgressIndicator()
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Parsing YAML question files…",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LibraryPane(
    modifier: Modifier,
    documents: List<QuestionDocument>,
    selectedId: String?,
    query: String,
    onQueryChange: (String) -> Unit,
    onSelect: (QuestionDocument) -> Unit,
    errors: List<String>,
    origin: String,
    notice: String?,
) {
    val filtered = remember(documents, query) {
        documents.filter { it.matches(query) }
    }
    val platformName = remember { getPlatform().name }

    Column(modifier.background(MaterialTheme.colorScheme.surface)) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Text(
                text = "Question library",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "${documents.size} papers · ${documents.sumOf { it.questionCount }} questions",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Search papers & questions") },
                trailingIcon = if (query.isNotEmpty()) {
                    {
                        Text(
                            text = "✕",
                            modifier = Modifier
                                .clickable { onQueryChange("") }
                                .padding(12.dp),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                } else {
                    null
                },
                shape = RoundedCornerShape(14.dp),
            )
            notice?.let { message ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }

        HorizontalDivider()

        if (filtered.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = if (documents.isEmpty()) {
                        "No papers loaded yet."
                    } else {
                        "No papers match \"$query\"."
                    },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(24.dp),
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                items(filtered, key = { it.id }) { document ->
                    DocumentListItem(
                        document = document,
                        selected = document.id == selectedId,
                        onClick = { onSelect(document) },
                    )
                }
            }
        }

        if (errors.isNotEmpty()) {
            HorizontalDivider()
            Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    text = "Some files could not be parsed",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.error,
                )
                errors.take(3).forEach { error ->
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }

        HorizontalDivider()
        Text(
            text = "Loaded from $origin · $platformName",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
        )
    }
}

@Composable
private fun DocumentListItem(
    document: QuestionDocument,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val container = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    }

    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = container,
        border = BorderStroke(
            width = 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else Color.Transparent,
        ),
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = document.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    document.displayTopic?.let { topic ->
                        Text(
                            text = topic,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                val badges = listOfNotNull(
                    document.metadata.date,
                    document.metadata.timeLimit?.let { timeLimit -> "Limit $timeLimit" },
                )
                if (badges.isNotEmpty()) {
                    Spacer(Modifier.width(8.dp))
                    Column(horizontalAlignment = Alignment.End) {
                        badges.forEachIndexed { index, badge ->
                            if (index > 0) Spacer(Modifier.height(4.dp))
                            StatPill(
                                text = badge,
                                container = MaterialTheme.colorScheme.tertiaryContainer,
                                content = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                StatPill("${document.questionCount} Q")
                StatPill("${document.totalMarks} marks")
            }
        }
    }
}

@Composable
private fun DocumentPane(
    modifier: Modifier,
    document: QuestionDocument?,
    query: String,
    onQueryChange: (String) -> Unit,
    onShowRaw: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenDatabase: () -> Unit,
) {
    if (document == null) {
        EmptyState(
            onOpenImport = onOpenImport,
            onOpenDatabase = onOpenDatabase,
            modifier = modifier,
        )
        return
    }

    val filteredQuestions = remember(document, query) {
        document.questions.filter { it.matches(query) }
    }

    Box(
        modifier = modifier.background(MaterialTheme.colorScheme.background),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier.widthIn(max = 1000.dp).fillMaxWidth().fillMaxHeight(),
            contentPadding = PaddingValues(horizontal = 28.dp, vertical = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                DocumentHeader(document = document, onShowRaw = onShowRaw)
            }

            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("Filter questions in this paper") },
                    trailingIcon = if (query.isNotEmpty()) {
                        {
                            Text(
                                text = "✕",
                                modifier = Modifier
                                    .clickable { onQueryChange("") }
                                    .padding(12.dp),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                    } else {
                        null
                    },
                    shape = RoundedCornerShape(14.dp),
                )
            }

            if (filteredQuestions.isEmpty()) {
                item {
                    Text(
                        text = if (query.isBlank()) {
                            "This paper has no questions."
                        } else {
                            "No questions match \"$query\"."
                        },
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 24.dp),
                    )
                }
            } else {
                items(filteredQuestions, key = { it.id }) { question ->
                    QuestionCard(question)
                }
            }

            item {
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun DocumentHeader(
    document: QuestionDocument,
    onShowRaw: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
    ) {
        Column(Modifier.fillMaxWidth().padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = document.displayTopic ?: "Question paper",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = document.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
                TextButton(onClick = onShowRaw) {
                    Text("View YAML")
                }
            }

            document.metadata.publisher?.let { publisher ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = publisher,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }

            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                document.metadata.date?.let { date ->
                    StatPill(
                        text = date,
                        container = MaterialTheme.colorScheme.tertiaryContainer,
                        content = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
                document.metadata.timeLimit?.let { timeLimit ->
                    StatPill(
                        text = "Time limit: $timeLimit",
                        container = MaterialTheme.colorScheme.tertiaryContainer,
                        content = MaterialTheme.colorScheme.onTertiaryContainer,
                    )
                }
                StatPill("${document.questionCount} questions")
                StatPill("${document.totalMarks} marks")
            }

            Spacer(Modifier.height(10.dp))
            Text(
                text = document.sourceName,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.7f),
            )
        }
    }
}

@Composable
private fun QuestionCard(question: Question) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Text(
                        text = question.displayId,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }

                if (question.totalMarks > 0) {
                    Spacer(Modifier.width(10.dp))
                    StatPill(
                        text = "${question.totalMarks} ${if (question.totalMarks == 1) "mark" else "marks"}",
                    )
                }

                if (question.parts.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    StatPill("${question.parts.size} parts")
                }

                Spacer(Modifier.weight(1f))
                Text(
                    text = question.id,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(12.dp))
            MarkdownText(
                text = question.prompt,
                style = MaterialTheme.typography.bodyLarge,
            )

            if (question.parts.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                question.parts.forEachIndexed { index, part ->
                    PartRow(index = index, part = part)
                    if (index != question.parts.lastIndex) {
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun PartRow(index: Int, part: QuestionPart) {
    Row(verticalAlignment = Alignment.Top) {
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        ) {
            Text(
                text = ('a' + index).toString(),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
            )
        }

        Spacer(Modifier.width(10.dp))

        Column(Modifier.weight(1f)) {
            MarkdownText(
                text = part.prompt,
                style = MaterialTheme.typography.bodyMedium,
            )
            part.marks?.let { marks ->
                Text(
                    text = "$marks ${if (marks == 1) "mark" else "marks"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun EmptyState(
    onOpenImport: () -> Unit,
    onOpenDatabase: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(modifier, contentAlignment = Alignment.Center) {
        Column(
            modifier = Modifier.padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "No question papers loaded",
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Open a database folder containing config.yaml, or add a paper by pasting YAML.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onOpenDatabase) {
                    Text("Open database")
                }
                TextButton(onClick = onOpenImport) {
                    Text("Paste YAML")
                }
            }
        }
    }
}

@Composable
private fun StatPill(
    text: String,
    container: Color = MaterialTheme.colorScheme.surfaceVariant,
    content: Color = MaterialTheme.colorScheme.onSurfaceVariant,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = container,
        contentColor = content,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
        )
    }
}

@Composable
private fun ImportDialog(
    existingCount: Int,
    repository: QuestionRepository,
    onDismiss: () -> Unit,
    onImported: (QuestionDocument) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Paste a question paper") },
        text = {
            Column(Modifier.heightIn(max = 520.dp)) {
                Text(
                    text = "Paste YAML in the OpenExamBase format. It is parsed locally on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth().height(280.dp),
                    placeholder = {
                        Text(
                            text = sampleYaml,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        )
                    },
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
                error?.let { message ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = text.isNotBlank(),
                onClick = {
                    runCatching {
                        repository.parse(text, "pasted-${existingCount + 1}.yaml")
                    }.onSuccess(onImported)
                        .onFailure { failure ->
                            error = failure.message ?: "Could not parse this YAML."
                        }
                },
            ) {
                Text("Parse & add")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun RawYamlDialog(
    document: QuestionDocument,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Raw YAML · ${document.title}") },
        text = {
            SelectionContainer {
                Text(
                    text = document.rawYaml,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .background(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            shape = RoundedCornerShape(12.dp),
                        )
                        .verticalScroll(rememberScrollState())
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        },
    )
}

private val sampleYaml = """
    metadata:
      title: Sample Paper
      topic: Health Psychology
      publisher: Example University
      date: 2026
      time_limit: 90m

    questions:
      - id: q1
        prompt: |
          What is **classical conditioning**?
        marks: 2
""".trimIndent()
