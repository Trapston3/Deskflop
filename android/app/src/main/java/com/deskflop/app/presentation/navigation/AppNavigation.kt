package com.deskflop.app.presentation.navigation

import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.deskflop.app.presentation.connect.ConnectScreen
import com.deskflop.app.presentation.dashboard.DashboardScreen

/**
 * Navigation routes for the Deskflop app.
 *
 * Each screen is represented as a sealed class member with a unique [route] string.
 */
sealed class Screen(val route: String) {
    /** Manual IP connection screen — app entry point. */
    data object Connect : Screen("connect")

    /** Master dashboard with tab navigation. */
    data object Dashboard : Screen("dashboard")

    /** Screen Mirroring core view (Phase 5 provisioning). */
    data object ScreenMirror : Screen("screen_mirror")
}

/** Duration in ms for navigation transition animations. */
private const val NAV_ANIM_DURATION = 350

/**
 * Root navigation host for the Deskflop app.
 *
 * Start destination is [Screen.Connect]. On successful connection,
 * the user navigates to [Screen.Trackpad].
 */
@Composable
fun AppNavigation() {
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = Screen.Connect.route,
        enterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(NAV_ANIM_DURATION),
            ) + fadeIn(animationSpec = tween(NAV_ANIM_DURATION))
        },
        exitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.Start,
                animationSpec = tween(NAV_ANIM_DURATION),
            ) + fadeOut(animationSpec = tween(NAV_ANIM_DURATION))
        },
        popEnterTransition = {
            slideIntoContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(NAV_ANIM_DURATION),
            ) + fadeIn(animationSpec = tween(NAV_ANIM_DURATION))
        },
        popExitTransition = {
            slideOutOfContainer(
                towards = AnimatedContentTransitionScope.SlideDirection.End,
                animationSpec = tween(NAV_ANIM_DURATION),
            ) + fadeOut(animationSpec = tween(NAV_ANIM_DURATION))
        },
    ) {
        composable(route = Screen.Connect.route) {
            ConnectScreen(
                onConnected = {
                    navController.navigate(Screen.Dashboard.route) {
                        popUpTo(Screen.Connect.route) { inclusive = false }
                        launchSingleTop = true
                    }
                },
            )
        }

        composable(route = Screen.Dashboard.route) {
            DashboardScreen(
                onDisconnected = {
                    navController.navigate(Screen.Connect.route) {
                        popUpTo(Screen.Dashboard.route) { inclusive = true }
                        launchSingleTop = true
                    }
                },
            )
        }
    }
}
