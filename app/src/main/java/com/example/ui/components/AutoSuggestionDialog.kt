package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.StarRate
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.domain.engagement.SuggestionDecision
import com.example.domain.engagement.SuggestionType

@Composable
fun AutoSuggestionDialog(
    decision: SuggestionDecision.Show,
    availableVersionName: String,
    onAccept: () -> Unit,
    onDefer: () -> Unit,
    onOptOut: () -> Unit
) {
    val (icon, headline, body, primaryLabel, deferLabel, optOutLabel) = when (decision.type) {
        SuggestionType.UPDATE -> SuggestionCopy(
            icon = Icons.Default.SystemUpdate,
            headline = if (availableVersionName.isNotBlank()) {
                "${androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_update_title)} (v$availableVersionName)"
            } else {
                androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_update_title)
            },
            body = androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_update_desc),
            primaryLabel = androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_btn_update),
            deferLabel = androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_btn_later),
            optOutLabel = androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_btn_never)
        )
        SuggestionType.RATE -> SuggestionCopy(
            icon = Icons.Default.StarRate,
            headline = androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_rate_title),
            body = androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_rate_desc),
            primaryLabel = androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_btn_rate),
            deferLabel = androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_btn_later),
            optOutLabel = androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_btn_never)
        )
        SuggestionType.SHARE -> SuggestionCopy(
            icon = Icons.Default.Share,
            headline = androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_share_title),
            body = androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_share_desc),
            primaryLabel = androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_btn_share),
            deferLabel = androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_btn_later),
            optOutLabel = androidx.compose.ui.res.stringResource(com.example.R.string.suggestion_btn_never)
        )
    }

    Dialog(onDismissRequest = onDefer) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("auto_suggestion_dialog_${decision.type.name.lowercase()}")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(44.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = icon,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = headline,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Shown after ${decision.moment.label.lowercase()}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(2.dp))

                Button(
                    onClick = onAccept,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("auto_suggestion_accept_button"),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text(primaryLabel)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDefer,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auto_suggestion_defer_button"),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(deferLabel)
                    }
                    TextButton(
                        onClick = onOptOut,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("auto_suggestion_opt_out_button")
                    ) {
                        Text(optOutLabel, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

private data class SuggestionCopy(
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val headline: String,
    val body: String,
    val primaryLabel: String,
    val deferLabel: String,
    val optOutLabel: String
)

fun launchPlayStoreListing(context: Context): Boolean {
    val pkg = context.packageName
    val marketIntent = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$pkg")).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    val webIntent = Intent(
        Intent.ACTION_VIEW,
        Uri.parse("https://play.google.com/store/apps/details?id=$pkg")
    ).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching {
        context.startActivity(marketIntent)
        true
    }.getOrElse {
        runCatching {
            context.startActivity(webIntent)
            true
        }.getOrDefault(false)
    }
}

fun launchShareFinePrintApp(context: Context) {
    val pkg = context.packageName
    val shareText = "Check contracts for hidden traps and auto-renewals offline with FinePrint: https://play.google.com/store/apps/details?id=$pkg"
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, "FinePrint — Private Contract Reader")
        putExtra(Intent.EXTRA_TEXT, shareText)
    }
    runCatching {
        val chooser = Intent.createChooser(intent, "Share FinePrint").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
