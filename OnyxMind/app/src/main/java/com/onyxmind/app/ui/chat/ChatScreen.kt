package com.onyxmind.app.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.onyxmind.app.R
import com.onyxmind.app.domain.chat.ChatMessageStatus
import com.onyxmind.app.domain.chat.ChatStatus
import com.onyxmind.app.domain.inference.ModelRuntimeStatus
import com.onyxmind.app.ui.components.OnyxBackground
import com.onyxmind.app.ui.components.OnyxCard
import com.onyxmind.app.ui.components.OnyxBrain
import com.onyxmind.app.ui.components.OnyxEmptyState
import com.onyxmind.app.ui.components.OnyxIconButton
import com.onyxmind.app.ui.components.OnyxPrimaryButton
import com.onyxmind.app.ui.components.OnyxStatus
import com.onyxmind.app.ui.components.OnyxStatusBadge
import com.onyxmind.app.ui.components.OnyxTextButton
import com.onyxmind.app.ui.icons.OnyxIcons
import com.onyxmind.app.ui.theme.OnyxColors
import com.onyxmind.app.ui.theme.OnyxDimensions
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(
    onChooseModel: () -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: ChatViewModel,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val modelRequiredMessage = stringResource(R.string.feedback_model_required)
    val emptyChatMessage = stringResource(R.string.feedback_new_chat_empty)
    val context = LocalContext.current
    val visibleRuntimeStatus = if (
        state.activeModelId != null && state.activeModelId == state.runtimeModelId
    ) {
        state.runtimeStatus
    } else {
        ModelRuntimeStatus.NotLoaded
    }

    LaunchedEffect(viewModel) {
        viewModel.feedback.collect { feedback ->
            val message = if (feedback.type == ChatFeedbackType.HistoryTruncated) {
                context.getString(feedback.messageResource(), feedback.removedMessages)
            } else {
                context.getString(feedback.messageResource())
            }
            onShowMessage(message)
        }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        viewModel.onAppBackground()
    }

    OnyxBackground {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .imePadding(),
        ) {
            ChatHeader(
                title = state.title.ifBlank { stringResource(R.string.chat_new_title) },
                activeModelName = state.activeModelName,
                runtimeStatus = visibleRuntimeStatus,
                modelSelectionEnabled = !state.isGenerating && !state.isRestoring,
                onChooseModel = onChooseModel,
                onNewChat = {
                    if (!viewModel.startNewChat()) onShowMessage(emptyChatMessage)
                },
                onHistory = viewModel::openHistory,
            )
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp, horizontal = 12.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = OnyxIcons.LockKeyhole,
                    contentDescription = null,
                    modifier = Modifier.size(12.dp),
                    tint = OnyxColors.Green,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.chat_local_session),
                    style = MaterialTheme.typography.bodySmall,
                    color = OnyxColors.Muted,
                )
            }
            HorizontalDivider(color = OnyxColors.Line)

            Box(
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                if (state.isRestoring) {
                    OnyxBrain(modifier = Modifier.size(width = 92.dp, height = 86.dp))
                } else if (state.messages.isEmpty()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        OnyxBrain(modifier = Modifier.size(width = 92.dp, height = 86.dp))
                        OnyxEmptyState(
                            title = stringResource(R.string.chat_no_model),
                            body = stringResource(R.string.chat_no_model_body),
                            action = {
                                OnyxPrimaryButton(
                                    text = stringResource(R.string.action_choose_model),
                                    onClick = onChooseModel,
                                )
                            },
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 22.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp),
                    ) {
                        items(state.messages, key = { it.id }) { message ->
                            ChatMessageBubble(message)
                        }
                    }
                }
            }

            when {
                state.isRestoring -> ThinkingRow(
                    text = stringResource(R.string.chat_status_restoring),
                    onStop = null,
                )
                state.isGenerating -> ThinkingRow(
                    text = generationStatusText(state),
                    onStop = viewModel::stopGeneration,
                )
            }

            ChatComposer(
                value = state.input,
                enabled = state.activeModelName != null && !state.isRestoring && !state.isGenerating,
                onValueChange = viewModel::updateInput,
                onSend = {
                    if (state.activeModelName == null) {
                        onChooseModel()
                        onShowMessage(modelRequiredMessage)
                    } else {
                        viewModel.sendMessage()
                    }
                },
            )
        }

        if (state.isHistoryOpen) {
            ModalBottomSheet(
                onDismissRequest = viewModel::closeHistory,
                containerColor = OnyxColors.SurfaceHover,
                contentColor = OnyxColors.OffWhite,
                dragHandle = {
                    Box(
                        modifier = Modifier
                            .padding(top = 12.dp, bottom = 8.dp)
                            .size(width = 40.dp, height = 4.dp)
                            .background(OnyxColors.Line, CircleShape),
                    )
                },
            ) {
                ChatHistoryContent(
                    state = state,
                    onOpenChat = { viewModel.openChat(it) },
                    onNewChat = {
                        if (!viewModel.startNewChat()) onShowMessage(emptyChatMessage)
                    },
                    onClose = viewModel::closeHistory,
                )
            }
        }
    }
}

private fun ChatFeedback.messageResource(): Int = when (type) {
    ChatFeedbackType.ModelRequired -> R.string.feedback_model_required
    ChatFeedbackType.ModelChanged -> R.string.feedback_chat_model_changed
    ChatFeedbackType.ModelUnavailable -> R.string.feedback_model_unavailable
    ChatFeedbackType.MeasurementUnavailable -> R.string.feedback_chat_measurement_unavailable
    ChatFeedbackType.LowMemory -> R.string.feedback_chat_low_memory
    ChatFeedbackType.InsufficientRam -> R.string.feedback_chat_insufficient_ram
    ChatFeedbackType.PreflightFailed -> R.string.feedback_chat_preflight_failed
    ChatFeedbackType.NativeLibraryUnavailable -> R.string.feedback_chat_native_unavailable
    ChatFeedbackType.LoadFailed -> R.string.feedback_chat_load_failed
    ChatFeedbackType.GenerationFailed -> R.string.feedback_chat_generation_failed
    ChatFeedbackType.PersistenceFailed -> R.string.feedback_chat_persistence_failed
    ChatFeedbackType.SettingsUnavailable -> R.string.feedback_chat_settings_unavailable
    ChatFeedbackType.ChatUnavailable -> R.string.feedback_chat_unavailable
    ChatFeedbackType.StopRequested -> R.string.feedback_chat_stop_requested
    ChatFeedbackType.Stopped -> R.string.feedback_chat_stopped
    ChatFeedbackType.StoppedEmpty -> R.string.feedback_chat_stopped_empty
    ChatFeedbackType.EmptyResponse -> R.string.feedback_chat_empty_response
    ChatFeedbackType.HistoryTruncated -> R.string.feedback_chat_history_truncated
}

@Composable
private fun ChatHistoryContent(
    state: ChatUiState,
    onOpenChat: (Long) -> Unit,
    onNewChat: () -> Unit,
    onClose: () -> Unit,
) {
    Text(
        text = stringResource(R.string.chat_history_title),
        modifier = Modifier.padding(horizontal = 22.dp),
        style = MaterialTheme.typography.headlineSmall,
    )
    OnyxTextButton(
        text = stringResource(R.string.action_new_chat),
        onClick = onNewChat,
        modifier = Modifier.padding(horizontal = 22.dp),
    )
    if (state.chats.isEmpty()) {
        OnyxEmptyState(
            title = stringResource(R.string.chat_history_empty_title),
            body = stringResource(R.string.chat_history_empty_body),
            icon = OnyxIcons.History,
        )
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp),
            contentPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items(state.chats, key = { it.id }) { chat ->
                ChatHistoryRow(
                    chat = chat,
                    selected = chat.id == state.currentChatId,
                    onClick = { onOpenChat(chat.id) },
                )
            }
        }
    }
    OnyxTextButton(
        text = stringResource(R.string.action_close),
        onClick = onClose,
        modifier = Modifier.padding(horizontal = 22.dp).padding(bottom = 24.dp),
    )
}

@Composable
private fun ChatHistoryRow(
    chat: ChatHistoryItemUi,
    selected: Boolean,
    onClick: () -> Unit,
) {
    OnyxCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .selectable(selected = selected, onClick = onClick, role = Role.Tab),
        selected = selected,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = chat.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = OnyxColors.OffWhite,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    text = formatHistoryTime(chat.updatedAtEpochMillis),
                    style = MaterialTheme.typography.bodySmall,
                    color = OnyxColors.Muted,
                )
            }
            Spacer(Modifier.width(10.dp))
            OnyxStatusBadge(
                text = chatStatusText(chat.status),
                status = when (chat.status) {
                    ChatStatus.Completed, ChatStatus.Generating -> OnyxStatus.Good
                    ChatStatus.Active -> OnyxStatus.Neutral
                    ChatStatus.Stopped, ChatStatus.Interrupted, ChatStatus.Failed -> OnyxStatus.Warning
                },
            )
        }
    }
}

private fun formatHistoryTime(timestamp: Long): String =
    SimpleDateFormat("dd.MM.yyyy · HH:mm", Locale.getDefault()).format(Date(timestamp))

@Composable
private fun chatStatusText(status: ChatStatus): String = stringResource(
    when (status) {
        ChatStatus.Active -> R.string.chat_status_active
        ChatStatus.Generating -> R.string.chat_status_generating
        ChatStatus.Completed -> R.string.chat_status_completed
        ChatStatus.Stopped -> R.string.chat_status_stopped
        ChatStatus.Interrupted -> R.string.chat_status_interrupted
        ChatStatus.Failed -> R.string.chat_status_failed
    },
)

@Composable
private fun ChatHeader(
    title: String,
    activeModelName: String?,
    runtimeStatus: ModelRuntimeStatus,
    modelSelectionEnabled: Boolean,
    onChooseModel: () -> Unit,
    onNewChat: () -> Unit,
    onHistory: () -> Unit,
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 12.dp, top = 10.dp, end = 4.dp, bottom = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OnyxBrain(modifier = Modifier.size(width = 43.dp, height = 40.dp))
            Spacer(Modifier.width(4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = OnyxColors.OffWhite,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = modelSelectionEnabled, onClick = onChooseModel)
                        .padding(vertical = 3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .background(
                                runtimeStatusColor(runtimeStatus),
                                CircleShape,
                            ),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = activeModelName ?: stringResource(R.string.chat_no_model),
                        style = MaterialTheme.typography.bodySmall,
                        color = OnyxColors.Muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = runtimeStatusText(runtimeStatus),
                    modifier = Modifier.padding(start = 11.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (runtimeStatus == ModelRuntimeStatus.Error) {
                        OnyxColors.Danger
                    } else {
                        OnyxColors.Muted
                    },
                )
            }
            OnyxIconButton(
                icon = OnyxIcons.Plus,
                contentDescription = stringResource(R.string.action_new_chat),
                onClick = onNewChat,
            )
            OnyxIconButton(
                icon = OnyxIcons.History,
                contentDescription = stringResource(R.string.action_history),
                onClick = onHistory,
            )
        }
        HorizontalDivider(color = OnyxColors.Line)
    }
}

@Composable
private fun ChatMessageBubble(message: ChatMessageUi) {
    val isUser = message.role == ChatRole.User
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isUser) Alignment.End else Alignment.Start,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(
                    if (isUser) R.string.chat_role_user else R.string.chat_role_assistant,
                ),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = if (isUser) OnyxColors.OffWhite else OnyxColors.Green,
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = message.time,
                style = MaterialTheme.typography.bodySmall,
                color = OnyxColors.Muted,
            )
        }
        Spacer(Modifier.height(6.dp))
        if (isUser || message.text.isNotEmpty()) {
            Surface(
                shape = if (isUser) {
                    RoundedCornerShape(topStart = 18.dp, topEnd = 6.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
                } else {
                    RoundedCornerShape(topStart = 6.dp, topEnd = 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp)
                },
                color = if (isUser) OnyxColors.GreenUserBubble else OnyxColors.SurfaceRaised,
                border = androidx.compose.foundation.BorderStroke(
                    OnyxDimensions.BorderWidth,
                    if (isUser) OnyxColors.GreenBorder else OnyxColors.Line,
                ),
            ) {
                Text(
                    text = message.text,
                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 13.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = OnyxColors.OffWhite,
                )
            }
        }
        if (!isUser) {
            Spacer(Modifier.height(6.dp))
            OnyxStatusBadge(
                text = messageStatusText(message.status),
                status = when (message.status) {
                    ChatMessageStatus.Streaming, ChatMessageStatus.Completed -> OnyxStatus.Good
                    ChatMessageStatus.Stopped,
                    ChatMessageStatus.Interrupted,
                    ChatMessageStatus.Failed,
                    -> OnyxStatus.Warning
                },
            )
        }
    }
}

@Composable
private fun messageStatusText(status: ChatMessageStatus): String = stringResource(
    when (status) {
        ChatMessageStatus.Streaming -> R.string.chat_message_streaming
        ChatMessageStatus.Completed -> R.string.chat_message_completed
        ChatMessageStatus.Stopped -> R.string.chat_message_stopped
        ChatMessageStatus.Interrupted -> R.string.chat_message_interrupted
        ChatMessageStatus.Failed -> R.string.chat_message_failed
    },
)

@Composable
private fun generationStatusText(state: ChatUiState): String = stringResource(
    when {
        state.isStopping -> R.string.chat_status_stopping
        state.hasStartedGeneration || state.runtimeStatus == ModelRuntimeStatus.Generating ->
            R.string.chat_thinking
        state.runtimeStatus == ModelRuntimeStatus.CheckingResources ->
            R.string.chat_runtime_checking_resources
        state.runtimeStatus == ModelRuntimeStatus.Loading -> R.string.chat_runtime_loading
        else -> R.string.chat_status_preparing
    },
)

@Composable
private fun runtimeStatusText(status: ModelRuntimeStatus): String = stringResource(
    when (status) {
        ModelRuntimeStatus.NotLoaded -> R.string.chat_runtime_not_loaded
        ModelRuntimeStatus.CheckingResources -> R.string.chat_runtime_checking_resources
        ModelRuntimeStatus.Loading -> R.string.chat_runtime_loading
        ModelRuntimeStatus.Ready -> R.string.chat_runtime_ready
        ModelRuntimeStatus.Generating -> R.string.chat_runtime_generating
        ModelRuntimeStatus.Unloading -> R.string.chat_runtime_unloading
        ModelRuntimeStatus.Error -> R.string.chat_runtime_error
    },
)

private fun runtimeStatusColor(status: ModelRuntimeStatus) = when (status) {
    ModelRuntimeStatus.Ready, ModelRuntimeStatus.Generating -> OnyxColors.Green
    ModelRuntimeStatus.CheckingResources,
    ModelRuntimeStatus.Loading,
    ModelRuntimeStatus.Unloading,
    -> OnyxColors.Warning
    ModelRuntimeStatus.Error -> OnyxColors.Danger
    ModelRuntimeStatus.NotLoaded -> OnyxColors.Muted
}

@Composable
private fun ThinkingRow(text: String, onStop: (() -> Unit)?) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            repeat(3) {
                Box(modifier = Modifier.padding(2.dp).size(5.dp).background(OnyxColors.Green, CircleShape))
            }
            Spacer(Modifier.width(7.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = OnyxColors.Muted,
            )
        }
        if (onStop != null) {
            OutlinedButton(onClick = onStop, shape = MaterialTheme.shapes.small) {
                Icon(OnyxIcons.Square, contentDescription = null, modifier = Modifier.size(13.dp))
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.chat_stop))
            }
        }
    }
}

@Composable
private fun ChatComposer(
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
    onSend: () -> Unit,
) {
    Surface(
        modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
        shape = MaterialTheme.shapes.large,
        color = OnyxColors.SurfaceRaised,
        border = androidx.compose.foundation.BorderStroke(OnyxDimensions.BorderWidth, OnyxColors.Line),
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, top = 7.dp, end = 7.dp, bottom = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f).heightIn(min = 40.dp),
                enabled = enabled,
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = OnyxColors.OffWhite),
                cursorBrush = SolidColor(OnyxColors.Green),
                maxLines = 5,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Send,
                ),
                keyboardActions = KeyboardActions(onSend = { if (enabled) onSend() }),
                decorationBox = { innerTextField ->
                    Box(contentAlignment = Alignment.CenterStart) {
                        if (value.isEmpty()) {
                            Text(
                                text = stringResource(
                                    if (enabled) R.string.chat_message_hint else R.string.chat_message_no_model,
                                ),
                                style = MaterialTheme.typography.bodyMedium,
                                color = OnyxColors.Muted,
                            )
                        }
                        innerTextField()
                    }
                },
            )
            IconButton(
                onClick = onSend,
                enabled = enabled && value.isNotBlank(),
                modifier = Modifier
                    .size(42.dp)
                    .background(
                        if (enabled && value.isNotBlank()) OnyxColors.Green else OnyxColors.Surface,
                        CircleShape,
                    ),
            ) {
                Icon(
                    imageVector = OnyxIcons.Send,
                    contentDescription = stringResource(R.string.action_send),
                    modifier = Modifier.size(18.dp),
                    tint = if (enabled && value.isNotBlank()) OnyxColors.ButtonText else OnyxColors.Muted,
                )
            }
        }
    }
}
