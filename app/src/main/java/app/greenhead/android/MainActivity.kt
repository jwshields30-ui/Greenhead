package app.greenhead.android

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backpack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.greenhead.android.ui.AppViewModel
import app.greenhead.android.ui.ForecastScreen
import app.greenhead.android.ui.GameBagScreen
import app.greenhead.android.ui.GreenheadTheme
import app.greenhead.android.ui.HuntScreen
import app.greenhead.android.ui.LearnScreen
import app.greenhead.android.ui.MarkFallScreen
import app.greenhead.android.ui.SpotsScreen

private enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    FORECAST("forecast", "Forecast", Icons.Filled.WbTwilight),
    SPOTS("spots", "Spots", Icons.Filled.Place),
    HUNT("hunt", "Hunt", Icons.Filled.Timer),
    BAG("bag", "Game bag", Icons.Filled.Backpack),
    LEARN("learn", "Bird ID", Icons.Filled.CameraAlt),
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { GreenheadTheme { GreenheadRoot() } }
    }
}

@Composable
private fun GreenheadRoot() {
    val vm: AppViewModel = viewModel()
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination?.route

    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { }
    LaunchedEffect(Unit) {
        val wanted = buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        permissions.launch(wanted.toTypedArray())
    }

    fun go(route: String) = nav.navigate(route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                Tab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = current == tab.route || (tab == Tab.HUNT && current == "fall"),
                        onClick = { go(tab.route) },
                        icon = { Icon(tab.icon, contentDescription = tab.label) },
                        label = { Text(tab.label) },
                    )
                }
            }
        },
    ) { padding ->
        NavHost(nav, startDestination = Tab.FORECAST.route, modifier = Modifier.padding(padding)) {
            composable(Tab.FORECAST.route) { ForecastScreen(vm, onAddSpot = { go(Tab.SPOTS.route) }) }
            composable(Tab.SPOTS.route) { SpotsScreen(vm, onOpenForecast = { go(Tab.FORECAST.route) }) }
            composable(Tab.HUNT.route) { HuntScreen(vm, onMarkFall = { nav.navigate("fall") }, onIdBird = { vm.setLearnTab(0); go(Tab.LEARN.route) }) }
            composable("fall") { MarkFallScreen(vm, onBack = { nav.popBackStack() }) }
            composable(Tab.BAG.route) { GameBagScreen(vm) }
            composable(Tab.LEARN.route) { LearnScreen(vm) }
        }
    }
}
