package com.onyxmind.app.ui.download

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.onyxmind.app.R
import com.onyxmind.app.domain.model.CatalogModel
import com.onyxmind.app.domain.model.DownloadErrorCode
import com.onyxmind.app.domain.model.DownloadStartResult
import com.onyxmind.app.domain.model.DownloadStatus
import com.onyxmind.app.ui.components.OnyxBackground
import com.onyxmind.app.ui.components.OnyxBrain
import com.onyxmind.app.ui.components.OnyxDangerButton
import com.onyxmind.app.ui.components.OnyxEmptyState
import com.onyxmind.app.ui.components.OnyxIconButton
import com.onyxmind.app.ui.components.OnyxPrimaryButton
import com.onyxmind.app.ui.components.OnyxProgressTrack
import com.onyxmind.app.ui.components.OnyxSecondaryButton
import com.onyxmind.app.ui.components.OnyxTextButton
import com.onyxmind.app.ui.icons.OnyxIcons
import com.onyxmind.app.ui.theme.OnyxColors
import com.onyxmind.app.ui.theme.OnyxDimensions
import com.onyxmind.app.ui.theme.OnyxTechnicalTypography
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

@Composable
fun DownloadScreen(
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: DownloadViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    var showCancelDialog by rememberSaveable { mutableStateOf(false) }
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    val download = state.download
    val isActive = download?.isActive == true
    val isAvailable = state.locallyAvailable
    val title = when {
        isAvailable -> R.string.download_title_available
        !state.sourceAvailable -> R.string.download_title_blocked
        download?.status == DownloadStatus.Queued -> R.string.download_title_queued
        download?.status == DownloadStatus.Downloading -> R.string.download_title_running
        download?.status == DownloadStatus.Verifying -> R.string.download_title_verifying
        download?.status == DownloadStatus.Cancelled -> R.string.download_title_cancelled
        download?.status == DownloadStatus.Failed -> R.string.download_title_failed
        else -> R.string.download_title_idle
    }

    OnyxBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OnyxIconButton(
                    icon = OnyxIcons.ChevronLeft,
                    contentDescription = stringResource(R.string.action_back),
                    onClick = onBack,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.download_eyebrow),
                        style = OnyxTechnicalTypography.Eyebrow,
                        color = OnyxColors.Green,
                    )
                    Text(
                        text = stringResource(title),
                        style = MaterialTheme.typography.titleLarge,
                        color = OnyxColors.OffWhite,
                    )
                }
                Spacer(Modifier.size(OnyxDimensions.IconButtonSize))
            }

            state.model?.let { model ->
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    DownloadContent(state = state, model = model)
                }
                when {
                    isActive -> {
                        OnyxSecondaryButton(
                            text = stringResource(R.string.action_keep_in_background),
                            onClick = onBack,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(8.dp))
                        OnyxDangerButton(
                            text = stringResource(R.string.action_cancel_download),
                            onClick = { showCancelDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            enabled = download?.cancellationRequested == false,
                            leadingIcon = OnyxIcons.Close,
                        )
                    }
                    isAvailable -> {
                        OnyxPrimaryButton(
                            text = stringResource(R.string.action_back_to_models),
                            onClick = onBack,
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = OnyxIcons.Check,
                        )
                    }
                    !state.sourceAvailable -> {
                        OnyxPrimaryButton(
                            text = stringResource(R.string.action_source_unavailable),
                            onClick = {
                                onShowMessage(context.getString(R.string.feedback_download_source_unavailable))
                            },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = OnyxIcons.AlertTriangle,
                        )
                    }
                    else -> {
                        OnyxPrimaryButton(
                            text = stringResource(
                                if (download?.status == DownloadStatus.Failed ||
                                    download?.status == DownloadStatus.Cancelled
                                ) {
                                    R.string.action_retry
                                } else {
                                    R.string.action_start_download
                                },
                            ),
                            onClick = {
                                coroutineScope.launch {
                                    val result = viewModel.startDownload()
                                    val message = startResultMessage(context, result)
                                    if (message != null) onShowMessage(message)
                                    if (result == DownloadStartResult.Scheduled &&
                                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
                                    ) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            leadingIcon = OnyxIcons.Download,
                        )
                    }
                }
                Spacer(Modifier.height(20.dp))
            } ?: Column(modifier = Modifier.weight(1f)) {
                OnyxEmptyState(
                    title = stringResource(R.string.download_missing_title),
                    body = stringResource(R.string.download_missing_body),
                    icon = OnyxIcons.AlertTriangle,
                )
                OnyxSecondaryButton(
                    text = stringResource(R.string.action_back),
                    onClick = onBack,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showCancelDialog) {
        AlertDialog(
            onDismissRequest = { showCancelDialog = false },
            title = { Text(stringResource(R.string.download_cancel_title)) },
            text = { Text(stringResource(R.string.download_cancel_body)) },
            confirmButton = {
                OnyxDangerButton(
                    text = stringResource(R.string.download_cancel_confirm),
                    onClick = {
                        showCancelDialog = false
                        coroutineScope.launch {
                            viewModel.cancelDownload()
                            onShowMessage(context.getString(R.string.feedback_download_cancelled))
                        }
                    },
                )
            },
            dismissButton = {
                OnyxTextButton(
                    text = stringResource(R.string.download_cancel_dismiss),
                    onClick = { showCancelDialog = false },
                )
            },
        )
    }
}

private fun startResultMessage(
    context: android.content.Context,
    result: DownloadStartResult,
): String? = when (result) {
    DownloadStartResult.Scheduled -> context.getString(R.string.feedback_download_scheduled)
    DownloadStartResult.UnknownModel,
    DownloadStartResult.SourceUnavailable -> context.getString(R.string.feedback_download_source_unavailable)
    DownloadStartResult.AlreadyAvailable -> context.getString(R.string.feedback_download_already_available)
    DownloadStartResult.AlreadyActive -> context.getString(R.string.feedback_download_already_active)
    is DownloadStartResult.AnotherDownloadActive ->
        context.getString(R.string.feedback_download_other_active)
    is DownloadStartResult.InsufficientStorage -> context.getString(
        R.string.feedback_download_insufficient_storage,
        formatBytes(result.requiredBytes),
        formatBytes(result.availableBytes),
    )
    DownloadStartResult.StorageCheckFailed ->
        context.getString(R.string.feedback_download_storage_failed)
    DownloadStartResult.SchedulingFailed -> context.getString(R.string.download_error_scheduling)
}

@Composable
private fun DownloadContent(
    state: DownloadUiState,
    model: CatalogModel,
) {
    val download = state.download
    val available = state.locallyAvailable
    val expectedBytes = download?.expectedBytes ?: state.storageCheck.expectedBytes
    val downloadedBytes = when {
        available -> expectedBytes ?: 0L
        else -> download?.downloadedBytes ?: 0L
    }
    val percent = if (available) {
        100
    } else if (expectedBytes != null && expectedBytes > 0L) {
        (downloadedBytes.toDouble() * 100.0 / expectedBytes).roundToInt().coerceIn(0, 100)
    } else {
        0
    }
    val statusText = when {
        available -> stringResource(R.string.download_status_available)
        !state.sourceAvailable -> stringResource(R.string.download_status_blocked)
        download?.status == DownloadStatus.Failed -> downloadErrorMessage(download.errorCode)
        download?.status == DownloadStatus.Cancelled -> stringResource(R.string.download_status_cancelled)
        download?.status == DownloadStatus.Verifying -> stringResource(R.string.download_status_verifying)
        download?.cancellationRequested == true -> stringResource(R.string.download_status_cancelling)
        download?.status == DownloadStatus.Downloading -> stringResource(R.string.download_status_running)
        download?.status == DownloadStatus.Queued -> stringResource(R.string.download_status_queued)
        else -> stringResource(R.string.download_not_started)
    }

    Spacer(Modifier.height(8.dp))
    Box(
        modifier = Modifier
            .padding(vertical = 24.dp)
            .size(146.dp)
            .border(OnyxDimensions.BorderWidth, OnyxColors.Line, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier = Modifier
                .size(124.dp)
                .border(OnyxDimensions.BorderWidth, OnyxColors.GreenBorder, CircleShape),
        )
        OnyxBrain(
            modifier = Modifier
                .size(width = 116.dp, height = 108.dp)
                .clip(CircleShape),
        )
    }
    Text(
        text = stringResource(R.string.download_source),
        style = OnyxTechnicalTypography.Eyebrow,
        color = OnyxColors.Green,
    )
    Spacer(Modifier.height(9.dp))
    Text(
        text = model.name,
        style = MaterialTheme.typography.headlineSmall,
        color = OnyxColors.OffWhite,
        textAlign = TextAlign.Center,
    )
    Spacer(Modifier.height(8.dp))
    Text(
        text = "${model.quantization} · ${model.size}",
        style = MaterialTheme.typography.bodyMedium,
        color = OnyxColors.Muted,
    )

    Column(modifier = Modifier.fillMaxWidth().padding(top = 30.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 11.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text(
                text = stringResource(R.string.download_percent, percent),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium,
                color = OnyxColors.OffWhite,
            )
            Text(
                text = statusText,
                modifier = Modifier.weight(1.4f),
                textAlign = TextAlign.End,
                style = MaterialTheme.typography.bodySmall,
                color = if (download?.status == DownloadStatus.Failed) {
                    OnyxColors.Danger
                } else {
                    OnyxColors.Muted
                },
            )
        }
        OnyxProgressTrack(progress = percent / 100f)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = if (expectedBytes == null) {
                    stringResource(R.string.download_loaded_zero)
                } else {
                    stringResource(
                        R.string.download_loaded,
                        formatBytes(downloadedBytes),
                        formatBytes(expectedBytes),
                    )
                },
                style = OnyxTechnicalTypography.Numeric,
                color = OnyxColors.Muted,
            )
            Text(
                text = speedAndEtaText(download),
                style = OnyxTechnicalTypography.Numeric,
                color = OnyxColors.Muted,
            )
        }
    }

    StorageStatusCard(state = state)

    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 16.dp, bottom = 24.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            imageVector = OnyxIcons.ShieldCheck,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = OnyxColors.Green,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = stringResource(
                if (state.sourceAvailable) R.string.download_note else R.string.download_source_unavailable_body,
            ),
            style = MaterialTheme.typography.bodySmall,
            color = OnyxColors.Muted,
        )
    }
}

@Composable
private fun StorageStatusCard(state: DownloadUiState) {
    val download = state.download
    val check = state.storageCheck
    val requiredBytes = download?.requiredStorageBytes ?: check.requiredBytes
    val availableBytes = download?.availableStorageBytes ?: check.availableBytes
    val insufficient = download?.errorCode == DownloadErrorCode.InsufficientStorage ||
        (requiredBytes != null && availableBytes != null && availableBytes < requiredBytes)
    val title = when {
        !state.sourceAvailable -> stringResource(R.string.download_status_blocked)
        check.checkFailed -> stringResource(R.string.download_storage_failed)
        insufficient -> stringResource(R.string.download_storage_insufficient)
        requiredBytes != null && availableBytes != null -> stringResource(R.string.download_storage_checked)
        else -> stringResource(R.string.download_storage_title)
    }
    val body = when {
        !state.sourceAvailable -> stringResource(R.string.download_source_unavailable_body)
        check.checkFailed -> stringResource(R.string.download_storage_failed_body)
        requiredBytes != null && availableBytes != null -> stringResource(
            R.string.download_storage_checked_body,
            formatBytes(requiredBytes),
            formatBytes(availableBytes),
        )
        else -> stringResource(R.string.download_storage_body)
    }

    Surface(
        modifier = Modifier.fillMaxWidth().padding(top = 26.dp),
        shape = MaterialTheme.shapes.medium,
        color = OnyxColors.GreenPanel,
        border = BorderStroke(OnyxDimensions.BorderWidth, OnyxColors.GreenBorder),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = if (insufficient) OnyxIcons.AlertTriangle else OnyxIcons.HardDrive,
                contentDescription = null,
                tint = if (insufficient) OnyxColors.Warning else OnyxColors.Green,
            )
            Spacer(Modifier.width(12.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnyxColors.OffWhite,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = OnyxColors.Muted,
                )
            }
        }
    }
}

@Composable
private fun downloadErrorMessage(errorCode: DownloadErrorCode?): String = stringResource(
    when (errorCode) {
        DownloadErrorCode.Network -> R.string.download_error_network
        DownloadErrorCode.Http -> R.string.download_error_http
        DownloadErrorCode.SizeMismatch -> R.string.download_error_size
        DownloadErrorCode.HashMismatch -> R.string.download_error_hash
        DownloadErrorCode.InvalidGguf -> R.string.download_error_gguf
        DownloadErrorCode.InsufficientStorage -> R.string.download_storage_insufficient
        DownloadErrorCode.Storage -> R.string.download_error_storage
        DownloadErrorCode.Scheduling -> R.string.download_error_scheduling
        DownloadErrorCode.Interrupted -> R.string.download_error_interrupted
        DownloadErrorCode.AlreadyExists -> R.string.download_error_exists
        DownloadErrorCode.Unknown,
        null -> R.string.download_error_unknown
    },
)

private fun speedAndEtaText(download: com.onyxmind.app.domain.model.ModelDownload?): String {
    val speed = download?.bytesPerSecond
    val eta = download?.estimatedRemainingSeconds
    return when {
        speed != null && eta != null -> "${formatBytes(speed)}/s · ca. ${formatDuration(eta)}"
        speed != null -> "${formatBytes(speed)}/s"
        eta != null -> "ca. ${formatDuration(eta)}"
        else -> "—"
    }
}

private fun formatBytes(bytes: Long): String {
    val units = listOf("B", "KB", "MB", "GB", "TB")
    var value = bytes.toDouble()
    var unitIndex = 0
    while (value >= 1000.0 && unitIndex < units.lastIndex) {
        value /= 1000.0
        unitIndex += 1
    }
    return if (unitIndex == 0) {
        "$bytes ${units[unitIndex]}"
    } else {
        String.format(Locale.GERMANY, "%.1f %s", value, units[unitIndex])
    }
}

private fun formatDuration(seconds: Long): String {
    val safeSeconds = seconds.coerceAtLeast(0L)
    val hours = safeSeconds / 3600L
    val minutes = (safeSeconds % 3600L) / 60L
    val remainingSeconds = safeSeconds % 60L
    return if (hours > 0L) {
        String.format(Locale.GERMANY, "%d h %02d min", hours, minutes)
    } else {
        String.format(Locale.GERMANY, "%02d:%02d min", minutes, remainingSeconds)
    }
}

