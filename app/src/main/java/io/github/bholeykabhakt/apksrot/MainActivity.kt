package io.github.bholeykabhakt.apksrot

import android.app.Application
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import io.github.bholeykabhakt.apksrot.ui.ChooseAppsRoute
import io.github.bholeykabhakt.apksrot.ui.DetailsRoute
import io.github.bholeykabhakt.apksrot.ui.HomeRoute
import io.github.bholeykabhakt.apksrot.ui.SearchRoute
import io.github.bholeykabhakt.apksrot.ui.SettingsRoute
import io.github.bholeykabhakt.apksrot.ui.choose.ChooseAppsScreen
import io.github.bholeykabhakt.apksrot.ui.details.DetailsScreen
import io.github.bholeykabhakt.apksrot.ui.details.DetailsViewModel
import io.github.bholeykabhakt.apksrot.ui.home.HomeScreen
import io.github.bholeykabhakt.apksrot.ui.search.SearchScreen
import io.github.bholeykabhakt.apksrot.ui.settings.SettingsScreen
import io.github.bholeykabhakt.apksrot.ui.theme.ApkSrotTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            ApkSrotTheme {
                ApkSrotNavHost()
            }
        }
    }
}

@Composable
private fun ApkSrotNavHost() {
    val navController = rememberNavController()
    NavHost(navController, startDestination = HomeRoute) {
        composable<HomeRoute> {
            HomeScreen(
                onSearch = { navController.navigate(SearchRoute) },
                onChooseApps = { navController.navigate(ChooseAppsRoute) },
                onSettings = { navController.navigate(SettingsRoute) },
                onOpenApp = { navController.navigate(DetailsRoute(it)) },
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
