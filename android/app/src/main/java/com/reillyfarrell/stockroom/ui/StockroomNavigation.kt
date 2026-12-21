package com.reillyfarrell.stockroom.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavController
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.reillyfarrell.stockroom.R
import com.reillyfarrell.stockroom.ui.home.HomeScreen
import com.reillyfarrell.stockroom.ui.item.ItemScreen
import com.reillyfarrell.stockroom.ui.locations.LocationScreen
import com.reillyfarrell.stockroom.ui.locations.LocationsScreen
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data class LocationsRoute(val adding: Boolean = false)

@Serializable
data class LocationRoute(val id: String)

/** Without an id, the screen adds a new item. */
@Serializable
data class ItemRoute(val id: String? = null, val locationId: String? = null)

@Composable
fun StockroomNavigation() {
    val navController = rememberNavController()
    val destination = navController.currentBackStackEntryAsState().value?.destination
    val onHome = destination?.hasRoute<HomeRoute>() == true
    val onLocations = destination?.hasRoute<LocationsRoute>() == true
    val showTabs = onHome || onLocations

    Column(Modifier.fillMaxSize()) {
        NavHost(
            navController,
            startDestination = HomeRoute,
            // The tab bar already leaves space for the system buttons below it.
            modifier = Modifier.weight(1f).then(
                if (showTabs) Modifier.consumeWindowInsets(WindowInsets.navigationBars) else Modifier,
            ),
        ) {
            composable<HomeRoute> {
                HomeScreen(
                    onAddItem = { navController.navigate(ItemRoute()) },
                    onAddLocation = { navController.openTab(LocationsRoute(adding = true)) },
                    onOpenItem = { navController.navigate(ItemRoute(it)) },
                )
            }
            composable<LocationsRoute> { entry ->
                LocationsScreen(
                    onOpenLocation = { navController.navigate(LocationRoute(it)) },
                    startAdding = entry.toRoute<LocationsRoute>().adding,
                )
            }
            composable<LocationRoute> {
                LocationScreen(
                    onBack = { navController.popBackStack() },
                    onAddItem = { navController.navigate(ItemRoute(locationId = it)) },
                    onOpenItem = { navController.navigate(ItemRoute(it)) },
                )
            }
            composable<ItemRoute> { ItemScreen(onDone = { navController.popBackStack() }) }
        }
        if (showTabs) {
            NavigationBar {
                NavigationBarItem(
                    selected = onHome,
                    onClick = { navController.openTab(HomeRoute) },
                    icon = { Icon(painterResource(R.drawable.ic_home), contentDescription = null) },
                    label = { Text(stringResource(R.string.home)) },
                )
                NavigationBarItem(
                    selected = onLocations,
                    onClick = { navController.openTab(LocationsRoute()) },
                    icon = { Icon(painterResource(R.drawable.ic_shelves), contentDescription = null) },
                    label = { Text(stringResource(R.string.locations)) },
                )
            }
        }
    }
}

/** Switches tabs without piling them up, so Back from a tab goes home. */
private fun NavController.openTab(route: Any) = navigate(route) {
    popUpTo(graph.findStartDestination().id)
    launchSingleTop = true
}
