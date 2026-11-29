package com.onyxmind.app.ui.navigation

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavType
import com.onyxmind.app.OnyxMindApplication
import com.onyxmind.app.ui.chat.ChatScreen
import com.onyxmind.app.ui.chat.ChatViewModel
import com.onyxmind.app.ui.components.OnyxSnackbar
import com.onyxmind.app.ui.download.DownloadScreen
import com.onyxmind.app.ui.download.DownloadViewModel
import com.onyxmind.app.ui.models.ModelsScreen
import com.onyxmind.app.ui.models.ModelsViewModel
import com.onyxmind.app.ui.settings.SettingsScreen
import com.onyxmind.app.ui.settings.SettingsViewModel
import com.onyxmind.app.ui.theme.OnyxColors
import com.onyxmind.app.ui.theme.OnyxMindTheme
import com.onyxmind.app.ui.theme.OnyxMotion
import com.onyxmind.app.ui.theme.OnyxTheme
import com.onyxmind.app.ui.welcome.WelcomeScreen
import kotlinx.coroutines.launch

@Composable
fun OnyxMindApp() {
    OnyxMindTheme {
        val navController = rememberNavController()
        val application = LocalContext.current.applicationContext as OnyxMindApplication
        val snackbarHostState = remember { SnackbarHostState() }
        val coroutineScope = rememberCoroutineScope()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route ?: OnyxRoute.Welcome.route
        val animationDuration = if (OnyxTheme.reducedMotion) 0 else OnyxMotion.Standard
        val showBottomNavigation = currentRoute in setOf(
            OnyxRoute.Welcome.route,
            OnyxRoute.Models.route,
            OnyxRoute.Chat.route,
            OnyxRoute.Settings.route,
        )

        val showMessage: (String) -> Unit = { message ->
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(message)
            }
        }

        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = OnyxColors.Ink,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = {
                SnackbarHost(snackbarHostState) { OnyxSnackbar(it) }
            },
            bottomBar = {
                if (showBottomNavigation) {
                    OnyxBottomNavigation(
                        currentRoute = currentRoute,
                        onNavigate = navController::navigateTopLevel,
                    )
                }
            },
        ) { innerPadding ->
            NavHost(
                navController = navController,
                startDestination = OnyxRoute.Welcome.route,
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                enterTransition = { fadeIn(tween(animationDuration)) },
                exitTransition = { fadeOut(tween(animationDuration)) },
                popEnterTransition = { fadeIn(tween(animationDuration)) },
                popExitTransition = { fadeOut(tween(animationDuration)) },
            ) {
                composable(OnyxRoute.Welcome.route) {
                    WelcomeScreen(
                        onOpenModels = { navController.navigateTopLevel(OnyxRoute.Models.route) },
                        onOpenChat = { navController.navigateTopLevel(OnyxRoute.Chat.route) },
                        onShowMessage = showMessage,
                    )
                }
                composable(OnyxRoute.Models.route) {
                    val modelsViewModel: ModelsViewModel = viewModel {
                        ModelsViewModel(
                            repository = application.services.modelRepository,
                            downloadRepository = application.services.downloadRepository,
                            modelImporter = application.services.modelImporter,
                            ramPreflight = application.services.ramPreflight,
                        )
                    }
                    ModelsScreen(
                        onDownloadModel = { modelId ->
                            navController.navigate(OnyxRoute.Download.createRoute(modelId))
                        },
                        onShowMessage = showMessage,
                        viewModel = modelsViewModel,
                    )
                }
                composable(
                    route = OnyxRoute.Download.route,
                    arguments = listOf(
                        navArgument(OnyxRoute.Download.MODEL_ID) { type = NavType.StringType },
                    ),
                ) { backStackEntry ->
                    val modelId = checkNotNull(
                        backStackEntry.arguments?.getString(OnyxRoute.Download.MODEL_ID),
                    )
                    val downloadViewModel: DownloadViewModel = viewModel {
                        DownloadViewModel(
                            savedStateHandle = SavedStateHandle(
                                mapOf(OnyxRoute.Download.MODEL_ID to modelId),
                            ),
                            downloadRepository = application.services.downloadRepository,
                            modelRepository = application.services.modelRepository,
                        )
                    }
                    DownloadScreen(
                        onBack = {
                            if (!navController.popBackStack()) {
                                navController.navigateTopLevel(OnyxRoute.Models.route)
                            }
                        },
                        onShowMessage = showMessage,
                        viewModel = downloadViewModel,
                    )
                }
                composable(OnyxRoute.Chat.route) {
                    ChatScreen(
                        onChooseModel = { navController.navigateTopLevel(OnyxRoute.Models.route) },
                        onShowMessage = showMessage,
                        viewModel = viewModel {
                            ChatViewModel(
                                modelRepository = application.services.modelRepository,
                                modelRuntime = application.services.modelRuntime,
                                chatRepository = application.services.chatRepository,
                                settingsRepository = application.services.settingsRepository,
                                modelRevisionProvider = { modelId ->
                                    application.services.modelManifest.value.sourceFor(modelId)?.revision
                                },
                            )
                        },
                    )
                }
                composable(OnyxRoute.Settings.route) {
                    val settingsViewModel: SettingsViewModel = viewModel {
                        SettingsViewModel(
                            resourceReader = application.services.deviceResourceReader,
                            settingsRepository = application.services.settingsRepository,
                        )
                    }
                    SettingsScreen(
                        onShowMessage = showMessage,
                        viewModel = settingsViewModel,
                    )
                }
            }
        }
    }
}

private fun NavHostController.navigateTopLevel(route: String) {
    navigate(route) {
        popUpTo(graph.startDestinationId) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
