package com.example.ui.screens.analysis

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.local.SavedContract
import com.example.domain.model.FindingSeverity
import com.example.domain.model.RiskSensitivity
import com.example.domain.privacy.LocalPiiRedactor
import com.example.domain.rules.PromptEscapeHatchBuilder
import com.example.domain.viewer.DocumentViewerUtils
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun DocumentViewerTab(
    contract: SavedContract,
    jumpQuote: String?,
    jumpSeverity: FindingSeverity?,
    jumpTriggerNonce: Int,
    onClearJumpHighlight: () -> Unit,
    onQuoteNotFound: () -> Unit,
    onCopyRedactedPrompt: (String) -> Unit,
    onSafeExportMessage: (String) -> Unit
) {
    val context = LocalContext.current
    var showRedacted by remember { mutableStateOf(false) }
    var searchQuery by rememberSaveable(contract.id) { mutableStateOf("") }
    var currentMatchIndex by rememberSaveable(contract.id) { mutableIntStateOf(0) }

    val redactionResult = remember(contract.rawText) { LocalPiiRedactor.redact(contract.rawText) }
    val displayedText = if (showRedacted) redactionResult.redactedText else contract.rawText
    val pages = remember(displayedText) { DocumentViewerUtils.splitIntoPages(displayedText) }
    val searchMatches = remember(pages, searchQuery) {
        DocumentViewerUtils.findSearchMatches(pages, searchQuery)
    }

    LaunchedEffect(searchMatches) {
        currentMatchIndex = 0
    }

    val activeMatch = searchMatches.getOrNull(currentMatchIndex)
    val listState = rememberLazyListState()

    val focusedPageIndex = remember(pages, jumpQuote) {
        val q = jumpQuote?.trim().orEmpty()
        if (q.isEmpty()) -1
        else pages.indexOfFirst { DocumentViewerUtils.findQuoteRange(it.text, q) != null }
    }

    LaunchedEffect(jumpTriggerNonce, jumpQuote, pages) {
        if (jumpTriggerNonce > 0 && !jumpQuote.isNullOrBlank()) {
            if (focusedPageIndex >= 0) {
                listState.animateScrollToItem(index = focusedPageIndex + 2)
            } else {
                onQuoteNotFound()
            }
        }
    }

    LaunchedEffect(activeMatch?.pageIndex, currentMatchIndex, searchQuery) {
        if (activeMatch != null) {
            listState.animateScrollToItem(index = activeMatch.pageIndex + 2)
        }
    }

    val safeExportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            val safeBody = DocumentViewerUtils.buildRedactedSafeExportText(
                title = contract.title,
                redactionResult = redactionResult
            )
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(safeBody.toByteArray(Charsets.UTF_8))
                }
            }.onSuccess {
                onSafeExportMessage("Saved PII-redacted safe copy (.txt).")
            }.onFailure {
                onSafeExportMessage("Unable to export safe copy.")
            }
        }
    }

    val redHighlight = MaterialTheme.colorScheme.errorContainer
    val amberHighlight = MaterialTheme.colorScheme.tertiaryContainer
    val activeJumpRed = MaterialTheme.colorScheme.error.copy(alpha = 0.28f)
    val activeJumpAmber = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.30f)
    val searchMatchBg = MaterialTheme.colorScheme.primaryContainer
    val activeSearchBg = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f)

    LazyColumn(
        state = listState,
        modifier = Modifier
            .fillMaxSize()
            .widthIn(max = 720.dp),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "doc_toggle_header") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Show PII-Redacted View", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "${pages.size} page${if (pages.size == 1) "" else "s"} · ${redactionResult.items.size} personal detail(s) masked locally",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = showRedacted,
                        onCheckedChange = { showRedacted = it },
                        modifier = Modifier.testTag("doc_toggle_redacted_switch")
                    )
                }
            }
        }

        item(key = "doc_search_bar") {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Find inside document...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("doc_search_input")
                    )

                    if (searchQuery.trim().length >= 2) {
                        Text(
                            text = if (searchMatches.isEmpty()) "0" else "${currentMatchIndex + 1}/${searchMatches.size}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                        IconButton(
                            enabled = searchMatches.isNotEmpty(),
                            onClick = {
                                if (searchMatches.isNotEmpty()) {
                                    currentMatchIndex = if (currentMatchIndex - 1 < 0) searchMatches.lastIndex else currentMatchIndex - 1
                                }
                            },
                            modifier = Modifier.testTag("doc_search_prev_button")
                        ) {
                            Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous match")
                        }
                        IconButton(
                            enabled = searchMatches.isNotEmpty(),
                            onClick = {
                                if (searchMatches.isNotEmpty()) {
                                    currentMatchIndex = (currentMatchIndex + 1) % searchMatches.size
                                }
                            },
                            modifier = Modifier.testTag("doc_search_next_button")
                        ) {
                            Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next match")
                        }
                    }
                }
            }
        }

        itemsIndexed(pages, key = { index, page -> "${page.pageLabel}_$index" }) { index, page ->
            val hasActiveSearch = activeMatch?.pageIndex == index
            val isFocusedPage = (index == focusedPageIndex && !jumpQuote.isNullOrBlank()) || hasActiveSearch
            val accentColor = when {
                hasActiveSearch -> MaterialTheme.colorScheme.primary
                jumpSeverity == FindingSeverity.RED_FLAG -> MaterialTheme.colorScheme.error
                jumpSeverity == FindingSeverity.WATCH_OUT -> MaterialTheme.colorScheme.tertiary
                jumpSeverity == FindingSeverity.MISSING_CLAUSE -> MaterialTheme.colorScheme.secondary
                else -> MaterialTheme.colorScheme.primary
            }
            val borderColor by animateColorAsState(
                targetValue = if (isFocusedPage) accentColor else MaterialTheme.colorScheme.outlineVariant,
                label = "page_highlight_border"
            )
            val cardBg by animateColorAsState(
                targetValue = if (isFocusedPage) accentColor.copy(alpha = 0.05f) else MaterialTheme.colorScheme.surface,
                label = "page_highlight_bg"
            )

            val annotatedPage = remember(
                page.text,
                contract.report.findings,
                jumpQuote,
                isFocusedPage,
                searchMatches,
                activeMatch,
                redHighlight,
                amberHighlight,
                activeJumpRed,
                activeJumpAmber,
                searchMatchBg,
                activeSearchBg
            ) {
                buildAnnotatedString {
                    append(page.text)
                    contract.report.findings.forEach { finding ->
                        val range = DocumentViewerUtils.findQuoteRange(page.text, finding.exactQuote)
                        if (range != null) {
                            val bg = if (finding.severity == FindingSeverity.RED_FLAG) redHighlight else amberHighlight
                            addStyle(
                                style = SpanStyle(background = bg, fontWeight = FontWeight.SemiBold),
                                start = range.first,
                                end = (range.last + 1).coerceAtMost(page.text.length)
                            )
                        }
                    }
                    if (index == focusedPageIndex && !jumpQuote.isNullOrBlank()) {
                        val jumpRange = DocumentViewerUtils.findQuoteRange(page.text, jumpQuote)
                        if (jumpRange != null) {
                            val strongBg = if (jumpSeverity == FindingSeverity.RED_FLAG) activeJumpRed else activeJumpAmber
                            addStyle(
                                style = SpanStyle(background = strongBg, fontWeight = FontWeight.Bold),
                                start = jumpRange.first,
                                end = (jumpRange.last + 1).coerceAtMost(page.text.length)
                            )
                        }
                    }
                    searchMatches.filter { it.pageIndex == index }.forEach { match ->
                        val isCurrent = match == activeMatch
                        addStyle(
                            style = SpanStyle(
                                background = if (isCurrent) activeSearchBg else searchMatchBg,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            start = match.startIndex,
                            end = match.endIndex.coerceAtMost(page.text.length)
                        )
                    }
                }
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = cardBg),
                border = BorderStroke(if (isFocusedPage) 2.dp else 1.dp, borderColor),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("doc_page_card_$index")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (isFocusedPage) accentColor else MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = page.pageLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isFocusedPage) Color.White else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }

                        if (index == focusedPageIndex && !jumpQuote.isNullOrBlank()) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = accentColor.copy(alpha = 0.14f)
                                ) {
                                    Text(
                                        text = "Highlighted Clause",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = accentColor,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                IconButton(
                                    onClick = onClearJumpHighlight,
                                    modifier = Modifier.testTag("clear_jump_highlight_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear highlight focus",
                                        modifier = Modifier.size(18.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = annotatedPage,
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        item(key = "export_and_prompt_footer") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        val safeName = contract.title.replace(Regex("[^a-zA-Z0-9_-]+"), "_").take(32)
                        safeExportLauncher.launch("${safeName}_redacted.txt")
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("doc_export_safe_copy_button")
                ) {
                    Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export PII-Redacted Safe Copy (.txt)")
                }

                OutlinedButton(
                    onClick = {
                        val prompt = PromptEscapeHatchBuilder.buildExternalAuditPrompt(
                            redactedText = redactionResult.redactedText,
                            contractType = contract.contractType,
                            userRole = contract.userRole,
                            sensitivity = RiskSensitivity.BALANCED,
                            outputLanguage = "English",
                            customWatchlist = emptyList()
                        )
                        onCopyRedactedPrompt(prompt)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copy Redacted Text + Expert Prompt")
                }
            }
        }

        item(key = "doc_bottom_spacer") { Spacer(modifier = Modifier.height(16.dp)) }
    }
}
