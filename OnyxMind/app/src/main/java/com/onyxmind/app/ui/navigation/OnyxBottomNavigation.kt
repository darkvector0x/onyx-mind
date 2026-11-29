package com.onyxmind.app.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.onyxmind.app.R
import com.onyxmind.app.ui.icons.OnyxIcons
import com.onyxmind.app.ui.theme.OnyxColors
import com.onyxmind.app.ui.theme.OnyxDimensions

private enum class TopLevelDestination(
    val route: String,
    @StringRes val labelRes: Int,
    val icon: ImageVector,
) {
    Start(OnyxRoute.Welcome.route, R.string.nav_start, OnyxIcons.Home),
    Models(OnyxRoute.Models.route, R.string.nav_models, OnyxIcons.Layers),
    Chat(OnyxRoute.Chat.route, R.string.nav_chat, OnyxIcons.MessageCircle),
    Settings(OnyxRoute.Settings.route, R.string.nav_settings, OnyxIcons.Settings),
}

@Composable
fun OnyxBottomNavigation(
    currentRoute: String?,
    onNavigate: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(OnyxColors.Navigation)
            .navigationBarsPadding(),
    ) {
        HorizontalDivider(color = OnyxColors.Line, thickness = OnyxDimensions.BorderWidth)
        Row(
            modifier = Modifier.fillMaxWidth().height(OnyxDimensions.BottomNavigationHeight),
        ) {
            TopLevelDestination.entries.forEach { destination ->
                val selected = currentRoute == destination.route
                val contentColor = if (selected) OnyxColors.Green else OnyxColors.Muted
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .selectable(
                            selected = selected,
                            role = Role.Tab,
                            onClick = { onNavigate(destination.route) },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(
                            imageVector = destination.icon,
                            contentDescription = null,
                            modifier = Modifier.size(20.dp),
                            tint = contentColor,
                        )
                        Text(
                            text = stringResource(destination.labelRes),
                            modifier = Modifier.padding(top = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = contentColor,
                        )
                    }
                    if (selected) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.BottomCenter)
                                .padding(bottom = 5.dp)
                                .size(4.dp)
                                .background(OnyxColors.Green, CircleShape),
                        )
                    }
                }
            }
        }
    }
}
