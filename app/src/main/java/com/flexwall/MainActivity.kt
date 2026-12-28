package com.flexwall

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.window.layout.WindowMetricsCalculator
import com.flexwall.core.designsystem.FlexwallTheme
import com.flexwall.core.designsystem.isDark
import com.flexwall.domain.ProfileSelector
import com.flexwall.domain.model.ScreenSize
import com.flexwall.domain.model.ThemeMode
import com.flexwall.domain.repository.LibraryRepository
import com.flexwall.domain.repository.SettingsRepository
import com.flexwall.feature.explore.DetailScreen
import com.flexwall.feature.explore.ExploreScreen
import com.flexwall.feature.fold.ScreensScreen
import com.flexwall.feature.home.HomeScreen
import com.flexwall.feature.library.LibraryScreen
import com.flexwall.feature.preview.PreviewScreen
import com.flexwall.feature.settings.SettingsScreen
import com.flexwall.wallpaper.CoverDisplayMonitor
import com.flexwall.wallpaper.CoverDisplayPresenter
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class MainViewModel @Inject constructor(private val settings: SettingsRepository) : ViewModel() {
    val theme = settings.settings.map { it.theme }.stateIn(viewModelScope, SharingStarted.Eagerly, ThemeMode.SYSTEM)

    fun recordScreen(width: Int, height: Int) = viewModelScope.launch {
        settings.recordScreen(ProfileSelector.roleFor(width, height), ScreenSize(width, height))
    }
}

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var library: LibraryRepository
    @Inject lateinit var settings: SettingsRepository
    @Inject lateinit var coverMonitor: CoverDisplayMonitor
    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Plegar o desplegar recrea la actividad, así que esto registra cada pantalla que se use.
        if (Build.VERSION.SDK_INT >= 30) {
            val bounds = WindowMetricsCalculator.getOrCreate().computeMaximumWindowMetrics(this).bounds
            viewModel.recordScreen(bounds.width(), bounds.height())
        }
        CoverDisplayPresenter(this, library, settings, coverMonitor).start()
        setContent {
            val mode by viewModel.theme.collectAsStateWithLifecycle()
            val dark = isDark(mode)
            LaunchedEffect(dark) {
                val style = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { dark }
                enableEdgeToEdge(style, style)
            }
            FlexwallTheme(mode) { FlexwallNavigation() }
        }
    }
}

private enum class Tab(val route: String, val label: String, val icon: @Composable () -> Painter) {
    HOME("home", "Inicio", { rememberVectorPainter(Icons.Default.Home) }),
    EXPLORE("explore", "Explorar", { painterResource(R.drawable.ic_explore) }),
    LIBRARY("library", "Biblioteca", { painterResource(R.drawable.ic_library) }),
    SCREENS("screens", "Pantallas", { painterResource(R.drawable.ic_screens) }),
    SETTINGS("settings", "Ajustes", { rememberVectorPainter(Icons.Default.Settings) }),
}

@Composable
private fun FlexwallNavigation(nav: NavHostController = rememberNavController()) {
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route?.substringBefore('?')
    val fullScreen = route != null && Tab.entries.none { it.route == route }
    NavigationSuiteScaffold(
        navigationSuiteItems = {
            Tab.entries.forEach { tab ->
                item(
                    selected = route == tab.route, onClick = { nav.openTab(tab.route) },
                    icon = { Icon(tab.icon(), null) }, label = { Text(tab.label, maxLines = 1) },
                )
            }
        },
        layoutType = if (fullScreen) NavigationSuiteType.None
        else NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(currentWindowAdaptiveInfo()),
    ) {
        Surface(Modifier.fillMaxSize()) {
            NavHost(nav, Tab.HOME.route, Modifier.safeDrawingPadding()) {
                composable(Tab.HOME.route) {
                    HomeScreen(
                        onOpen = { nav.navigate("preview/$it") }, onOpenRemote = { nav.navigate("detail/$it") },
                        onCategory = { nav.navigate("explore?category=$it") { launchSingleTop = true } },
                        onLibrary = { nav.openTab(Tab.LIBRARY.route) }, onScreens = { nav.openTab(Tab.SCREENS.route) },
                    )
                }
                composable("explore?category={category}", listOf(androidx.navigation.navArgument("category") { nullable = true })) {
                    ExploreScreen({ nav.navigate("detail/$it") }, { nav.openTab(Tab.SETTINGS.route) })
                }
                composable(Tab.LIBRARY.route) { LibraryScreen({ nav.navigate("preview/$it") }) }
                composable(Tab.SCREENS.route) { ScreensScreen({ id, profile -> nav.navigate("preview/$id?profile=${profile.name}") }) }
                composable(Tab.SETTINGS.route) { SettingsScreen() }
                composable("detail/{id}") { DetailScreen({ nav.popBackStack() }, { nav.navigate("preview/$it") }) }
                composable("preview/{id}?profile={profile}", listOf(androidx.navigation.navArgument("profile") { nullable = true })) {
                    PreviewScreen({ nav.popBackStack() })
                }
            }
        }
    }
}

private fun NavHostController.openTab(route: String) = navigate(route) {
    popUpTo(graph.findStartDestination().id) { saveState = true }
    launchSingleTop = true
    restoreState = true
}
