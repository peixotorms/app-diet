package io.github.peixotorms.appdiet.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.peixotorms.appdiet.AppViewModel
import io.github.peixotorms.appdiet.R
import io.github.peixotorms.appdiet.domain.AppData
import java.time.LocalDate

enum class Tab(val label: String, @DrawableRes val icon: Int, @DrawableRes val iconOn: Int) {
    PROGRESS("Progress", R.drawable.ic_nav_monitoring, R.drawable.ic_nav_monitoring_fill),
    HEALTH("Health", R.drawable.ic_nav_favorite, R.drawable.ic_nav_favorite_fill),
    TRACK("Track", R.drawable.ic_nav_track, R.drawable.ic_nav_track_fill),
    FOOD("Food", R.drawable.ic_nav_nutrition, R.drawable.ic_nav_nutrition_fill),
    PROFILE("Profile", R.drawable.ic_nav_person, R.drawable.ic_nav_person_fill),
}

/** The open tab, and the pages on top of it as short texts so they survive the app being closed by Android. */
class Pages(private val stack: SnapshotStateList<String>, tab: MutableState<Tab>) {
    var tab by tab
    val top: String? get() = stack.lastOrNull()

    fun openCamera() = open("camera")
    fun openLegend() = open("legend")
    fun openReport() = open("report")
    fun openAi() = open("ai")
    fun openApp() = open("app")
    fun openProfile() = open("profile")
    fun openTarget() = open("target")
    fun openData() = open("data")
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
    val notice by model.notice.collectAsStateWithLifecycle()
    val stack = rememberSaveable(saver = stackSaver) { mutableStateListOf() }
    val tab = rememberSaveable { mutableStateOf(Tab.PROGRESS) }
    val pages = remember(stack, tab) { Pages(stack, tab) }

    // The app can stay open past midnight.
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        model.refreshPhotos()
        onPauseOrDispose {}
    }

    BackHandler(enabled = pages.top == null && pages.tab != Tab.PROGRESS) { pages.tab = Tab.PROGRESS }
    BackHandler(enabled = pages.top != null) { pages.back() }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        if (data == null) return@Surface
        // Outside the pages, so tabs keep their scroll position while a page is open.
        val tabState = rememberSaveableStateHolder()
        Box {
            val page = pages.top
            if (page != null) OpenPage(page, model, data, today, pages)
            else Scaffold(
                bottomBar = { TabBar(pages.tab) { pages.tab = it } },
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets(),
            ) { bar ->
                // The keyboard covers the bar, so only the rest of its height is added.
                Box(Modifier.fillMaxSize().padding(bar).consumeWindowInsets(bar).imePadding()) {
                    tabState.SaveableStateProvider(pages.tab.name) {
                        when (pages.tab) {
                            Tab.PROGRESS -> ProgressScreen(model, data, today, pages)
                            Tab.HEALTH -> HealthScreen(model, data, today, pages)
                            Tab.TRACK -> TrackScreen(model, data, today, pages)
                            Tab.FOOD -> FoodScreen(data, today, pages)
                            Tab.PROFILE -> ProfileScreen(data, today, pages)
                        }
                    }
                }
            }
            NoticeHost(notice, { model.notice.value = null }, Modifier.align(Alignment.TopCenter))
        }
    }
}

@Composable
private fun OpenPage(page: String, model: AppViewModel, data: AppData, today: LocalDate, pages: Pages) {
    val id = page.substringAfter('/', "0").toLong()
    when (page.substringBefore('/')) {
        "camera" -> CameraPage(model, pages)
        "legend" -> LegendPage(pages)
        "report" -> ReportPage(model, data, pages)
        "ai" -> AiPage(model, pages)
        "app" -> AppPage(pages)
        "profile" -> BodyPage(model, data, today, pages)
        "target" -> TargetPage(model, data, today, pages)
        "data" -> DataPage(model, data, pages)
        "food" -> data.foodsById[id]?.let { FoodPage(model, data, it, today, pages) }
        "edit" -> FoodEditor(model, data, data.foodsById[id], pages)
    }
}

@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) = Column {
    Hairline()
    NavigationBar(containerColor = MaterialTheme.colorScheme.background) {
        Tab.entries.forEach {
            NavigationBarItem(
                selected = selected == it,
                onClick = { onSelect(it) },
                icon = { AppIcon(if (selected == it) it.iconOn else it.icon, null) },
                label = {
                    // A fifth of a small screen has no room for the largest letters.
                    val density = LocalDensity.current
                    val largest = if (LocalConfiguration.current.screenWidthDp < 360) 1f else 1.15f
                    CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(largest))) { Text(it.label, maxLines = 1) }
                },
                colors = NavigationBarItemDefaults.colors(indicatorColor = Color.Transparent),
            )
        }
    }
}
