package com.onyxmind.app.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.onyxmind.app.ui.theme.OnyxColors
import com.onyxmind.app.ui.theme.OnyxDimensions

@Composable
fun OnyxPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
) {
    Button(
        onClick = onClick,
        modifier = modifier.heightIn(min = OnyxDimensions.ButtonHeight),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        colors = ButtonDefaults.buttonColors(
            containerColor = OnyxColors.Green,
            contentColor = OnyxColors.ButtonText,
            disabledContainerColor = OnyxColors.SurfaceRaised,
            disabledContentColor = OnyxColors.Muted,
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 13.dp),
    ) {
        OnyxButtonContent(text, leadingIcon, trailingIcon)
    }
}

@Composable
fun OnyxSecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
) {
    OnyxOutlinedButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        containerColor = OnyxColors.GreenSecondary,
        contentColor = OnyxColors.Green,
        borderColor = OnyxColors.GreenBorder,
    )
}

@Composable
fun OnyxDangerButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
) {
    OnyxOutlinedButton(
        text = text,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        leadingIcon = leadingIcon,
        trailingIcon = trailingIcon,
        containerColor = OnyxColors.DangerSoft,
        contentColor = OnyxColors.Danger,
        borderColor = OnyxColors.DangerBorder,
    )
}

@Composable
private fun OnyxOutlinedButton(
    text: String,
    onClick: () -> Unit,
    containerColor: Color,
    contentColor: Color,
    borderColor: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null,
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = OnyxDimensions.ButtonHeight),
        enabled = enabled,
        shape = MaterialTheme.shapes.medium,
        border = BorderStroke(OnyxDimensions.BorderWidth, if (enabled) borderColor else OnyxColors.Line),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = containerColor,
            contentColor = contentColor,
            disabledContainerColor = OnyxColors.Surface,
            disabledContentColor = OnyxColors.Muted,
        ),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 13.dp),
    ) {
        OnyxButtonContent(text, leadingIcon, trailingIcon)
    }
}

@Composable
private fun RowScope.OnyxButtonContent(
    text: String,
    leadingIcon: ImageVector?,
    trailingIcon: ImageVector?,
) {
    leadingIcon?.let {
        Icon(it, contentDescription = null, modifier = Modifier.size(OnyxDimensions.IconSize))
        Spacer(Modifier.width(10.dp))
    }
    Text(text = text, style = MaterialTheme.typography.labelLarge)
    trailingIcon?.let {
        Spacer(Modifier.width(10.dp))
        Icon(it, contentDescription = null, modifier = Modifier.size(OnyxDimensions.IconSize))
    }
}

@Composable
fun OnyxTextButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    TextButton(
        onClick = onClick,
        modifier = modifier.heightIn(min = 48.dp),
        enabled = enabled,
        colors = ButtonDefaults.textButtonColors(contentColor = OnyxColors.Muted),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                textDecoration = TextDecoration.Underline,
            ),
        )
    }
}

@Composable
fun OnyxIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = OnyxColors.Muted,
) {
    IconButton(
        onClick = onClick,
        modifier = modifier.size(OnyxDimensions.IconButtonSize),
        enabled = enabled,
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = tint,
            disabledContentColor = OnyxColors.Line,
        ),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(OnyxDimensions.IconSize),
        )
    }
}
