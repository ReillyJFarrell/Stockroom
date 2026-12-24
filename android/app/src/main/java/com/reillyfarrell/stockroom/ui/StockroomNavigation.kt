package com.reillyfarrell.stockroom.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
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
import com.reillyfarrell.stockroom.ui.account.AccountScreen
import com.reillyfarrell.stockroom.ui.cook.CookListScreen
import com.reillyfarrell.stockroom.ui.cook.CookScreen
import com.reillyfarrell.stockroom.ui.home.HomeScreen
import com.reillyfarrell.stockroom.ui.item.ItemScreen
import com.reillyfarrell.stockroom.ui.locations.LocationScreen
import com.reillyfarrell.stockroom.ui.locations.LocationsScreen
import com.reillyfarrell.stockroom.ui.meals.MealScreen
import com.reillyfarrell.stockroom.ui.meals.MealsScreen
import com.reillyfarrell.stockroom.ui.receipt.ReceiptScreen
import com.reillyfarrell.stockroom.ui.recipes.HighlightScreen
import com.reillyfarrell.stockroom.ui.recipes.RecipeScreen
import com.reillyfarrell.stockroom.ui.recipes.RecipesScreen
import com.reillyfarrell.stockroom.ui.scan.ScanScreen
import kotlinx.serialization.Serializable

@Serializable
data object HomeRoute

@Serializable
data class LocationsRoute(val adding: Boolean = false)

@Serializable
data class LocationRoute(val id: String)

@Serializable
data object AccountRoute

@Serializable
data object RecipesRoute

@Serializable
data class RecipeRoute(val id: String)

@Serializable
data object MealsRoute

/** Without an id, the screen adds a new meal to [day], written as YYYY-MM-DD. */
@Serializable
data class MealRoute(val id: String? = null, val day: String? = null)

/** What can be cooked with what's at home. */
@Serializable
data object CookListRoute

/** Cooks the recipe with this id. */
@Serializable
data class CookRoute(val id: String)

/** For adding recipes from the PDF at this address. */
@Serializable
data class HighlightRoute(val file: String)

/** Without an id, the screen adds a new item. */
@Serializable
data class ItemRoute(
    val id: String? = null,
    val locationId: String? = null,
    val barcode: String? = null,
    val name: String? = null,
    /** The kind of food a scanned product is, as Foods names it. */
    val food: String? = null,
    /** The barcode couldn't be looked up, so the missing name isn't final. */
    val lookupFailed: Boolean = false,
)

/** New items go in this location unless the person picks another. */
@Serializable
data class ScanRoute(val locationId: String? = null)

/** For adding what's on a receipt. It starts with this location chosen, or else a fridge. */
@Serializable
data class ReceiptRoute(val locationId: String? = null)

@Composable
fun StockroomNavigation() {
    val navController = rememberNavController()
    val destination = navController.currentBackStackEntryAsState().value?.destination
    val onHome = destination?.hasRoute<HomeRoute>() == true
    val onLocations = destination?.hasRoute<LocationsRoute>() == true
    val onRecipes = destination?.hasRoute<RecipesRoute>() == true
    val onMeals = destination?.hasRoute<MealsRoute>() == true
    val showTabs = onHome || onLocations || onRecipes || onMeals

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
                    onScan = { navController.navigate(ScanRoute()) },
                    onAddReceipt = { navController.navigate(ReceiptRoute()) },
                    onAddLocation = { navController.openTab(LocationsRoute(adding = true)) },
                    onOpenItem = { navController.navigate(ItemRoute(it)) },
                    onOpenAccount = { navController.navigate(AccountRoute) },
                )
            }
            composable<LocationsRoute> { entry ->
                LocationsScreen(
                    onOpenLocation = { navController.navigate(LocationRoute(it)) },
                    startAdding = entry.toRoute<LocationsRoute>().adding,
                )
            }
            composable<RecipesRoute> {
                RecipesScreen(
                    onOpenRecipe = { navController.navigate(RecipeRoute(it)) },
                    onOpenPdf = { navController.navigate(HighlightRoute(it.toString())) },
                    onCook = { navController.navigate(CookListRoute) },
                )
            }
            composable<MealsRoute> {
                MealsScreen(
                    onAddMeal = { navController.navigate(MealRoute(day = it.toString())) },
                    onOpenMeal = { navController.navigate(MealRoute(id = it)) },
                )
            }
            composable<MealRoute> { MealScreen(onDone = { navController.popBackStack() }) }
            composable<HighlightRoute> { HighlightScreen(onBack = { navController.popBackStack() }) }
            composable<RecipeRoute> { entry ->
                RecipeScreen(
                    onBack = { navController.popBackStack() },
                    onCook = { navController.navigate(CookRoute(entry.toRoute<RecipeRoute>().id)) },
                )
            }
            composable<CookListRoute> {
                CookListScreen(
                    onBack = { navController.popBackStack() },
                    onCook = { navController.navigate(CookRoute(it)) },
                )
            }
            composable<CookRoute> { CookScreen(onDone = { navController.popBackStack() }) }
            composable<LocationRoute> {
                LocationScreen(
                    onBack = { navController.popBackStack() },
                    onAddItem = { navController.navigate(ItemRoute(locationId = it)) },
                    onScan = { navController.navigate(ScanRoute(locationId = it)) },
                    onAddReceipt = { navController.navigate(ReceiptRoute(locationId = it)) },
                    onOpenItem = { navController.navigate(ItemRoute(it)) },
                )
            }
            composable<ScanRoute> { entry ->
                val locationId = entry.toRoute<ScanRoute>().locationId
                ScanScreen(
                    onBack = { navController.popBackStack() },
                    onAddItem = { navController.navigate(it.copy(locationId = locationId)) },
                )
            }
            composable<ReceiptRoute> { entry ->
                val from = entry.toRoute<ReceiptRoute>().locationId
                ReceiptScreen(
                    onBack = { navController.popBackStack() },
                    // Shows where everything went, unless that's the screen behind this one.
                    onAdded = { locationId ->
                        navController.popBackStack()
                        if (locationId != from) navController.navigate(LocationRoute(locationId))
                    },
                )
            }
            composable<AccountRoute> { AccountScreen(onBack = { navController.popBackStack() }) }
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
                NavigationBarItem(
                    selected = onRecipes,
                    onClick = { navController.openTab(RecipesRoute) },
                    icon = { Icon(painterResource(R.drawable.ic_recipes), contentDescription = null) },
                    label = { Text(stringResource(R.string.recipes)) },
                )
                NavigationBarItem(
                    selected = onMeals,
                    onClick = { navController.openTab(MealsRoute) },
                    icon = { Icon(painterResource(R.drawable.ic_meals), contentDescription = null) },
                    label = { Text(stringResource(R.string.meals)) },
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
