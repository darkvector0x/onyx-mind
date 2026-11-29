package com.onyxmind.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarData
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.onyxmind.app.R
import com.onyxmind.app.ui.icons.OnyxIcons
import com.onyxmind.app.ui.theme.OnyxColors
import com.onyxmind.app.ui.theme.OnyxMotion
import com.onyxmind.app.ui.theme.onyxAnimationSpec

@Composable
fun OnyxProgressTrack(
    progress: Float,
    modifier: Modifier = Modifier,
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = onyxAnimationSpec(OnyxMotion.Slow),
        label = "OnyxProgress",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(OnyxColors.SurfaceRaised),
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .fillMaxHeight()
                .fillMaxWidth(animatedProgress)
                .background(OnyxColors.Green),
        )
    }
}

@Composable
fun OnyxLoadingState(
    modifier: Modifier = Modifier,
    message: String? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(
            color = OnyxColors.Green,
            trackColor = OnyxColors.SurfaceRaised,
            strokeWidth = 3.dp,
        )
        message?.let {
            Spacer(Modifier.height(16.dp))
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = OnyxColors.Muted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun OnyxEmptyState(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    action: (@Composable () -> Unit)? = null,
) {
    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        icon?.let {
            Icon(
                imageVector = it,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = OnyxColors.Muted,
            )
            Spacer(Modifier.height(12.dp))
        }
        Text(
            text = title,
            modifier = Modifier.widthIn(max = 360.dp),
            style = MaterialTheme.typography.titleSmall,
            color = OnyxColors.OffWhite,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = body,
            modifier = Modifier.widthIn(max = 360.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = OnyxColors.Muted,
            textAlign = TextAlign.Center,
        )
        action?.let {
            Spacer(Modifier.height(20.dp))
            it()
        }
    }
}

@Composable
fun OnyxErrorState(
    title: String,
    message: String,
    modifier: Modifier = Modifier,
    onRetry: (() -> Unit)? = null,
) {
    OnyxEmptyState(
        title = title,
        body = message,
        modifier = modifier,
        icon = OnyxIcons.AlertTriangle,
        action = onRetry?.let { retry ->
            {
                OnyxSecondaryButton(
                    text = stringResource(R.string.action_retry),
                    onClick = retry,
                )
            }
        },
    )
}

@Composable
fun OnyxSnackbar(
    snackbarData: SnackbarData,
    modifier: Modifier = Modifier,
) {
    Snackbar(
        snackbarData = snackbarData,
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        containerColor = OnyxColors.GreenToast,
        contentColor = OnyxColors.OffWhite,
        actionColor = OnyxColors.Green,
        dismissActionContentColor = OnyxColors.Muted,
    )
}
