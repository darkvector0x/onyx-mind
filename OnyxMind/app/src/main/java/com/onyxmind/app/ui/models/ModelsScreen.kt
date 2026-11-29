package com.onyxmind.app.ui.models

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onyxmind.app.domain.model.CatalogModel
import com.onyxmind.app.domain.model.ImportedModel
import com.onyxmind.app.domain.model.ModelImportProgress
import com.onyxmind.app.domain.model.ModelImportResult
import com.onyxmind.app.domain.model.ModelSelectionResult
import com.onyxmind.app.domain.resources.RamPreflightResult
import com.onyxmind.app.domain.resources.RamPreflightStatus
import com.onyxmind.app.R
import com.onyxmind.app.ui.components.OnyxBackground
import com.onyxmind.app.ui.components.OnyxCard
import com.onyxmind.app.ui.components.OnyxEmptyState
import com.onyxmind.app.ui.components.OnyxFilterChip
import com.onyxmind.app.ui.components.OnyxHeader
import com.onyxmind.app.ui.components.OnyxIconButton
import com.onyxmind.app.ui.components.OnyxProgressTrack
import com.onyxmind.app.ui.components.OnyxStatus
import com.onyxmind.app.ui.components.OnyxStatusBadge
import com.onyxmind.app.ui.icons.OnyxIcons
import com.onyxmind.app.ui.theme.OnyxColors
import com.onyxmind.app.ui.theme.OnyxDimensions
import com.onyxmind.app.ui.theme.OnyxTechnicalTypography
import java.util.Locale
import kotlinx.coroutines.launch

@Composable
fun ModelsScreen(
    onDownloadModel: (String) -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: ModelsViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val coroutineScope = rememberCoroutineScope()
    val context = LocalContext.current
    val selectionSavedMessage = stringResource(R.string.feedback_model_selected)
    val selectionUnavailableMessage = stringResource(R.string.feedback_model_unavailable)
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            coroutineScope.launch {
                val result = viewModel.importModel(uri.toString())
                onShowMessage(importResultMessage(context, result))
            }
        }
    }
    val startImport = {
        if (!state.isImporting) importLauncher.launch(arrayOf("*/*"))
    }
    val selectModel: (String) -> Unit = { modelId ->
        coroutineScope.launch {
            val result = viewModel.selectActiveModel(modelId)
            if (result == ModelSelectionResult.Selected) {
                val ramResult = viewModel.checkRam(modelId)
                onShowMessage(
                    selectionSavedMessage + ramSelectionWarning(context, ramResult),
                )
            } else {
                onShowMessage(selectionUnavailableMessage)
            }
        }
    }

    OnyxBackground {
        LazyColumn(
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(start = 20.dp, top = 8.dp, end = 20.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                OnyxHeader(
                    title = stringResource(R.string.models_title),
                    eyebrow = stringResource(R.string.models_eyebrow),
                ) {
                    OnyxIconButton(
                        icon = OnyxIcons.Upload,
                        contentDescription = stringResource(R.string.action_import),
                        onClick = startImport,
                        enabled = !state.isImporting,
                        tint = OnyxColors.Green,
                    )
                }
            }
            item {
                DeviceCheckCard(
                    onClick = {
                        coroutineScope.launch {
                            onShowMessage(ramPreflightMessage(context, viewModel.checkRam()))
                        }
                    },
                )
            }
            item {
                FilterRow(
                    selected = state.filter,
                    onSelect = viewModel::selectFilter,
                )
            }
            if (state.visibleModels.isEmpty() && state.visibleImportedModels.isEmpty()) {
                item {
                    OnyxCard {
                        OnyxEmptyState(
                            title = stringResource(R.string.models_empty_title),
                            body = stringResource(R.string.models_empty_body),
                            icon = OnyxIcons.Layers,
                            action = {
                                Button(
                                    onClick = { viewModel.selectFilter(ModelFilter.All) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = OnyxColors.GreenSoft,
                                        contentColor = OnyxColors.Green,
                                    ),
                                ) {
                                    Text(stringResource(R.string.models_show_all))
                                }
                            },
                        )
                    }
                }
            } else {
                items(state.visibleModels, key = { it.id }) { model ->
                    ModelCard(
                        model = model,
                        selected = model.id == state.activeModelId,
                        downloaded = model.id in state.downloadedModelIds,
                        downloadable = model.id in state.downloadableModelIds,
                        download = state.activeDownload?.takeIf { it.modelId == model.id },
                        onDownload = { onDownloadModel(model.id) },
                        onSelect = { selectModel(model.id) },
                    )
                }
                items(state.visibleImportedModels, key = { it.id }) { model ->
                    ImportedModelCard(
                        model = model,
                        selected = model.id == state.activeModelId,
                        onSelect = { selectModel(model.id) },
                    )
                }
            }
            item {
                ImportRow(
                    isImporting = state.isImporting,
                    progress = state.importProgress,
                    onClick = startImport,
                )
            }
        }
    }
}

@Composable
private fun DeviceCheckCard(onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(role = Role.Button, onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = OnyxColors.Surface,
        border = BorderStroke(OnyxDimensions.BorderWidth, OnyxColors.Line),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = OnyxIcons.Cpu,
                contentDescription = null,
                tint = OnyxColors.Green,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.models_device_name),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = stringResource(R.string.models_device_target),
                    style = MaterialTheme.typography.bodySmall,
                    color = OnyxColors.Muted,
                )
            }
            Spacer(Modifier.width(8.dp))
            OnyxStatusBadge(
                text = stringResource(R.string.models_status_target),
                status = OnyxStatus.Neutral,
            )
        }
    }
}

@Composable
private fun FilterRow(
    selected: ModelFilter,
    onSelect: (ModelFilter) -> Unit,
) {
    val filters = listOf(
        ModelFilter.All to stringResource(R.string.models_filter_all),
        ModelFilter.Recommended to stringResource(R.string.models_filter_recommended),
        ModelFilter.Small to stringResource(R.string.models_filter_small),
        ModelFilter.Fast to stringResource(R.string.models_filter_fast),
        ModelFilter.Downloaded to stringResource(R.string.models_filter_downloaded),
    )
    LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        items(filters, key = { it.first.name }) { (filter, label) ->
            OnyxFilterChip(
                text = label,
                selected = selected == filter,
                onClick = { onSelect(filter) },
            )
        }
    }
}

@Composable
private fun ModelCard(
    model: CatalogModel,
    selected: Boolean,
    downloaded: Boolean,
    downloadable: Boolean,
    download: com.onyxmind.app.domain.model.ModelDownload?,
    onDownload: () -> Unit,
    onSelect: () -> Unit,
) {
    OnyxCard(selected = selected, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = if (selected) OnyxColors.GreenSoft else Color.Transparent,
                    border = BorderStroke(
                        OnyxDimensions.BorderWidth,
                        if (selected) OnyxColors.GreenBorder else OnyxColors.Line,
                    ),
                ) {
                    Icon(
                        imageVector = if (selected) OnyxIcons.Check else OnyxIcons.Layers,
                        contentDescription = null,
                        modifier = Modifier.padding(8.dp).size(18.dp),
                        tint = if (selected) OnyxColors.Green else OnyxColors.Muted,
                    )
                }
                Spacer(Modifier.width(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = model.family,
                        style = OnyxTechnicalTypography.Metadata,
                        color = OnyxColors.Muted,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = model.name,
                        style = MaterialTheme.typography.titleSmall,
                        color = OnyxColors.OffWhite,
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = OnyxIcons.CheckCircle,
                        contentDescription = null,
                        tint = OnyxColors.Green,
                    )
                }
            }

            Text(
                text = model.description,
                modifier = Modifier.padding(top = 13.dp, bottom = 15.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = OnyxColors.Muted,
            )

            HorizontalDivider(color = OnyxColors.Line)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ModelSpec(
                    label = stringResource(R.string.models_spec_size),
                    value = model.size,
                    modifier = Modifier.weight(1f),
                )
                ModelSpec(
                    label = stringResource(R.string.models_spec_ram),
                    value = model.ram,
                    modifier = Modifier.weight(1.15f),
                )
                ModelSpec(
                    label = stringResource(R.string.models_spec_quant),
                    value = model.quantization,
                    modifier = Modifier.weight(1f),
                )
            }
            HorizontalDivider(color = OnyxColors.Line)

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ModelStatus(
                    model = model,
                    selected = selected,
                    download = download,
                    modifier = Modifier.weight(1f),
                )
                Button(
                    onClick = if (downloaded && download == null) onSelect else onDownload,
                    modifier = Modifier.heightIn(min = 42.dp),
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OnyxColors.Green,
                        contentColor = OnyxColors.ButtonText,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                ) {
                    Icon(
                        imageVector = if (downloaded) OnyxIcons.Check else OnyxIcons.Download,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = stringResource(
                            when {
                                download != null -> R.string.action_view_download
                                selected -> R.string.action_model_selected
                                downloaded -> R.string.action_select_model
                                !downloadable -> R.string.action_source_unavailable
                                else -> R.string.action_download
                            },
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ImportedModelCard(
    model: ImportedModel,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    OnyxCard(selected = selected, modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Surface(
                    shape = RoundedCornerShape(11.dp),
                    color = if (selected) OnyxColors.GreenSoft else Color.Transparent,
                    border = BorderStroke(
                        OnyxDimensions.BorderWidth,
                        if (selected) OnyxColors.GreenBorder else OnyxColors.Line,
                    ),
                ) {
                    Icon(
                        imageVector = if (selected) OnyxIcons.Check else OnyxIcons.FileUp,
                        contentDescription = null,
                        modifier = Modifier.padding(8.dp).size(18.dp),
                        tint = if (selected) OnyxColors.Green else OnyxColors.Muted,
                    )
                }
                Spacer(Modifier.width(11.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.models_imported_eyebrow),
                        style = OnyxTechnicalTypography.Metadata,
                        color = OnyxColors.Muted,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = model.fileName,
                        style = MaterialTheme.typography.titleSmall,
                        color = OnyxColors.OffWhite,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (selected) {
                    Icon(
                        imageVector = OnyxIcons.CheckCircle,
                        contentDescription = null,
                        tint = OnyxColors.Green,
                    )
                }
            }

            Text(
                text = stringResource(R.string.models_imported_body),
                modifier = Modifier.padding(top = 13.dp, bottom = 15.dp),
                style = MaterialTheme.typography.bodyMedium,
                color = OnyxColors.Muted,
            )

            HorizontalDivider(color = OnyxColors.Line)
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ModelSpec(
                    label = stringResource(R.string.models_spec_size),
                    value = formatBytes(model.sizeBytes),
                    modifier = Modifier.weight(1f),
                )
                ModelSpec(
                    label = stringResource(R.string.models_spec_ram),
                    value = stringResource(R.string.models_imported_ram_unknown),
                    modifier = Modifier.weight(1.15f),
                )
            }
            HorizontalDivider(color = OnyxColors.Line)

            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = if (selected) OnyxIcons.CheckCircle else OnyxIcons.Check,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = if (selected) OnyxColors.Green else OnyxColors.Muted,
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = stringResource(
                            if (selected) R.string.models_status_active
                            else R.string.models_imported_status
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) OnyxColors.Green else OnyxColors.Muted,
                    )
                }
                Button(
                    onClick = onSelect,
                    modifier = Modifier.heightIn(min = 42.dp),
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OnyxColors.Green,
                        contentColor = OnyxColors.ButtonText,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                ) {
                    Icon(
                        imageVector = OnyxIcons.Check,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(7.dp))
                    Text(
                        text = stringResource(
                            if (selected) R.string.action_model_selected
                            else R.string.action_select_model
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun ModelSpec(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = OnyxTechnicalTypography.Metadata.copy(fontSize = 12.sp, letterSpacing = 0.6.sp),
            color = OnyxColors.Muted,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 13.sp),
            color = OnyxColors.OffWhite,
            maxLines = 1,
        )
    }
}

@Composable
private fun ModelStatus(
    model: CatalogModel,
    selected: Boolean,
    download: com.onyxmind.app.domain.model.ModelDownload?,
    modifier: Modifier = Modifier,
) {
    val text = when {
        selected -> stringResource(R.string.models_status_active)
        download?.status == com.onyxmind.app.domain.model.DownloadStatus.Verifying ->
            stringResource(R.string.models_status_download_verifying)
        download != null -> {
            val percent = (download.downloadedBytes * 100L / download.expectedBytes)
                .toInt().coerceIn(0, 100)
            stringResource(R.string.models_status_download_running, percent)
        }
        model.performanceWarning -> stringResource(R.string.models_status_warning)
        model.preferred -> stringResource(R.string.models_status_standard)
        model.recommended -> stringResource(R.string.models_status_recommended)
        else -> stringResource(R.string.models_status_not_downloaded)
    }
    val color = when {
        model.performanceWarning && !selected -> OnyxColors.Warning
        selected || download != null || model.recommended -> OnyxColors.Green
        else -> OnyxColors.Muted
    }
    val icon = when {
        selected -> OnyxIcons.CheckCircle
        download != null -> OnyxIcons.Download
        model.performanceWarning -> OnyxIcons.AlertTriangle
        model.recommended -> OnyxIcons.Zap
        else -> OnyxIcons.Download
    }
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = color,
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = color,
        )
    }
}

@Composable
private fun ImportRow(
    isImporting: Boolean,
    progress: ModelImportProgress?,
    onClick: () -> Unit,
) {
    val percent = progress
        ?.takeIf { it.totalBytes > 0L }
        ?.let {
            (it.copiedBytes.coerceIn(0L, it.totalBytes) * 100L / it.totalBytes)
                .toInt()
                .coerceIn(0, 100)
        }
        ?: 0
    Column {
        HorizontalDivider(color = OnyxColors.Line)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .clip(MaterialTheme.shapes.small)
                .clickable(
                    enabled = !isImporting,
                    role = Role.Button,
                    onClick = onClick,
                )
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = OnyxIcons.FileUp,
                contentDescription = null,
                tint = if (isImporting) OnyxColors.Green else OnyxColors.Muted,
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.models_import_title),
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnyxColors.OffWhite,
                )
                Text(
                    text = if (isImporting) {
                        stringResource(R.string.models_import_running, percent)
                    } else {
                        stringResource(R.string.models_import_body)
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = OnyxColors.Muted,
                )
                if (isImporting && progress != null) {
                    Text(
                        text = progress.fileName,
                        style = MaterialTheme.typography.bodySmall,
                        color = OnyxColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Icon(
                imageVector = OnyxIcons.ChevronRight,
                contentDescription = null,
                tint = OnyxColors.Muted,
            )
        }
        if (isImporting && progress != null) {
            OnyxProgressTrack(
                progress = percent / 100f,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
    }
}

internal fun importResultMessage(context: Context, result: ModelImportResult): String = when (result) {
    is ModelImportResult.Imported -> context.getString(
        if (result.assignedToCatalog) R.string.feedback_imported_catalog
        else R.string.feedback_imported_generic,
        result.fileName,
    )
    is ModelImportResult.Duplicate -> context.getString(
        R.string.feedback_import_duplicate,
        result.fileName,
    )
    is ModelImportResult.InsufficientStorage -> context.getString(
        R.string.feedback_import_insufficient_storage,
        formatBytes(result.requiredBytes),
        formatBytes(result.availableBytes),
    )
    ModelImportResult.AlreadyRunning -> context.getString(R.string.feedback_import_already_running)
    ModelImportResult.InvalidExtension -> context.getString(R.string.feedback_import_invalid_extension)
    ModelImportResult.SourceUnreadable -> context.getString(R.string.feedback_import_source_unreadable)
    ModelImportResult.SizeUnavailable -> context.getString(R.string.feedback_import_size_unavailable)
    ModelImportResult.SourceChanged -> context.getString(R.string.feedback_import_source_changed)
    ModelImportResult.InvalidGguf -> context.getString(R.string.feedback_import_invalid_gguf)
    ModelImportResult.Failed -> context.getString(R.string.feedback_import_failed)
    is ModelImportResult.TemporaryFileCleanupFailed -> context.getString(
        R.string.feedback_import_cleanup_failed,
        importResultMessage(context, result.cause),
    )
}

private fun ramPreflightMessage(context: Context, result: RamPreflightResult): String {
    val resources = result.resources
    return when (result.status) {
        RamPreflightStatus.MeasurementUnavailable ->
            context.getString(R.string.feedback_ram_measurement_unavailable)
        RamPreflightStatus.NoModelSelected ->
            context.getString(R.string.feedback_ram_no_model)
        RamPreflightStatus.ModelUnavailable ->
            context.getString(R.string.feedback_ram_model_unavailable)
        RamPreflightStatus.LowMemory -> if (resources != null) {
            context.getString(
                R.string.feedback_ram_low_memory,
                formatBytes(resources.availableRamBytes),
                formatBytes(resources.lowMemoryThresholdBytes),
            )
        } else {
            context.getString(R.string.feedback_ram_measurement_unavailable)
        }
        RamPreflightStatus.BelowModelFileSize -> if (resources != null && result.modelFileBytes != null) {
            context.getString(
                R.string.feedback_ram_below_model_file,
                formatBytes(resources.availableRamBytes),
                formatBytes(result.modelFileBytes),
            )
        } else {
            context.getString(R.string.feedback_ram_measurement_unavailable)
        }
        RamPreflightStatus.Unverified -> if (resources != null && result.modelFileBytes != null) {
            context.getString(
                R.string.feedback_ram_unverified,
                formatBytes(resources.availableRamBytes),
                formatBytes(result.modelFileBytes),
            )
        } else {
            context.getString(R.string.feedback_ram_measurement_unavailable)
        }
    }
}

private fun ramSelectionWarning(context: Context, result: RamPreflightResult): String =
    when (result.status) {
        RamPreflightStatus.NoModelSelected -> ""
        RamPreflightStatus.Unverified -> {
            val available = result.resources?.availableRamBytes
            if (available == null) {
                "\n" + ramPreflightMessage(context, result)
            } else {
                "\n" + context.getString(
                    R.string.feedback_ram_selection_unverified,
                    formatBytes(available),
                )
            }
        }
        else -> "\n" + ramPreflightMessage(context, result)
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
