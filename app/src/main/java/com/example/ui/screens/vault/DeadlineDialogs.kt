package com.example.ui.screens.vault

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.local.SavedContract

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomDeadlineDialog(
    contracts: List<SavedContract>,
    fixedContract: SavedContract? = null,
    onConfirm: (contract: SavedContract?, label: String, noteValue: String, daysFromNow: Int) -> Unit,
    onDismiss: () -> Unit
) {
    var label by remember { mutableStateOf("") }
    var noteValue by remember { mutableStateOf("") }
    var selectedContractId by remember { mutableStateOf(fixedContract?.id ?: contracts.firstOrNull()?.id) }
    var selectedDays by remember { mutableIntStateOf(30) }
    var customDaysText by remember { mutableStateOf("30") }

    val dayPresets = listOf(7, 14, 30, 60, 90)
    val parsedDays = customDaysText.trim().toIntOrNull()?.coerceIn(1, 1095) ?: selectedDays
    val selectedContract = fixedContract ?: contracts.firstOrNull { it.id == selectedContractId }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Custom Deadline") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Deadline Label") },
                    placeholder = { Text("e.g., Lease Renewal Notice") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_deadline_label_input")
                )

                OutlinedTextField(
                    value = noteValue,
                    onValueChange = { noteValue = it },
                    label = { Text("Action / Amount (optional)") },
                    placeholder = { Text("e.g., Send 30-day email opt-out") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_deadline_value_input")
                )

                if (fixedContract == null && contracts.isNotEmpty()) {
                    Text(
                        text = "Linked Contract",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        contracts.take(5).forEach { contract ->
                            FilterChip(
                                selected = selectedContractId == contract.id,
                                onClick = { selectedContractId = contract.id },
                                label = { Text(contract.title.take(22)) }
                            )
                        }
                        FilterChip(
                            selected = selectedContractId == null,
                            onClick = { selectedContractId = null },
                            label = { Text("General") }
                        )
                    }
                }

                Text(
                    text = "Alert in how many days?",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    dayPresets.forEach { preset ->
                        FilterChip(
                            selected = parsedDays == preset,
                            onClick = {
                                selectedDays = preset
                                customDaysText = preset.toString()
                            },
                            label = { Text("${preset}d") },
                            modifier = Modifier.testTag("custom_deadline_preset_$preset")
                        )
                    }
                }

                OutlinedTextField(
                    value = customDaysText,
                    onValueChange = { next ->
                        if (next.all { it.isDigit() } && next.length <= 4) {
                            customDaysText = next
                            next.toIntOrNull()?.let { selectedDays = it.coerceIn(1, 1095) }
                        }
                    },
                    label = { Text("Or exact days from today (1–1095)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("custom_deadline_days_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanLabel = label.trim().ifBlank { "Contract Renewal Check" }
                    val cleanNote = noteValue.trim().ifBlank { "In $parsedDays day${if (parsedDays == 1) "" else "s"}" }
                    onConfirm(selectedContract, cleanLabel, cleanNote, parsedDays)
                },
                modifier = Modifier
                    .padding(horizontal = 4.dp)
                    .testTag("custom_deadline_confirm_button")
            ) {
                Text("Save Alert")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
