package com.onyxmind.app.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.onyxmind.app.R
import com.onyxmind.app.ui.components.OnyxBackground
import com.onyxmind.app.ui.components.OnyxHeader
import com.onyxmind.app.ui.components.OnyxInlineMessage
import com.onyxmind.app.ui.components.OnyxMessageKind
import com.onyxmind.app.ui.components.OnyxPrimaryButton
import com.onyxmind.app.ui.components.OnyxSectionHeader
import com.onyxmind.app.ui.components.OnyxTextButton
import com.onyxmind.app.ui.icons.OnyxIcons
import com.onyxmind.app.ui.theme.OnyxColors
import com.onyxmind.app.ui.theme.OnyxDimensions
import com.onyxmind.app.ui.theme.OnyxTechnicalTypography
import java.util.Locale

@Composable
fun SettingsScreen(
    onShowMessage: (String) -> Unit,
    viewModel: SettingsViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val savedMessage = stringResource(R.string.feedback_settings_saved)
    val saveFailedMessage = stringResource(R.string.feedback_settings_save_failed)
    val readFailedMessage = stringResource(R.string.feedback_settings_read_failed)
    val resetMessage = stringResource(R.string.feedback_settings_reset)
    val defaultPrompt = stringResource(R.string.settings_system_prompt_default)
    val storageValue = state.resources?.let {
        stringResource(
            R.string.settings_storage_value,
            formatBytes(it.availableStorageBytes),
            formatBytes(it.totalStorageBytes),
        )
    } ?: stringResource(
        if (state.resourcesMeasured) R.string.settings_resource_measurement_failed
        else R.string.settings_not_measured
    )
    val ramValue = state.resources?.let {
        stringResource(
            R.string.settings_ram_value,
            formatBytes(it.availableRamBytes),
            formatBytes(it.totalRamBytes),
        )
    } ?: stringResource(
        if (state.resourcesMeasured) R.string.settings_resource_measurement_failed
        else R.string.settings_not_measured
    )

    LaunchedEffect(viewModel) {
        viewModel.refreshResources()
    }
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            onShowMessage(
                when (event) {
                    SettingsEvent.Saved -> savedMessage
                    SettingsEvent.SaveFailed -> saveFailedMessage
                    SettingsEvent.ReadFailed -> readFailedMessage
                },
            )
        }
    }

    OnyxBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 28.dp),
        ) {
            OnyxHeader(
                title = stringResource(R.string.settings_title),
                eyebrow = stringResource(R.string.settings_eyebrow),
            ) {
                Icon(
                    imageVector = OnyxIcons.Settings,
                    contentDescription = null,
                    modifier = Modifier.size(44.dp),
                    tint = OnyxColors.Green,
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OnyxSectionHeader(
                    title = stringResource(R.string.settings_behavior),
                    metadata = stringResource(R.string.settings_generation),
                )
                Text(
                    text = stringResource(R.string.settings_system_prompt),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                OutlinedTextField(
                    value = state.systemPromptOverride ?: defaultPrompt,
                    onValueChange = viewModel::updateSystemPrompt,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 112.dp),
                    textStyle = MaterialTheme.typography.bodyMedium,
                    shape = MaterialTheme.shapes.medium,
                    minLines = 4,
                    maxLines = 7,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = OnyxColors.OffWhite,
                        unfocusedTextColor = OnyxColors.OffWhite,
                        focusedContainerColor = OnyxColors.Surface,
                        unfocusedContainerColor = OnyxColors.Surface,
                        focusedBorderColor = OnyxColors.GreenBorder,
                        unfocusedBorderColor = OnyxColors.Line,
                        cursorColor = OnyxColors.Green,
                    ),
                )
                Text(
                    text = stringResource(R.string.settings_system_prompt_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = OnyxColors.Muted,
                )

                OnyxSettingSlider(
                    label = stringResource(R.string.settings_temperature),
                    value = state.temperature,
                    valueText = String.format(Locale.GERMANY, "%.2f", state.temperature),
                    valueRange = 0f..1.5f,
                    steps = 29,
                    lowLabel = stringResource(R.string.settings_temperature_low),
                    highLabel = stringResource(R.string.settings_temperature_high),
                    onValueChange = viewModel::updateTemperature,
                )
                OnyxSettingSlider(
                    label = stringResource(R.string.settings_top_p),
                    value = state.topP,
                    valueText = String.format(Locale.GERMANY, "%.2f", state.topP),
                    valueRange = 0.1f..1f,
                    steps = 17,
                    lowLabel = stringResource(R.string.settings_top_p_low),
                    highLabel = stringResource(R.string.settings_top_p_high),
                    onValueChange = viewModel::updateTopP,
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    OnyxSelectField(
                        label = stringResource(R.string.settings_max_tokens),
                        selectedValue = state.maxTokens,
                        options = tokenOptions(
                            values = listOf(512, 1024, 2048, 4096),
                            labels = listOf(
                                stringResource(R.string.settings_token_512),
                                stringResource(R.string.settings_token_1024),
                                stringResource(R.string.settings_token_2048),
                                stringResource(R.string.settings_token_4096),
                            ),
                        ),
                        onSelect = viewModel::updateMaxTokens,
                        modifier = Modifier.weight(1f),
                    )
                    OnyxSelectField(
                        label = stringResource(R.string.settings_context_length),
                        selectedValue = state.contextLength,
                        options = tokenOptions(
                            values = listOf(2048, 4096, 8192),
                            labels = listOf(
                                stringResource(R.string.settings_token_2048),
                                stringResource(R.string.settings_token_4096),
                                stringResource(R.string.settings_token_8192),
                            ),
                        ),
                        onSelect = viewModel::updateContextLength,
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(top = 26.dp, bottom = 26.dp),
                color = OnyxColors.Line,
            )

            OnyxSectionHeader(
                title = stringResource(R.string.settings_startup_storage),
                metadata = stringResource(R.string.settings_device),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 58.dp)
                    .clip(MaterialTheme.shapes.small)
                    .toggleable(
                        value = state.autoLoad,
                        role = Role.Switch,
                        onValueChange = viewModel::updateAutoLoad,
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.settings_auto_load),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = stringResource(R.string.settings_auto_load_help),
                        style = MaterialTheme.typography.bodySmall,
                        color = OnyxColors.Muted,
                    )
                }
                Spacer(Modifier.width(16.dp))
                Switch(
                    checked = state.autoLoad,
                    onCheckedChange = null,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = OnyxColors.ButtonText,
                        checkedTrackColor = OnyxColors.Green,
                        checkedBorderColor = OnyxColors.Green,
                        uncheckedThumbColor = OnyxColors.Muted,
                        uncheckedTrackColor = OnyxColors.Line,
                        uncheckedBorderColor = OnyxColors.Line,
                    ),
                )
            }

            ResourceRow(
                icon = OnyxIcons.Database,
                label = stringResource(R.string.settings_storage),
                value = storageValue,
            )
            ResourceRow(
                icon = OnyxIcons.Cpu,
                label = stringResource(R.string.settings_ram),
                value = ramValue,
            )
            state.resources?.takeIf { it.hasLowAvailableRam }?.let { resources ->
                OnyxInlineMessage(
                    title = stringResource(R.string.settings_low_ram_title),
                    body = stringResource(
                        R.string.settings_low_ram_body,
                        formatBytes(resources.availableRamBytes),
                        formatBytes(resources.lowMemoryThresholdBytes),
                    ),
                    kind = OnyxMessageKind.Warning,
                    modifier = Modifier.padding(top = 20.dp),
                )
            }

            OnyxInlineMessage(
                title = stringResource(R.string.settings_privacy_title),
                body = stringResource(R.string.settings_privacy_body) + "\n" +
                    stringResource(R.string.settings_privacy_storage),
                kind = OnyxMessageKind.Private,
                modifier = Modifier.padding(top = 26.dp),
            )

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(18.dp),
            ) {
                OnyxTextButton(
                    text = stringResource(R.string.action_defaults),
                    onClick = {
                        viewModel.resetSettings()
                        onShowMessage(resetMessage)
                    },
                    modifier = Modifier.weight(1f),
                    enabled = !state.isSaving,
                )
                OnyxPrimaryButton(
                    text = stringResource(R.string.action_save),
                    onClick = viewModel::saveSettings,
                    modifier = Modifier.weight(1f),
                    enabled = state.settingsLoaded && !state.isSaving,
                    leadingIcon = OnyxIcons.Check,
                )
            }
        }
    }
}

@Composable
private fun OnyxSettingSlider(
    label: String,
    value: Float,
    valueText: String,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    lowLabel: String,
    highLabel: String,
    onValueChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.padding(top = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            Surface(
                shape = MaterialTheme.shapes.extraSmall,
                color = OnyxColors.Surface,
                border = BorderStroke(OnyxDimensions.BorderWidth, OnyxColors.Line),
            ) {
                Text(
                    text = valueText,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = OnyxTechnicalTypography.Numeric,
                    color = OnyxColors.Green,
                )
            }
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = OnyxColors.Green,
                activeTrackColor = OnyxColors.Green,
                inactiveTrackColor = OnyxColors.Line,
            ),
        )
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(lowLabel, style = MaterialTheme.typography.bodySmall, color = OnyxColors.Muted)
            Text(highLabel, style = MaterialTheme.typography.bodySmall, color = OnyxColors.Muted)
        }
    }
}

@Composable
private fun OnyxSelectField(
    label: String,
    selectedValue: Int,
    options: List<Pair<Int, String>>,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = OnyxColors.Muted,
            minLines = 2,
        )
        Spacer(Modifier.height(8.dp))
        Surface(
            shape = MaterialTheme.shapes.small,
            color = OnyxColors.Surface,
            border = BorderStroke(OnyxDimensions.BorderWidth, OnyxColors.Line),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .clickable { expanded = true }
                    .padding(horizontal = 11.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = options.firstOrNull { it.first == selectedValue }?.second.orEmpty(),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = OnyxColors.OffWhite,
                )
                Icon(
                    imageVector = OnyxIcons.ArrowDown,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = OnyxColors.Muted,
                )
            }
            DropdownMenu(
                expanded = expanded,
                onDismissRequest = { expanded = false },
                modifier = Modifier.background(OnyxColors.SurfaceRaised),
            ) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = {
                            Text(option.second, color = OnyxColors.OffWhite)
                        },
                        onClick = {
                            onSelect(option.first)
                            expanded = false
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun ResourceRow(
    icon: ImageVector,
    label: String,
    value: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(17.dp),
            tint = OnyxColors.Muted,
        )
        Spacer(Modifier.width(9.dp))
        Text(
            text = label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = OnyxColors.Muted,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = OnyxColors.OffWhite,
        )
    }
}

private fun formatBytes(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.coerceAtLeast(0L).toDouble()
    var unitIndex = 0
    while (value >= 1000.0 && unitIndex < units.lastIndex) {
        value /= 1000.0
        unitIndex += 1
    }
    return if (unitIndex == 0) {
        "${bytes.coerceAtLeast(0L)} ${units[unitIndex]}"
    } else {
        String.format(Locale.GERMANY, "%.1f %s", value, units[unitIndex])
    }
}

private fun tokenOptions(
    values: List<Int>,
    labels: List<String>,
): List<Pair<Int, String>> = values.zip(labels)
