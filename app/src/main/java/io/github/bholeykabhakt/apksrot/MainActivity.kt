package io.github.bholeykabhakt.apksrot

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.bholeykabhakt.apksrot.ui.ChooseAppsRoute
import io.github.bholeykabhakt.apksrot.ui.DetailsRoute
import io.github.bholeykabhakt.apksrot.ui.DeveloperRoute
import io.github.bholeykabhakt.apksrot.ui.HomeRoute
import io.github.bholeykabhakt.apksrot.ui.SearchRoute
import io.github.bholeykabhakt.apksrot.ui.SettingsRoute
import io.github.bholeykabhakt.apksrot.ui.choose.ChooseAppsScreen
import io.github.bholeykabhakt.apksrot.ui.details.DetailsScreen
import io.github.bholeykabhakt.apksrot.ui.details.DetailsViewModel
import io.github.bholeykabhakt.apksrot.ui.developer.DeveloperScreen
import io.github.bholeykabhakt.apksrot.ui.developer.DeveloperViewModel
import io.github.bholeykabhakt.apksrot.ui.home.HomeScreen
import io.github.bholeykabhakt.apksrot.ui.search.SearchScreen
import io.github.bholeykabhakt.apksrot.ui.settings.SettingsScreen
import io.github.bholeykabhakt.apksrot.ui.theme.ApkSrotTheme
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    /** A package to open, from a new-version notification. */
    private val openPackage = MutableStateFlow<String?>(null)

    /** Set by the new-release notification: show ApkSrot's update on the home screen. */
    private val openAppUpdate = MutableStateFlow(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            openPackage.value = intent.getStringExtra(EXTRA_PACKAGE)
            openAppUpdate.value = intent.getBooleanExtra(EXTRA_APP_UPDATE, false)
        }
        setContent {
            ApkSrotTheme {
                val pending by openPackage.collectAsStateWithLifecycle()
                val appUpdate by openAppUpdate.collectAsStateWithLifecycle()
                ApkSrotNavHost(
                    openPackage = pending,
                    onOpened = { openPackage.value = null },
                    openAppUpdate = appUpdate,
                    onAppUpdateShown = { openAppUpdate.value = false },
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.getStringExtra(EXTRA_PACKAGE)?.let { openPackage.value = it }
        if (intent.getBooleanExtra(EXTRA_APP_UPDATE, false)) openAppUpdate.value = true
    }

    companion object {
        const val EXTRA_PACKAGE = "io.github.bholeykabhakt.apksrot.extra.PACKAGE"
        const val EXTRA_APP_UPDATE = "io.github.bholeykabhakt.apksrot.extra.APP_UPDATE"
    }
}

@Composable
private fun ApkSrotNavHost(
    openPackage: String?,
    onOpened: () -> Unit,
    openAppUpdate: Boolean,
    onAppUpdateShown: () -> Unit,
) {
    val navController = rememberNavController()
    LaunchedEffect(openAppUpdate) {
        // The update shows on the home screen, under whatever was open.
        if (openAppUpdate) navController.popBackStack(HomeRoute, inclusive = false)
    }
    LaunchedEffect(openPackage) {
        if (openPackage != null) {
            // Single-top would keep another app's details on screen, since the route type matches
            val shown = navController.currentBackStackEntry
                ?.takeIf { it.destination.hasRoute<DetailsRoute>() }
                ?.toRoute<DetailsRoute>()?.packageName
            if (shown != openPackage) navController.navigate(DetailsRoute(openPackage))
            onOpened()
        }
    }
    NavHost(navController, startDestination = HomeRoute) {
        composable<HomeRoute> {
            HomeScreen(
                onSearch = { navController.navigate(SearchRoute) },
                onChooseApps = { navController.navigate(ChooseAppsRoute) },
                onSettings = { navController.navigate(SettingsRoute) },
                onOpenApp = { navController.navigate(DetailsRoute(it)) },
                showAppUpdate = openAppUpdate,
                onAppUpdateShown = onAppUpdateShown,
            )
        }
        composable<SearchRoute> {
            SearchScreen(
                onBack = { navController.popBackStack() },
                onOpenApp = { navController.navigate(DetailsRoute(it)) },
            )
        }
        composable<DetailsRoute> { entry ->
            val route = entry.toRoute<DetailsRoute>()
            val application = LocalContext.current.applicationContext as Application
            DetailsScreen(
                viewModel = viewModel { DetailsViewModel(application, route.packageName) },
                onBack = { navController.popBackStack() },
                onOpenDeveloper = { navController.navigate(DeveloperRoute(it)) },
            )
        }
        composable<DeveloperRoute> { entry ->
            val route = entry.toRoute<DeveloperRoute>()
            val application = LocalContext.current.applicationContext as Application
            DeveloperScreen(
                viewModel = viewModel { DeveloperViewModel(application, route.name) },
                onBack = { navController.popBackStack() },
                onOpenApp = { navController.navigate(DetailsRoute(it)) },
            )
        }
        composable<ChooseAppsRoute> {
            ChooseAppsScreen(onBack = { navController.popBackStack() })
        }
        composable<SettingsRoute> {
            SettingsScreen(onBack = { navController.popBackStack() })
        }
    }
}
