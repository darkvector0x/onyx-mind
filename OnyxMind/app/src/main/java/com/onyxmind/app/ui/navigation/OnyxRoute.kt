package com.onyxmind.app.ui.navigation

sealed interface OnyxRoute {
    val route: String

    data object Welcome : OnyxRoute {
        override val route = "welcome"
    }
    data object Models : OnyxRoute {
        override val route = "models"
    }
    data object Chat : OnyxRoute {
        override val route = "chat"
    }
    data object Settings : OnyxRoute {
        override val route = "settings"
    }
    data object Download : OnyxRoute {
        const val MODEL_ID = "modelId"
        override val route = "download/{$MODEL_ID}"
        fun createRoute(modelId: String) = "download/$modelId"
    }
}
