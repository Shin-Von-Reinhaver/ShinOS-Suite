package com.shinmanager.app.feature.files

import androidx.annotation.StringRes
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.shinmanager.app.R
import com.shinmanager.app.feature.files.domain.CaseMode
import com.shinmanager.app.feature.files.domain.RenameProblem

private const val PREVIEW_LIMIT = 100

/** Dialog ganti nama massal: pratinjau langsung; tombol Ganti nama hanya aktif bila tidak ada masalah. */
@Composable
internal fun BatchRenameDialog(state: RenameUiState, vm: FilesViewModel) {
    val spec = state.spec
    val changed = state.plan.count { it.changed }
    val problems = state.plan.count { it.problem != null }

    AlertDialog(
        onDismissRequest = vm::closeBatchRename,
        title = { Text(stringResource(R.string.rename_title, state.files.size)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                RenameField(R.string.rename_find, spec.find) { v -> vm.updateRenameSpec { it.copy(find = v) } }
                RenameField(R.string.rename_replace, spec.replace) { v -> vm.updateRenameSpec { it.copy(replace = v) } }
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Switch(checked = spec.regex, onCheckedChange = { v -> vm.updateRenameSpec { it.copy(regex = v) } })
                            Text(stringResource(R.string.rename_regex), style = MaterialTheme.typography.bodyMedium)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Switch(
                                checked = spec.caseSensitive,
                                onCheckedChange = { v -> vm.updateRenameSpec { it.copy(caseSensitive = v) } },
                            )
                            Text(stringResource(R.string.rename_case_sensitive), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                RenameField(R.string.rename_prefix, spec.prefix) { v -> vm.updateRenameSpec { it.copy(prefix = v) } }
                RenameField(R.string.rename_suffix, spec.suffix) { v -> vm.updateRenameSpec { it.copy(suffix = v) } }
                RenameField(R.string.rename_ext, spec.newExtension.orEmpty()) { v ->
                    vm.updateRenameSpec { it.copy(newExtension = v.ifEmpty { null }) }
                }
                RenameField(
                    label = R.string.rename_counter,
                    value = spec.counterStart?.toString().orEmpty(),
                    keyboardType = KeyboardType.Number,
                ) { v -> vm.updateRenameSpec { it.copy(counterStart = v.toIntOrNull()?.takeIf { n -> n >= 0 }) } }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Switch(
                        checked = spec.counterAtEnd,
                        onCheckedChange = { v -> vm.updateRenameSpec { it.copy(counterAtEnd = v) } },
                    )
                    Text(stringResource(R.string.rename_counter_end), style = MaterialTheme.typography.bodyMedium)
                }
                TextButton(
                    onClick = {
                        vm.updateRenameSpec { it.copy(caseMode = CaseMode.entries[(it.caseMode.ordinal + 1) % CaseMode.entries.size]) }
                    },
                ) { Text(stringResource(caseModeLabel(spec.caseMode))) }

                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    shape = RoundedCornerShape(16.dp),
                ) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            stringResource(R.string.rename_preview, changed, problems),
                            style = MaterialTheme.typography.titleSmall,
                        )
                        state.plan.take(PREVIEW_LIMIT).forEach { item ->
                            val problem = item.problem?.let { " (${stringResource(problemLabel(it))})" }.orEmpty()
                            Text(
                                text = if (item.changed) "${item.oldName} → ${item.newName}$problem" else item.oldName,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (item.problem != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        if (state.plan.size > PREVIEW_LIMIT) {
                            Text(
                                stringResource(R.string.rename_preview_more, state.plan.size - PREVIEW_LIMIT),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = changed > 0 && problems == 0, onClick = vm::applyBatchRename) {
                Text(stringResource(R.string.rename_apply))
            }
        },
        dismissButton = {
            TextButton(onClick = vm::closeBatchRename) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun RenameField(
    @StringRes label: Int,
    value: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(stringResource(label)) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth(),
    )
}

@StringRes
private fun caseModeLabel(mode: CaseMode): Int = when (mode) {
    CaseMode.NONE -> R.string.rename_case_none
    CaseMode.LOWER -> R.string.rename_case_lower
    CaseMode.UPPER -> R.string.rename_case_upper
}

@StringRes
private fun problemLabel(problem: RenameProblem): Int = when (problem) {
    RenameProblem.INVALID_NAME -> R.string.rename_problem_invalid
    RenameProblem.DUPLICATE_TARGET -> R.string.rename_problem_duplicate
    RenameProblem.EXISTS_ON_DISK -> R.string.rename_problem_exists
    RenameProblem.INVALID_REGEX -> R.string.rename_problem_regex
}
