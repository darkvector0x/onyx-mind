package com.onyxmind.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.onyxmind.app.ui.icons.OnyxIcons
import com.onyxmind.app.ui.theme.OnyxColors
import com.onyxmind.app.ui.theme.OnyxDimensions
import com.onyxmind.app.ui.theme.OnyxTechnicalTypography

@Composable
fun OnyxBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(OnyxColors.Ink)
            .drawBehind {
                drawRect(
                    brush = Brush.radialGradient(
                        colors = listOf(OnyxColors.GreenGlowCenter, Color.Transparent),
                        center = Offset(size.width / 2f, size.height * 0.12f),
                        radius = size.width * 0.9f,
                    ),
                )
            },
        content = content,
    )
}

@Composable
fun OnyxCard(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    containerColor: Color = OnyxColors.Surface,
    content: @Composable () -> Unit,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        contentColor = OnyxColors.OffWhite,
        border = BorderStroke(
            width = OnyxDimensions.BorderWidth,
            color = if (selected) OnyxColors.Green else OnyxColors.Line,
        ),
        shadowElevation = 0.dp,
        tonalElevation = 0.dp,
        content = content,
    )
}

enum class OnyxStatus {
    Good,
    Neutral,
    Warning,
}

@Composable
fun OnyxStatusBadge(
    text: String,
    status: OnyxStatus,
    modifier: Modifier = Modifier,
) {
    val (background, foreground) = when (status) {
        OnyxStatus.Good -> OnyxColors.GreenSoft to OnyxColors.Green
        OnyxStatus.Neutral -> OnyxColors.SurfaceRaised to OnyxColors.Muted
        OnyxStatus.Warning -> OnyxColors.WarningSoft to OnyxColors.Warning
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(7.dp),
        color = background,
        contentColor = foreground,
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = OnyxTechnicalTypography.Numeric,
            maxLines = 1,
        )
    }
}

@Composable
fun OnyxFilterChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Surface(
        modifier = modifier
            .minimumInteractiveComponentSize()
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.Checkbox,
                onClick = onClick,
            ),
        shape = RoundedCornerShape(20.dp),
        color = if (selected) OnyxColors.Green else Color.Transparent,
        contentColor = when {
            !enabled -> OnyxColors.Line
            selected -> OnyxColors.ButtonText
            else -> OnyxColors.Muted
        },
        border = BorderStroke(
            OnyxDimensions.BorderWidth,
            if (selected) OnyxColors.Green else OnyxColors.Line,
        ),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            style = MaterialTheme.typography.labelMedium,
        )
    }
}

@Composable
fun OnyxHeader(
    title: String,
    modifier: Modifier = Modifier,
    eyebrow: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(top = 14.dp, bottom = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(modifier = Modifier.weight(1f)) {
            eyebrow?.let {
                Text(
                    text = it,
                    style = OnyxTechnicalTypography.Eyebrow,
                    color = OnyxColors.Green,
                )
                Spacer(Modifier.height(5.dp))
            }
            Text(
                text = title,
                style = MaterialTheme.typography.headlineMedium,
                color = OnyxColors.OffWhite,
            )
        }
        actions()
    }
}

@Composable
fun OnyxSectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    metadata: String? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().padding(bottom = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(
            text = title,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
            color = OnyxColors.OffWhite,
        )
        metadata?.let {
            Text(
                text = it,
                style = OnyxTechnicalTypography.Metadata,
                color = OnyxColors.Muted,
            )
        }
    }
}

enum class OnyxMessageKind {
    Info,
    Private,
    Warning,
    Error,
}

@Composable
fun OnyxInlineMessage(
    body: String,
    kind: OnyxMessageKind,
    modifier: Modifier = Modifier,
    title: String? = null,
) {
    val (container, border, accent, icon) = when (kind) {
        OnyxMessageKind.Info -> MessageStyle(
            OnyxColors.Surface,
            OnyxColors.Line,
            OnyxColors.Green,
            OnyxIcons.CheckCircle,
        )
        OnyxMessageKind.Private -> MessageStyle(
            OnyxColors.GreenPanel,
            OnyxColors.GreenBorder,
            OnyxColors.Green,
            OnyxIcons.ShieldCheck,
        )
        OnyxMessageKind.Warning -> MessageStyle(
            OnyxColors.WarningSoft,
            OnyxColors.WarningBorder,
            OnyxColors.Warning,
            OnyxIcons.AlertTriangle,
        )
        OnyxMessageKind.Error -> MessageStyle(
            OnyxColors.DangerSoft,
            OnyxColors.DangerBorder,
            OnyxColors.Danger,
            OnyxIcons.AlertTriangle,
        )
    }
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = container,
        border = BorderStroke(OnyxDimensions.BorderWidth, border),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(23.dp),
                tint = accent,
            )
            Spacer(Modifier.width(12.dp))
            Column {
                title?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                        color = OnyxColors.OffWhite,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (title == null) accent else OnyxColors.Muted,
                )
            }
        }
    }
}

@Composable
fun OnyxDivider(modifier: Modifier = Modifier) {
    HorizontalDivider(
        modifier = modifier,
        thickness = OnyxDimensions.BorderWidth,
        color = OnyxColors.Line,
    )
}

private data class MessageStyle(
    val container: Color,
    val border: Color,
    val accent: Color,
    val icon: ImageVector,
)
