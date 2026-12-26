package com.telegramtv.ui.navigation

/**
 * Navigation routes for the app.
 */
sealed class Screen(val route: String) {
    object Login : Screen("login")
    object Home : Screen("home")
    object Folder : Screen("folder/{folderId}") {
        fun createRoute(folderId: Int) = "folder/$folderId"
    }
    object Details : Screen("details/{fileId}") {
        fun createRoute(fileId: Int) = "details/$fileId"
    }
    object Player : Screen("player/{fileId}?startPosition={startPosition}") {
        fun createRoute(fileId: Int, startPosition: Long = 0L) = "player/$fileId?startPosition=$startPosition"
    }
    object Search : Screen("search")
    object Settings : Screen("settings")

    /** Serverless sign in: QR on TV, phone plus OTP on mobile. */
    object ServerlessLogin : Screen("serverless/login")

    /** Serverless library home and item details. */
    object ServerlessHome : Screen("serverless/home")
    object ServerlessDetails : Screen("serverless/details/{localFileId}") {
        fun createRoute(localFileId: Long) = "serverless/details/$localFileId"
    }

    /** Serverless player keyed by local library id. */
    object ServerlessPlayer : Screen("serverless/player/{localFileId}?startPosition={startPosition}") {
        fun createRoute(localFileId: Long, startPosition: Long = 0L) =
            "serverless/player/$localFileId?startPosition=$startPosition"
    }
}
