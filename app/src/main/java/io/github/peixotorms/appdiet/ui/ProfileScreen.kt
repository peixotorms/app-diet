package io.github.peixotorms.appdiet.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.peixotorms.appdiet.R
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Band
import io.github.peixotorms.appdiet.domain.BodyMetrics
import io.github.peixotorms.appdiet.domain.Profile
import io.github.peixotorms.appdiet.domain.Targets
import io.github.peixotorms.appdiet.domain.bandOf
import io.github.peixotorms.appdiet.domain.bmiBands
import io.github.peixotorms.appdiet.domain.bodyFatBands
import io.github.peixotorms.appdiet.domain.bodyOn
import java.time.LocalDate

/** Shows the numbers. Everything that can be changed is behind the menu. */
@Composable
fun ProfileScreen(data: AppData, today: LocalDate, pages: Pages) = Column(Modifier.fillMaxSize()) {
    ScreenTitle("Profile") { SettingsMenu(pages) }
    Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(start = edge, end = edge, top = 4.dp, bottom = 28.dp)) {
        val profile = data.profile
        val body = data.bodyOn(today)
        if (profile != null && body != null) BodySummary(profile, body)
        else EmptyNote("Start with your profile", "Your height, age and starting weight are needed for BMI, body fat and the calories you burn.", "Fill in profile", pages::openProfile)
        TargetSummary(data.targets)
    }
}

@Composable
private fun SettingsMenu(pages: Pages) = Box {
    var open by remember { mutableStateOf(false) }
    IconButton({ open = true }) { AppIcon(R.drawable.ic_settings, "Settings") }
    DropdownMenu(open, { open = false }, shape = MaterialTheme.shapes.medium, containerColor = MaterialTheme.colorScheme.surfaceContainerHigh) {
        @Composable
        fun item(text: String, @DrawableRes icon: Int, page: () -> Unit) = DropdownMenuItem(
            text = { Text(text, Modifier.padding(end = 16.dp), style = MaterialTheme.typography.titleMedium) },
            leadingIcon = { AppIcon(icon, null) },
            onClick = { open = false; page() },
        )
        item("AI Settings", R.drawable.ic_tune, pages::openAi)
        item("My Profile", R.drawable.ic_nav_person, pages::openProfile)
        item("My Target", R.drawable.ic_target, pages::openTarget)
        item("My Data", R.drawable.ic_data, pages::openData)
    }
}

@Composable
private fun BodySummary(profile: Profile, m: BodyMetrics) = Column {
    Text(profile.name.ifEmpty { "You" }, style = MaterialTheme.typography.titleLarge)
    Row {
        Text(oneDecimal(m.kg), Modifier.alignByBaseline(), style = MaterialTheme.typography.displayLarge)
        Text(" kg", Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Muted("${m.age} years, ${grams(profile.heightCm)} cm, ${profile.activity.label.lowercase()}")
    Panel(Modifier.padding(top = 18.dp)) {
        Measure("BMI", m.bmi, "", bmiBands)
        Measure("Body fat, estimated", m.bodyFat, "%", bodyFatBands(m.age, profile.sex), Modifier.padding(top = 22.dp))
    }
    Column(Modifier.padding(top = 10.dp)) {
        Fact("Healthy weight", "${whole(m.healthyKg.start)} to ${whole(m.healthyKg.endInclusive)} kg")
        Fact("Burned at rest", "${whole(m.restingKcal.toDouble())} kcal a day")
        Fact("Burned with activity", "${whole(m.maintenanceKcal.toDouble())} kcal a day")
    }
    Muted("BMI and body fat are estimates from weight, height, age and sex. They read too high for muscular people.", Modifier.padding(top = 4.dp))
}

@Composable
private fun Measure(name: String, value: Double, unit: String, bands: List<Band>, modifier: Modifier = Modifier) = Column(modifier) {
    val band = bands.bandOf(value)
    Muted(name)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("${oneDecimal(value)}$unit", Modifier.weight(1f), style = MaterialTheme.typography.displaySmall)
        Text(band.label, style = MaterialTheme.typography.titleLarge, color = dietColors.textOf(band.tone))
    }
    BandScale(bands, value, Modifier.padding(top = 10.dp))
}

@Composable
private fun TargetSummary(t: Targets) = Column(Modifier.padding(top = 32.dp)) {
    SectionTitle("Daily target", Modifier.padding(bottom = 4.dp))
    t.goalKg?.let { Fact("Goal weight", "${editable(it)} kg") }
    Fact("Calories", "${whole(t.kcal.toDouble())} kcal")
    Fact("Protein, ${t.proteinPct}%", "${grams(t.protein)} g")
    Fact("Carbs, ${t.carbsPct}%", "${grams(t.carbs)} g")
    Fact("Fat, ${t.fatPct}%", "${grams(t.fat)} g")
    Fact("Sugar limit", "${grams(t.sugar)} g")
    Fact("Salt limit", "${grams(t.salt)} g")
}
