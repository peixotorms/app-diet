package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.peixotorms.appdiet.AppViewModel
import io.github.peixotorms.appdiet.R
import io.github.peixotorms.appdiet.domain.Activity
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.Band
import io.github.peixotorms.appdiet.domain.BodyMetrics
import io.github.peixotorms.appdiet.domain.Profile
import io.github.peixotorms.appdiet.domain.Sex
import io.github.peixotorms.appdiet.domain.Targets
import io.github.peixotorms.appdiet.domain.age
import io.github.peixotorms.appdiet.domain.bandOf
import io.github.peixotorms.appdiet.domain.bmiBands
import io.github.peixotorms.appdiet.domain.bodyFatBands
import io.github.peixotorms.appdiet.domain.bodyMetrics
import io.github.peixotorms.appdiet.domain.lowestSafeKcal
import io.github.peixotorms.appdiet.domain.suggestedKcal
import io.github.peixotorms.appdiet.domain.weightOn
import java.time.LocalDate
import kotlin.math.roundToInt

@Composable
fun ProfileScreen(model: AppViewModel, data: AppData, today: LocalDate, pages: Pages) {
    var showTarget by rememberSaveable { mutableStateOf(false) }
    val metrics = data.profile?.let { bodyMetrics(it, data.weightOn(today) ?: it.startKg, today) }
    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenTitle("Profile") { IconButton(pages::openSettings) { AppIcon(R.drawable.ic_settings, "AI settings") } }
        Segmented(listOf(false, true), showTarget, { if (it) "Target" else "Body" }, { showTarget = it }, Modifier.padding(horizontal = edge))
        if (showTarget) TargetForm(model, data, metrics) else BodyForm(model, data, metrics, today)
    }
}

@Composable
private fun Form(content: @Composable () -> Unit) = Column(
    Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = edge, end = edge, top = 20.dp, bottom = 28.dp),
    verticalArrangement = Arrangement.spacedBy(12.dp),
) { content() }

@Composable
private fun SaveButton(enabled: Boolean, saved: Boolean, onClick: () -> Unit) =
    PrimaryButton(if (saved) "Saved" else "Save", onClick, Modifier.fillMaxWidth().padding(top = 8.dp), enabled = enabled && !saved)

@Composable
private fun BodyForm(model: AppViewModel, data: AppData, metrics: BodyMetrics?, today: LocalDate) = Form {
    val p = data.profile
    if (p != null && metrics != null) {
        Metrics(p, metrics)
        SectionTitle("Your details", Modifier.padding(top = 20.dp))
    }

    var name by rememberSaveable { mutableStateOf(p?.name.orEmpty()) }
    var sex by rememberSaveable { mutableStateOf(p?.sex) }
    var born by rememberSaveable { mutableStateOf(p?.birthDate?.toEpochDay()) }
    var height by rememberSaveable { mutableStateOf(editable(p?.heightCm)) }
    var started by rememberSaveable { mutableStateOf((p?.startDate ?: today).toEpochDay()) }
    var weight by rememberSaveable { mutableStateOf(editable(p?.startKg)) }
    var activity by rememberSaveable { mutableStateOf(p?.activity ?: Activity.SITTING) }

    val birthDate = born?.let(LocalDate::ofEpochDay)
    val heightCm = parseNumber(height)?.takeIf { it in 100.0..250.0 }
    val startKg = parseNumber(weight)?.takeIf { it in 20.0..400.0 }
    val years = birthDate?.let { age(it, today) }

    Field("Name", name, { name = it }, options = KeyboardOptions(capitalization = KeyboardCapitalization.Words))
    DateField(
        "Birth date", birthDate, { born = it.toEpochDay() }, max = today,
        error = if (years != null && years < 18) "The formulas here are for adults" else null,
        typed = birthDate == null,
    )
    NumberField(
        "Height", height, { height = it }, "cm",
        error = if (height.length >= 3 && heightCm == null) "Between 100 and 250 cm" else null,
    )
    Segmented<Sex?>(Sex.entries, sex, { if (it == Sex.FEMALE) "Female" else "Male" }, { sex = it })
    Muted("Used only in the energy and body fat formulas.")
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NumberField(
            "Starting weight", weight, { weight = it }, "kg", Modifier.weight(1f),
            error = if (weight.length >= 2 && startKg == null) "20 to 400 kg" else null,
        )
        DateField("Starting date", LocalDate.ofEpochDay(started), { started = it.toEpochDay() }, Modifier.weight(1.1f), max = today)
    }
    SectionTitle("How active are you?", Modifier.padding(top = 16.dp))
    Column {
        Activity.entries.forEach { option ->
            Row(
                Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).selectable(activity == option, role = Role.RadioButton) { activity = option }.padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(option.label, style = MaterialTheme.typography.titleMedium)
                    Muted(option.detail)
                }
                if (activity == option) AppIcon(R.drawable.ic_check, null)
            }
        }
    }
    val entered = if (sex != null && birthDate != null && heightCm != null && startKg != null) {
        Profile(name.trim(), sex!!, birthDate, heightCm, LocalDate.ofEpochDay(started), startKg, activity)
    } else null
    SaveButton(enabled = entered != null, saved = entered != null && entered == p) { model.saveProfile(entered!!) }
}

@Composable
private fun Metrics(profile: Profile, m: BodyMetrics) = Column {
    Text(profile.name.ifEmpty { "You" }, style = MaterialTheme.typography.titleLarge)
    Row {
        Text(oneDecimal(m.kg), Modifier.alignByBaseline(), style = MaterialTheme.typography.displayLarge)
        Text(" kg", Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Muted("${m.age} years, ${grams(profile.heightCm)} cm")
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
        Tag(band.label, dietColors.of(band.tone))
    }
    BandScale(bands, value, Modifier.padding(top = 10.dp))
}

@Composable
private fun TargetForm(model: AppViewModel, data: AppData, metrics: BodyMetrics?) = Form {
    val t = data.targets
    var kcalText by rememberSaveable { mutableStateOf(t.kcal.toString()) }
    var protein by rememberSaveable { mutableStateOf(t.proteinPct) }
    var carbs by rememberSaveable { mutableStateOf(t.carbsPct) }
    var fat by rememberSaveable { mutableStateOf(t.fatPct) }
    var sugarText by rememberSaveable { mutableStateOf(editable(t.sugar)) }
    var saltText by rememberSaveable { mutableStateOf(editable(t.salt)) }
    var goalText by rememberSaveable { mutableStateOf(editable(t.goalKg)) }

    val kcal = parseNumber(kcalText)?.roundToInt()?.takeIf { it in 800..10_000 }
    val sugar = parseNumber(sugarText)?.takeIf { it > 0 }
    val salt = parseNumber(saltText)?.takeIf { it > 0 }
    val goal = parseNumber(goalText)?.takeIf { it in 20.0..400.0 }
    val goalValid = goalText.isBlank() || goal != null
    val total = protein + carbs + fat
    val sex = data.profile?.sex

    NumberField(
        "Goal weight (optional)", goalText, { goalText = it }, "kg",
        error = if (goalText.length >= 2 && !goalValid) "Between 20 and 400 kg" else null,
    )
    NumberField(
        "Daily calories", kcalText, { kcalText = it }, "kcal", decimals = false,
        error = if (kcalText.length >= 3 && kcal == null) "Between 800 and 10,000 kcal" else null,
    )
    if (metrics != null && sex != null) {
        val advised = suggestedKcal(metrics, sex, goal)
        if (kcal != advised) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Muted(
                    "You burn about ${whole(metrics.maintenanceKcal.toDouble())} kcal a day. " +
                        "A steady pace${if (goal != null) " to your goal weight" else ""} is ${whole(advised.toDouble())} kcal.",
                    Modifier.weight(1f).padding(end = 12.dp),
                )
                SoftButton("Use ${whole(advised.toDouble())}", { kcalText = advised.toString() })
            }
        }
        if (kcal != null && kcal < lowestSafeKcal(sex)) {
            ErrorNote("Below ${whole(lowestSafeKcal(sex).toDouble())} kcal a day it is hard to get enough nutrients. Talk to a doctor before eating this little.")
        }
    }
    val base = kcal ?: t.kcal
    SectionTitle("Where the calories come from", Modifier.padding(top = 16.dp))
    ShareStepper("Protein", protein, base / 4.0) { protein = it }
    ShareStepper("Carbs", carbs, base / 4.0) { carbs = it }
    ShareStepper("Fat", fat, base / 9.0) { fat = it }
    Tag(
        when {
            total == 100 -> "Adds up to 100%"
            total < 100 -> "Adds up to $total%, give out ${100 - total}% more"
            else -> "Adds up to $total%, take away ${total - 100}%"
        },
        if (total == 100) dietColors.good else dietColors.bad,
    )
    SectionTitle("Daily limits", Modifier.padding(top = 16.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        NumberField("Sugar limit", sugarText, { sugarText = it }, "g", Modifier.weight(1f))
        NumberField("Salt limit", saltText, { saltText = it }, "g", Modifier.weight(1f))
    }
    Muted("Sugar counts everything labels list as sugars, also from fruit and milk. For adults, labels in the EU use 90 g of sugars and 6 g of salt a day as a reference. The WHO advises less than 5 g of salt.")
    val entered = if (kcal != null && sugar != null && salt != null && goalValid && total == 100) {
        Targets(kcal, protein, carbs, fat, sugar, salt, goal)
    } else null
    SaveButton(enabled = entered != null, saved = entered != null && entered == data.savedTargets) { model.saveTargets(entered!!) }
}

/** Steps of 5, which is as exact as eating can be. */
@Composable
private fun ShareStepper(name: String, percent: Int, gramsPerWhole: Double, onChange: (Int) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(name, style = MaterialTheme.typography.titleMedium)
        Muted("${whole(gramsPerWhole * percent / 100)} g a day")
    }
    RoundButton(R.drawable.ic_remove, "Less ${name.lowercase()}", { onChange(percent - 5) }, enabled = percent >= 5)
    Text("$percent%", Modifier.width(64.dp), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
    RoundButton(R.drawable.ic_add, "More ${name.lowercase()}", { onChange(percent + 5) }, enabled = percent <= 95)
}
