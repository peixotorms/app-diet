package io.github.peixotorms.appdiet.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.peixotorms.appdiet.AppViewModel
import io.github.peixotorms.appdiet.R
import java.time.LocalDate

enum class Tab(val label: String, @DrawableRes val icon: Int, @DrawableRes val iconOn: Int) {
    PROGRESS("Progress", R.drawable.ic_nav_monitoring, R.drawable.ic_nav_monitoring_fill),
    FOOD("Food", R.drawable.ic_nav_nutrition, R.drawable.ic_nav_nutrition_fill),
    HEALTH("Health", R.drawable.ic_nav_favorite, R.drawable.ic_nav_favorite_fill),
    PROFILE("Profile", R.drawable.ic_nav_person, R.drawable.ic_nav_person_fill),
}

/** Pages opened on top of a tab, as short texts so they survive the app being closed by Android. */
class Pages(private val stack: SnapshotStateList<String>) {
    val top: String? get() = stack.lastOrNull()

    fun openAddFood() = open("add")
    fun openLegend() = open("legend")
    fun openSettings() = open("settings")
    fun openFood(id: Long) = open("food/$id")

    /** 0 makes a new food. */
    fun openFoodEditor(id: Long) = open("edit/$id")

    fun back() {
        stack.removeLastOrNull()
    }

    private fun open(page: String) {
        if (top != page) stack += page
    }
}

private val stackSaver = listSaver<SnapshotStateList<String>, String>(
    save = { it.toList() },
    restore = { saved -> mutableStateListOf<String>().apply { addAll(saved) } },
)

@Composable
fun DietApp(model: AppViewModel = viewModel()) {
    val data = model.data.collectAsStateWithLifecycle().value
    var tab by rememberSaveable { mutableStateOf(Tab.PROGRESS) }
    val stack = rememberSaveable(saver = stackSaver) { mutableStateListOf() }
    val pages = remember(stack) { Pages(stack) }
    val tabState = rememberSaveableStateHolder()

    // The app can stay open past midnight.
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose {}
    }

    BackHandler(enabled = pages.top == null && tab != Tab.PROGRESS) { tab = Tab.PROGRESS }
    BackHandler(enabled = pages.top != null) { pages.back() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (data == null) return@Surface
        val page = pages.top
        if (page != null) {
            val id = page.substringAfter('/', "0").toLong()
            when (page.substringBefore('/')) {
                "add" -> AddFoodPage(model, data, today, pages)
                "legend" -> LegendPage(pages)
                "settings" -> SettingsPage(model, pages)
                "food" -> data.foodsById[id]?.let { FoodPage(model, data, it, today, pages) }
                "edit" -> FoodEditor(model, data, data.foodsById[id], pages)
            }
            return@Surface
        }
        Column {
            Box(Modifier.weight(1f).background(MaterialTheme.colorScheme.background)) {
                tabState.SaveableStateProvider(tab.name) {
                    when (tab) {
                        Tab.PROGRESS -> ProgressScreen(model, data, today, pages) { tab = Tab.PROFILE }
                        Tab.FOOD -> FoodScreen(data, today, pages)
                        Tab.HEALTH -> HealthScreen(model, data, today, pages)
                        Tab.PROFILE -> ProfileScreen(model, data, today, pages)
                    }
                }
            }
            Hairline()
            NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
                Tab.entries.forEach {
                    NavigationBarItem(
                        selected = tab == it,
                        onClick = { tab = it },
                        icon = { AppIcon(if (tab == it) it.iconOn else it.icon, null) },
                        label = { Text(it.label, maxLines = 1) },
                        colors = NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent),
                    )
                }
            }
        }
    }
}
