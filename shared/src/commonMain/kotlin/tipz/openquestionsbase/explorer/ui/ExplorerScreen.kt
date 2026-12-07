@file:OptIn(ExperimentalLayoutApi::class)

package tipz.openquestionsbase.explorer.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import tipz.openquestionsbase.explorer.data.DatabasePickResult
import tipz.openquestionsbase.explorer.data.PracticeTime
import tipz.openquestionsbase.explorer.data.QuestionRepository
import tipz.openquestionsbase.explorer.data.ResponseYamlWriter
import tipz.openquestionsbase.explorer.getPlatform
import tipz.openquestionsbase.explorer.model.Question
import tipz.openquestionsbase.explorer.model.QuestionDocument
import tipz.openquestionsbase.explorer.model.QuestionPart
import tipz.openquestionsbase.explorer.model.Vignette

private data class PracticeSession(
    val sessionId: Long,
    val documentId: String,
    val responseIdentifier: String,
    val timeLimitSeconds: Long?,
    val remainingSeconds: Long?,
    val expired: Boolean = false,
    val finished: Boolean = false,
)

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
    var practice by remember { mutableStateOf<PracticeSession?>(null) }
    var practiceResponses by remember { mutableStateOf<Map<String, String>>(emptyMap()) }
    var practiceNotice by remember { mutableStateOf<String?>(null) }
    var pendingResponseYaml by remember { mutableStateOf<String?>(null) }
    var responseYamlPreview by remember { mutableStateOf<String?>(null) }

    val responseSaver = rememberResponseSaver { result ->
        when (result) {
            ResponseSaveResult.Cancelled -> {
                practiceNotice = "Save cancelled."
            }

            is ResponseSaveResult.Failure -> {
                practiceNotice = result.message
                pendingResponseYaml?.let { responseYamlPreview = it }
            }

            is ResponseSaveResult.Saved -> {
                practiceNotice = "Responses saved to ${result.path}"
                pendingResponseYaml = null
            }
        }
    }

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
                        practice = null
                        practiceResponses = emptyMap()
                        practiceNotice = null
                        pendingResponseYaml = null
                        responseYamlPreview = null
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

    fun startPractice(document: QuestionDocument) {
        val limitSeconds = PracticeTime.parseSeconds(document.metadata.timeLimit)
        practice = PracticeSession(
            sessionId = (practice?.sessionId ?: 0L) + 1L,
            documentId = document.id,
            responseIdentifier = ResponseYamlWriter.randomUuid(),
            timeLimitSeconds = limitSeconds,
            remainingSeconds = limitSeconds,
        )
        practiceResponses = emptyMap()
        practiceNotice = null
        pendingResponseYaml = null
    }

    fun exitPractice() {
        practice = null
        practiceResponses = emptyMap()
        practiceNotice = null
        pendingResponseYaml = null
    }

    fun finishPractice() {
        val current = practice ?: return
        practice = current.copy(finished = true)
        practiceNotice = null
    }

    fun buildResponseYaml(): Pair<QuestionDocument, String>? {
        val session = practice ?: return null
        val document = documents.firstOrNull { it.id == session.documentId } ?: return null
        val yaml = ResponseYamlWriter.write(
            document = document,
            responses = practiceResponses,
            identifier = session.responseIdentifier,
        )
        return document to yaml
    }

    fun saveResponses() {
        val (document, yaml) = buildResponseYaml() ?: return
        if (document.questions.none { practiceResponses[it.id].orEmpty().isNotBlank() }) {
            practiceNotice = "Write at least one response before saving."
            return
        }
        pendingResponseYaml = yaml
        practiceNotice = null
        responseSaver.save(responseFileName(document), yaml)
    }

    fun previewResponses() {
        val (_, yaml) = buildResponseYaml() ?: return
        responseYamlPreview = yaml
    }

    val activeSession = practice
    LaunchedEffect(activeSession?.sessionId, activeSession?.timeLimitSeconds) {
        val session = activeSession ?: return@LaunchedEffect
        val limitSeconds = session.timeLimitSeconds ?: return@LaunchedEffect
        var remaining = limitSeconds

        while (
            remaining > 0 &&
            practice?.sessionId == session.sessionId &&
            practice?.finished != true
        ) {
            delay(1000)
            remaining--
            val current = practice
            if (current == null || current.sessionId != session.sessionId || current.finished) break
            practice = current.copy(
                remainingSeconds = remaining,
                expired = remaining == 0L,
            )
        }
    }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 880.dp
        val compactTopBar = maxWidth < 720.dp
        val activeDocument = documents.firstOrNull { it.id == selectedDocumentId }
            ?: documents.firstOrNull()
        val practiceDocument = practice?.documentId?.let { id ->
            documents.firstOrNull { it.id == id }
        }
        val showingPractice = practice != null && practiceDocument != null

        Scaffold(
            topBar = {
                ExplorerTopBar(
                    title = "Open Questions Explorer",
                    subtitle = if (loading) {
                        "Loading question bank…"
                    } else if (showingPractice) {
                        "Practice · ${practiceDocument.title}"
                    } else {
                        "$databaseName · ${documents.size} paper${if (documents.size == 1) "" else "s"}"
                    },
                    darkTheme = darkTheme,
                    onToggleTheme = onToggleTheme,
                    onImport = { showImport = true },
                    onOpenDatabase = ::openDatabase,
                    compact = compactTopBar,
                    showBack = !wide && (showingPractice || selectedDocumentId != null),
                    onBack = {
                        if (showingPractice) {
                            exitPractice()
                        } else {
                            selectedDocumentId = null
                            questionQuery = ""
                        }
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
                            exitPractice()
                        },
                        errors = errors,
                        origin = databaseOrigin,
                        notice = pickerNotice,
                    )
                    VerticalDivider()
                    val session = practice
                    val target = practiceDocument
                    if (session != null && target != null) {
                        PracticePane(
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                            document = target,
                            session = session,
                            responses = practiceResponses,
                            onResponseChange = { id, value ->
                                practiceResponses = practiceResponses + (id to value)
                            },
                            onExit = ::exitPractice,
                            onFinish = ::finishPractice,
                            onSave = ::saveResponses,
                            onPreview = ::previewResponses,
                            notice = practiceNotice,
                            canSaveFiles = responseSaver.isSupported,
                        )
                    } else {
                        activeDocument?.let { doc ->
                            DocumentPane(
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                document = doc,
                                query = questionQuery,
                                onQueryChange = { questionQuery = it },
                                onShowRaw = { rawDocument = doc },
                                onStartPractice = { startPractice(doc) },
                                onOpenImport = { showImport = true },
                                onOpenDatabase = ::openDatabase,
                                onExportPdf = {
                                    scope.launch {
                                        val result = exportDocumentToPdf(doc)
                                        when (result) {
                                            is PdfExportResult.Success -> practiceNotice = "PDF exported to ${result.fileName}"
                                            is PdfExportResult.Failure -> practiceNotice = result.message
                                        }
                                    }
                                },
                            )
                        } ?: EmptyState(
                            onOpenImport = { showImport = true },
                            onOpenDatabase = ::openDatabase,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }

                practice != null && practiceDocument != null -> PracticePane(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    document = practiceDocument,
                    session = practice!!,
                    responses = practiceResponses,
                    onResponseChange = { id, value ->
                        practiceResponses = practiceResponses + (id to value)
                    },
                    onExit = ::exitPractice,
                    onFinish = ::finishPractice,
                    onSave = ::saveResponses,
                    onPreview = ::previewResponses,
                    notice = practiceNotice,
                    canSaveFiles = responseSaver.isSupported,
                )

                selectedDocumentId == null || activeDocument == null -> LibraryPane(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    documents = documents,
                    selectedId = null,
                    query = libraryQuery,
                    onQueryChange = { libraryQuery = it },
                    onSelect = { document ->
                        selectedDocumentId = document.id
                        questionQuery = ""
                        exitPractice()
                    },
                    errors = errors,
                    origin = databaseOrigin,
                    notice = pickerNotice,
                )

                else -> activeDocument.let { doc ->
                        DocumentPane(
                            modifier = Modifier.fillMaxSize().padding(padding),
                            document = doc,
                            query = questionQuery,
                            onQueryChange = { questionQuery = it },
                            onShowRaw = { rawDocument = doc },
                            onStartPractice = { startPractice(doc) },
                            onOpenImport = { showImport = true },
                            onOpenDatabase = ::openDatabase,
                            onExportPdf = {
                                scope.launch {
                                    val result = exportDocumentToPdf(doc)
                                    when (result) {
                                        is PdfExportResult.Success -> practiceNotice = "PDF exported to ${result.fileName}"
                                        is PdfExportResult.Failure -> practiceNotice = result.message
                                    }
                                }
                            },
                        )
                    }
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
                exitPractice()
            },
        )
    }

    rawDocument?.let { document ->
        RawYamlDialog(
            title = "Raw YAML · ${document.title}",
            yaml = document.rawYaml,
            onDismiss = { rawDocument = null },
        )
    }

    responseYamlPreview?.let { yaml ->
        RawYamlDialog(
            title = "Response YAML · ${
                practice?.documentId
                    ?.let { id -> documents.firstOrNull { it.id == id }?.title }
                    .orEmpty()
            }",
            yaml = yaml,
            onDismiss = { responseYamlPreview = null },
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
    compact: Boolean,
    showBack: Boolean,
    onBack: () -> Unit,
) {
    TopAppBar(
        navigationIcon = {
            if (showBack) {
                TextButton(onClick = onBack) {
                    Text(if (compact) "←" else "← Library")
                }
            } else {
                Spacer(Modifier.width(if (compact) 4.dp else 8.dp))
            }
        },
        title = {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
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
            if (compact) {
                var actionsExpanded by remember { mutableStateOf(false) }
                Box {
                    TextButton(onClick = { actionsExpanded = true }) {
                        Text("⋯")
                    }
                    DropdownMenu(
                        expanded = actionsExpanded,
                        onDismissRequest = { actionsExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("Open database") },
                            onClick = {
                                actionsExpanded = false
                                onOpenDatabase()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Paste YAML") },
                            onClick = {
                                actionsExpanded = false
                                onImport()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(if (darkTheme) "☀ Light" else "☾ Dark") },
                            onClick = {
                                actionsExpanded = false
                                onToggleTheme()
                            },
                        )
                    }
                }
            } else {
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
            }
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
            StatPillRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
    onStartPractice: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenDatabase: () -> Unit,
    onExportPdf: () -> Unit,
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
    // Filter vignettes - show if vignette text matches or any question in it matches
    val filteredVignettes = remember(document, query) {
        document.vignettes.filter { vignette ->
            vignette.text.contains(query, ignoreCase = true) ||
            vignette.questions.any { it.matches(query) }
        }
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
                DocumentHeader(
                    document = document,
                    onShowRaw = onShowRaw,
                    onStartPractice = onStartPractice,
                    onExportPdf = onExportPdf,
                )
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

            val hasVisibleContent = filteredQuestions.isNotEmpty() || filteredVignettes.isNotEmpty()
            if (!hasVisibleContent) {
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
                // Render filtered top-level questions
                items(filteredQuestions, key = { it.id }) { question ->
                    QuestionCard(question)
                }

                // Render filtered vignette groups
                items(filteredVignettes, key = { it.id }) { vignette ->
                    VignetteGroupCard(
                        vignette = vignette,
                        responses = emptyMap(),
                        locked = false,
                        revealAnswer = true,
                        readOnly = true,
                        onResponseChange = { _, _ -> },
                    )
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
    onStartPractice: () -> Unit,
    onExportPdf: () -> Unit,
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
                Column(horizontalAlignment = Alignment.End) {
                    Button(
                        onClick = onStartPractice,
                        enabled = document.questionCount > 0,
                    ) {
                        Text("Practice")
                    }
                    TextButton(onClick = onShowRaw) {
                        Text("View YAML")
                    }
                    val exportScope = rememberCoroutineScope()
                    TextButton(onClick = { exportScope.launch { onExportPdf() } }) {
                        Text("Export PDF")
                    }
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
            StatPillRow {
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
private fun PracticePane(
    modifier: Modifier,
    document: QuestionDocument,
    session: PracticeSession,
    responses: Map<String, String>,
    onResponseChange: (questionId: String, response: String) -> Unit,
    onExit: () -> Unit,
    onFinish: () -> Unit,
    onSave: () -> Unit,
    onPreview: () -> Unit,
    notice: String?,
    canSaveFiles: Boolean,
) {
    // Include vignette questions in response check
    val allQuestions = document.questions + document.vignettes.flatMap { it.questions }
    val hasResponses = allQuestions.any { responses[it.id].orEmpty().isNotBlank() }
    val answersRevealed = session.expired || session.finished
    val locked = answersRevealed

    // Randomize top-level questions once per session if the setting is enabled
    // Vignette groups keep their internal order but can be shuffled as units
    val practiceTopLevelQuestions = remember(session.sessionId) {
        if (document.randomizeOrder) {
            document.questions.shuffled()
        } else {
            document.questions
        }
    }
    val practiceVignettes = remember(session.sessionId) {
        if (document.randomizeOrder) {
            document.vignettes.shuffled()
        } else {
            document.vignettes
        }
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
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                ) {
                    Column(Modifier.fillMaxWidth().padding(22.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = "Practice mode",
                                    style = MaterialTheme.typography.labelLarge,
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = document.title,
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Bold,
                                )
                            }
                            TextButton(onClick = onExit) {
                                Text("Exit")
                            }
                        }

                        Spacer(Modifier.height(12.dp))
                        val timeText = when {
                            session.finished -> "Test finished"
                            session.timeLimitSeconds == null -> "No time limit"
                            else -> "Time left: ${PracticeTime.format(session.remainingSeconds ?: 0L)}"
                        }
                        StatPillRow {
                            StatPill(
                                text = timeText,
                                container = MaterialTheme.colorScheme.tertiaryContainer,
                                content = MaterialTheme.colorScheme.onTertiaryContainer,
                            )
                            StatPill("${document.questionCount} questions")
                            StatPill("${document.totalMarks} marks")
                        }

                        if (answersRevealed) {
                            Spacer(Modifier.height(12.dp))
                            Text(
                                text = if (session.finished) {
                                    "Test finished. Responses are read-only and answers are shown."
                                } else {
                                    "Time is up. Responses are read-only and answers are shown."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }

                        Spacer(Modifier.height(16.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onSave, enabled = hasResponses) {
                                Text("Save YAML")
                            }
                            TextButton(onClick = onPreview, enabled = hasResponses) {
                                Text("Preview YAML")
                            }
                            if (!answersRevealed) {
                                TextButton(onClick = onFinish) {
                                    Text("Finish test")
                                }
                            }
                        }

                        if (!canSaveFiles) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "This platform cannot write files directly. Preview the YAML and copy it instead.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }

                        notice?.let { message ->
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = message,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            // Render top-level questions
            items(practiceTopLevelQuestions, key = { it.id }) { question ->
                PracticeQuestionCard(
                    question = question,
                    response = responses[question.id].orEmpty(),
                    locked = locked,
                    revealAnswer = answersRevealed,
                    onResponseChange = { value -> onResponseChange(question.id, value) },
                )
            }

            // Render vignette groups
            items(practiceVignettes, key = { it.id }) { vignette ->
                VignetteGroupCard(
                    vignette = vignette,
                    responses = responses,
                    locked = locked,
                    revealAnswer = answersRevealed,
                    onResponseChange = onResponseChange,
                )
            }

            item {
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun VignetteCard(vignetteText: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 0.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row {
                Text(
                    text = "📋 Scenario / Directions",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
            Spacer(Modifier.height(8.dp))
            MarkdownText(
                text = vignetteText,
                style = MaterialTheme.typography.bodyMedium.copy(
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@Composable
private fun VignetteGroupCard(
    vignette: Vignette,
    responses: Map<String, String>,
    locked: Boolean,
    revealAnswer: Boolean,
    readOnly: Boolean = false,
    onResponseChange: (questionId: String, response: String) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(20.dp)) {
            // Vignette header
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) {
                    Text(
                        text = vignette.displayId,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    text = "${vignette.questionCount} questions · ${vignette.totalMarks} marks",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.weight(1f))
                if (locked) {
                    StatPill("Locked")
                }
            }
            Spacer(Modifier.height(12.dp))
            
            // Vignette text (clinical scenario)
            VignetteCard(vignette.text)
            
            // Questions in this vignette
            Spacer(Modifier.height(16.dp))
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                vignette.questions.forEach { question ->
                    VignetteQuestionCard(
                        question = question,
                        response = responses[question.id].orEmpty(),
                        locked = locked,
                        revealAnswer = revealAnswer,
                        readOnly = readOnly,
                        onResponseChange = { value -> onResponseChange(question.id, value) },
                    )
                }
            }
        }
    }
}

@Composable
private fun VignetteQuestionCard(
    question: Question,
    response: String,
    locked: Boolean,
    revealAnswer: Boolean,
    readOnly: Boolean = false,
    onResponseChange: (String) -> Unit,
) {
    var showAnswer by remember { mutableStateOf(false) }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 0.dp,
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary,
                ) {
                    Text(
                        text = question.displayId,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                    )
                }
                if (question.totalMarks > 0) {
                    Spacer(Modifier.width(8.dp))
                    StatPill("${question.totalMarks} marks")
                }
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

            if (question.isMultipleChoice) {
                Spacer(Modifier.height(12.dp))
                val correctAnswers = question.answer.map { it.trim().lowercase() }.toSet()
                val selectedKeys = response.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
                question.options.forEach { (key, text) ->
                    val isSelected = selectedKeys.contains(key.lowercase())
                    if (readOnly) {
                        // Read-only display (document view) - show options without marks initially
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        ) {
                            Text(
                                text = key,
                                modifier = Modifier.width(20.dp),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = text,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.weight(1f),
                            )
                            if (showAnswer && key.lowercase() in correctAnswers) {
                                Text(
                                    text = " ✓",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    } else {
                        // Interactive (practice mode)
                        ChoiceOptionRow(
                            label = key,
                            text = text,
                            selected = isSelected,
                            enabled = !locked,
                            onClick = {
                                val newSelected = if (isSelected) selectedKeys - key.lowercase() else selectedKeys + key.lowercase()
                                onResponseChange(newSelected.joinToString(","))
                            },
                            mark = when {
                                !revealAnswer || correctAnswers.isEmpty() -> null
                                key.lowercase() in correctAnswers -> true
                                isSelected && key.lowercase() !in correctAnswers -> false
                                else -> null
                            },
                        )
                    }
                    if (key != question.options.keys.last()) {
                        Spacer(Modifier.height(if (readOnly) 2.dp else 6.dp))
                    }
                }
                if (!readOnly && selectedKeys.isNotEmpty() && !locked) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = { onResponseChange("") }) {
                        Text("Clear selection")
                    }
                }
            } else if (!readOnly) {
                OutlinedTextField(
                    value = response,
                    onValueChange = onResponseChange,
                    enabled = !locked,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                    label = { Text("Response for ${question.displayId}") },
                    placeholder = { Text("Write your answer here. Blank lines are preserved in the saved YAML.") },
                    shape = RoundedCornerShape(14.dp),
                )
            }

            if (question.answer.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                if (readOnly) {
                    TextButton(onClick = { showAnswer = !showAnswer }) {
                        Text(if (showAnswer) "Hide Answer" else "Show Answer")
                    }
                    if (showAnswer) {
                        Spacer(Modifier.height(4.dp))
                        AnswerPanel(question = question)
                    }
                } else if (revealAnswer) {
                    Spacer(Modifier.height(16.dp))
                    AnswerPanel(question = question)
                }
            }
        }
    }
}

@Composable
private fun PracticeQuestionCard(
    question: Question,
    response: String,
    locked: Boolean,
    revealAnswer: Boolean,
    onResponseChange: (String) -> Unit,
) {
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
                    StatPill("${question.totalMarks} marks")
                }

                Spacer(Modifier.weight(1f))
                if (locked) {
                    StatPill("Locked")
                }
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

            Spacer(Modifier.height(16.dp))
            if (question.isMultipleChoice) {
                val hasMultipleCorrect = question.answer.size > 1
                Text(
                    text = if (hasMultipleCorrect) "Choose all that apply" else "Choose one answer",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                val correctAnswers = question.answer.map { it.trim().lowercase() }.toSet()
                // For multiple correct answers, response is a comma-separated list of selected keys
                val selectedKeys = response.split(",").map { it.trim().lowercase() }.filter { it.isNotBlank() }.toSet()
                question.options.forEach { (key, text) ->
                    val isSelected = selectedKeys.contains(key.lowercase())
                    ChoiceOptionRow(
                        label = key,
                        text = text,
                        selected = isSelected,
                        enabled = !locked,
                        onClick = {
                            // Toggle selection for this key
                            val newSelected = if (isSelected) selectedKeys - key.lowercase() else selectedKeys + key.lowercase()
                            onResponseChange(newSelected.joinToString(","))
                        },
                        mark = when {
                            !revealAnswer || correctAnswers.isEmpty() -> null
                            key.lowercase() in correctAnswers -> true
                            isSelected && key.lowercase() !in correctAnswers -> false
                            else -> null
                        },
                    )
                    if (key != question.options.keys.last()) {
                        Spacer(Modifier.height(6.dp))
                    }
                }
                if (selectedKeys.isNotEmpty() && !locked) {
                    Spacer(Modifier.height(4.dp))
                    TextButton(onClick = { onResponseChange("") }) {
                        Text("Clear selection")
                    }
                }
            } else {
                OutlinedTextField(
                    value = response,
                    onValueChange = onResponseChange,
                    enabled = !locked,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 140.dp),
                    label = { Text("Response for ${question.displayId}") },
                    placeholder = { Text("Write your answer here. Blank lines are preserved in the saved YAML.") },
                    shape = RoundedCornerShape(14.dp),
                )
            }

            if (revealAnswer && question.answer.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                AnswerPanel(question = question)
            }
        }
    }
}

private fun responseFileName(document: QuestionDocument): String {
    val rawBase = document.sourceName
        .substringAfterLast('/')
        .substringBeforeLast('.')
        .ifBlank { document.title }
    val base = rawBase
        .replace(Regex("[^A-Za-z0-9._-]"), "-")
        .trim('-')
        .ifBlank { "responses" }
    return "$base-response.yaml"
}

@Composable
private fun QuestionCard(question: Question) {
    var showAnswer by remember { mutableStateOf(false) }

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

                if (question.isMultipleChoice) {
                    Spacer(Modifier.width(6.dp))
                    StatPill("MCQ")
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

            if (question.isMultipleChoice) {
                Spacer(Modifier.height(12.dp))
                val correctAnswers = question.answer.map { it.trim().lowercase() }.toSet()
                question.options.forEach { (key, text) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = key,
                            modifier = Modifier.width(20.dp),
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = text,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        if (showAnswer && key.lowercase() in correctAnswers) {
                            Text(
                                text = " ✓",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                    }
                }
            }

            if (question.parts.isNotEmpty()) {
                Spacer(Modifier.height(16.dp))
                question.parts.forEachIndexed { index, part ->
                    PartRow(index = index, part = part)
                    if (index != question.parts.lastIndex) {
                        Spacer(Modifier.height(12.dp))
                    }
                }
            }

            if (question.answer.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                TextButton(onClick = { showAnswer = !showAnswer }) {
                    Text(if (showAnswer) "Hide Answer" else "Show Answer")
                }
                if (showAnswer) {
                    Spacer(Modifier.height(4.dp))
                    AnswerPanel(question = question)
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
private fun AnswerPanel(
    question: Question,
    modifier: Modifier = Modifier,
) {
    val answers = question.answer
    val answerText = if (question.isMultipleChoice && answers.isNotEmpty()) {
        answers.map { ans ->
            question.options.entries
                .firstOrNull { (key, _) -> key.equals(ans, ignoreCase = true) }
                ?.let { (key, text) -> "$key. $text" }
                ?: ans
        }.joinToString("\n")
    } else if (answers.isNotEmpty()) {
        answers.joinToString("\n")
    } else {
        ""
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
    ) {
        Column(Modifier.padding(14.dp)) {
            Text(
                text = if (answers.size > 1) "Answers" else "Answer",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
            )
            Spacer(Modifier.height(4.dp))
            MarkdownText(
                text = answerText,
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun ChoiceOptionRow(
    label: String,
    text: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    mark: Boolean? = null,
) {
    val container = when (mark) {
        true -> MaterialTheme.colorScheme.primaryContainer
        false -> MaterialTheme.colorScheme.errorContainer
        null -> if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
        }
    }
    val borderColor = when (mark) {
        true -> MaterialTheme.colorScheme.primary
        false -> MaterialTheme.colorScheme.error
        null -> if (selected) MaterialTheme.colorScheme.primary else Color.Transparent
    }

    Surface(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = container,
        border = BorderStroke(width = 1.dp, color = borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(
                selected = selected,
                onClick = onClick,
                enabled = enabled,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "$label. $text",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            when (mark) {
                true -> Text(
                    text = "✓ Correct",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                )

                false -> Text(
                    text = "✕ Incorrect",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.error,
                )

                null -> Unit
            }
        }
    }
}

@Composable
private fun StatPillRow(
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(8.dp),
    content: @Composable FlowRowScope.() -> Unit,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = horizontalArrangement,
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content,
    )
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
            maxLines = 1,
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
    title: String,
    yaml: String,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            SelectionContainer {
                Text(
                    text = yaml,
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

fun generatePdfFileName(document: QuestionDocument): String {
    val rawBase = document.sourceName
        .substringAfterLast('/')
        .substringBeforeLast('.')
        .ifBlank { document.title }
    val base = rawBase
        .replace(Regex("[^A-Za-z0-9._-]"), "-")
        .trim('-')
        .ifBlank { "questions" }
    return "$base.pdf"
}

sealed interface PdfExportResult {
    data class Success(val fileName: String) : PdfExportResult
    data class Failure(val message: String) : PdfExportResult
}

suspend fun exportDocumentToPdf(document: QuestionDocument): PdfExportResult = withContext(Dispatchers.Default) {
    val suggestedName = generatePdfFileName(document)
    val savePath = getPlatform().choosePdfSaveLocation(suggestedName) ?: return@withContext PdfExportResult.Failure("Save location not chosen")
    val success = getPlatform().exportToPdf(document, savePath)
    if (success) {
        PdfExportResult.Success(savePath)
    } else {
        PdfExportResult.Failure("PDF export failed or not supported on this platform")
    }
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
