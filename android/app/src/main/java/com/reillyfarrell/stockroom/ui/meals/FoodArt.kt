package com.reillyfarrell.stockroom.ui.meals

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.reillyfarrell.stockroom.R

private val drawings: Map<String, Int> = listOf(
    R.drawable.food_soup to "soup stew chili broth ramen pho curry chowder oatmeal porridge cereal",
    R.drawable.food_sandwich to "sandwich burger hamburger cheeseburger toast bagel sub panini wrap hotdog blt bread",
    R.drawable.food_vegetable to "vegetable veggie salad carrot broccoli potato tomato cucumber corn pea bean spinach kale pepper",
    R.drawable.food_fruit to "fruit apple banana orange berry strawberry blueberry grape mango peach pear pineapple melon watermelon",
    R.drawable.food_egg to "egg omelet omelette",
    R.drawable.food_fish to "fish salmon tuna cod tilapia shrimp sushi seafood",
    R.drawable.food_drink to "drink coffee latte tea juice smoothie milk soda shake milkshake water beer wine",
    R.drawable.food_sweet to "cake cupcake muffin cookie brownie pie donut doughnut dessert chocolate candy icecream",
).flatMap { (drawing, words) -> words.split(' ').map { it to drawing } }.toMap()

/**
 * The drawing that suits a meal's name, or a plate. The last word that's known
 * decides, since apple juice is a juice and tomato soup is a soup.
 */
@DrawableRes
internal fun drawingFor(name: String): Int =
    name.lowercase().replace("ice cream", "icecream").substringBefore(" with ").split(Regex("[^a-z]+"))
        .mapNotNull { word ->
            listOf(word, word.removeSuffix("s"), word.removeSuffix("es"), word.removeSuffix("ies") + "y")
                .firstNotNullOfOrNull(drawings::get)
        }
        .lastOrNull() ?: R.drawable.food_plate

/** Stands in for a photo. */
@Composable
internal fun FoodArt(name: String, modifier: Modifier = Modifier) = Box(
    modifier.background(MaterialTheme.colorScheme.secondaryContainer),
    contentAlignment = Alignment.Center,
) {
    Icon(
        painterResource(drawingFor(name)),
        contentDescription = null,
        Modifier.size(40.dp),
        tint = MaterialTheme.colorScheme.onSecondaryContainer,
    )
}
