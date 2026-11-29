package com.onyxmind.app.ui.welcome

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.onyxmind.app.R
import com.onyxmind.app.ui.components.OnyxBackground
import com.onyxmind.app.ui.components.OnyxLogo
import com.onyxmind.app.ui.components.OnyxPrimaryButton
import com.onyxmind.app.ui.components.OnyxSecondaryButton
import com.onyxmind.app.ui.icons.OnyxIcons
import com.onyxmind.app.ui.theme.OnyxColors
import com.onyxmind.app.ui.theme.OnyxTechnicalTypography

@Composable
fun WelcomeScreen(
    onOpenModels: () -> Unit,
    onOpenChat: () -> Unit,
    onShowMessage: (String) -> Unit,
    viewModel: WelcomeViewModel = viewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val modelRequiredMessage = stringResource(R.string.feedback_model_required)

    OnyxBackground {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val logoSize = if (maxHeight < 720.dp) 190.dp else 250.dp
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.welcome_private_ai),
                        style = OnyxTechnicalTypography.Metadata,
                        color = OnyxColors.Green,
                    )
                    Text(
                        text = stringResource(R.string.welcome_version),
                        style = OnyxTechnicalTypography.Metadata,
                        color = OnyxColors.Muted,
                    )
                }

                Box(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(
                        modifier = Modifier.verticalScroll(rememberScrollState()),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        OnyxLogo(modifier = Modifier.size(logoSize))
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = stringResource(R.string.welcome_tagline),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontSize = 21.sp,
                                fontWeight = FontWeight.Medium,
                            ),
                            color = OnyxColors.OffWhite,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = stringResource(R.string.welcome_intro),
                            modifier = Modifier.widthIn(max = 340.dp),
                            style = MaterialTheme.typography.bodyMedium,
                            color = OnyxColors.Muted,
                            textAlign = TextAlign.Center,
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = OnyxIcons.ShieldCheck,
                        contentDescription = null,
                        modifier = Modifier.size(23.dp),
                        tint = OnyxColors.Green,
                    )
                    Spacer(Modifier.size(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.welcome_offline_title),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = OnyxColors.OffWhite,
                        )
                        Text(
                            text = stringResource(R.string.welcome_offline_body),
                            style = MaterialTheme.typography.bodySmall,
                            color = OnyxColors.Muted,
                        )
                    }
                }

                OnyxPrimaryButton(
                    text = stringResource(R.string.action_choose_model),
                    onClick = onOpenModels,
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = OnyxIcons.Layers,
                    trailingIcon = OnyxIcons.ChevronRight,
                )
                OnyxSecondaryButton(
                    text = stringResource(R.string.welcome_start_chat),
                    onClick = {
                        if (state.hasActiveModel) {
                            onOpenChat()
                        } else {
                            onOpenModels()
                            onShowMessage(modelRequiredMessage)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    leadingIcon = OnyxIcons.MessageCircle,
                )
                Spacer(Modifier.height(6.dp))
            }
        }
    }
}
