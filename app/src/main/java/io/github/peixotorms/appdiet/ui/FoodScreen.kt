package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.peixotorms.appdiet.R
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Food
import io.github.peixotorms.appdiet.domain.Liking
import io.github.peixotorms.appdiet.domain.grade
import io.github.peixotorms.appdiet.domain.liking
import java.time.LocalDate

private enum class FoodFilter(val label: String) {
    ALL("All"), FAVORITES("Favorites"), LESS("Less favorite"), HEALTHY("Healthiest"), UNHEALTHY("Least healthy")
}

@Composable
fun FoodScreen(data: AppData, today: LocalDate, pages: Pages) {
    var search by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(FoodFilter.ALL) }
    val foods = remember(data, search, filter, today) {
        val words = search.lowercase().split(' ').filter(String::isNotBlank)
        val matching = data.foods.filter { f -> words.all { it in f.fullName.lowercase() || it in f.category } }
        fun like(f: Food) = liking(f, data.usage[f.id], today)
        fun days(f: Food) = data.usage[f.id]?.days ?: 0
        when (filter) {
            FoodFilter.ALL -> matching
            FoodFilter.FAVORITES -> matching.filter { like(it) == Liking.FAVORITE }.sortedWith(compareByDescending<Food> { it.rating }.thenByDescending { days(it) })
            FoodFilter.LESS -> matching.filter { like(it) == Liking.LESS }.sortedWith(compareBy<Food> { it.rating }.thenBy { days(it) })
            FoodFilter.HEALTHY -> matching.filter { it.points != null }.sortedByDescending { it.points }
            FoodFilter.UNHEALTHY -> matching.filter { it.points != null }.sortedBy { it.points }
        }
    }
    Column {
        ScreenTitle("Food") {
            IconButton(pages::openLegend) { AppIcon(R.drawable.ic_info, "What the letters mean") }
            IconButton({ pages.openFoodEditor(0) }) { AppIcon(R.drawable.ic_add, "New food by hand") }
        }
        TextField(
            search, { search = it }, Modifier.fillMaxWidth().padding(horizontal = edge), singleLine = true,
            placeholder = { Text("Search ${plural(data.foods.size, "food")}") },
            leadingIcon = { AppIcon(R.drawable.ic_search, null, Modifier.padding(start = 6.dp).size(22.dp)) },
            trailingIcon = if (search.isEmpty()) null else ({ IconButton({ search = "" }) { AppIcon(R.drawable.ic_close, "Clear search") } }),
            shape = CircleShape, colors = plainField(),
        )
        Pills(FoodFilter.entries, filter, FoodFilter::label, { filter = it }, Modifier.padding(vertical = 12.dp), inset = edge)
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 24.dp)) {
            if (foods.isEmpty()) item {
                Muted(
                    when {
                        data.foods.isEmpty() -> "Foods appear here once you log them from the Progress tab. You can also add one by hand with the plus button."
                        search.isNotBlank() -> "No food matches \"$search\"."
                        filter == FoodFilter.FAVORITES -> "No favorites yet. Foods you eat on three or more days end up here, and so does anything you give a thumbs up."
                        filter == FoodFilter.LESS -> "Nothing here. Foods you have not eaten for a while end up here, and so does anything you give a thumbs down."
                        else -> "None of your foods has a health score yet."
                    },
                    Modifier.padding(horizontal = edge, vertical = 8.dp),
                )
            }
            else item { Muted("Calories per 100 g or ml", Modifier.padding(start = edge, bottom = 2.dp)) }
            items(foods, key = { it.id }) { food ->
                val eaten = data.usage[food.id]?.let { "eaten on ${plural(it.days, "day")}" } ?: "never eaten"
                ListRow(
                    food.name,
                    listOf(food.brand, eaten).filter(String::isNotEmpty).joinToString(", "),
                    "${whole(food.per100.kcal)} kcal",
                    onClick = { pages.openFood(food.id) },
                ) { GradeBadge(food.grade) }
            }
        }
    }
}
