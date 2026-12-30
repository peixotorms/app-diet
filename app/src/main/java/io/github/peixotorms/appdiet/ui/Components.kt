package io.github.peixotorms.appdiet.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.peixotorms.appdiet.R
import io.github.peixotorms.appdiet.domain.Band
import io.github.peixotorms.appdiet.domain.Grade
import io.github.peixotorms.appdiet.domain.bandOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

val screenPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp)

@Composable
fun AppIcon(@DrawableRes id: Int, description: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    Icon(painterResource(id), description, modifier, tint)

/** Two sides of one screen. */
@Composable
fun TwoTabs(first: String, second: String, onSecond: Boolean, onChange: (Boolean) -> Unit) =
    PrimaryTabRow(if (onSecond) 1 else 0, containerColor = MaterialTheme.colorScheme.background) {
        Tab(!onSecond, { onChange(false) }, text = { Text(first, style = MaterialTheme.typography.titleMedium) })
        Tab(onSecond, { onChange(true) }, text = { Text(second, style = MaterialTheme.typography.titleMedium) })
    }

/** The heading at the top of a tab. */
@Composable
fun ScreenTitle(text: String, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).statusBarsPadding().height(56.dp).padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        actions()
    }
}

/** The bar of a page opened on top of a tab. */
@Composable
fun PageBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).statusBarsPadding().height(56.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onBack) { AppIcon(R.drawable.ic_arrow_back, "Back") }
        Text(title, Modifier.weight(1f).padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
        actions()
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(Modifier.padding(padding), content = content)
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.padding(top = 12.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)

/** The black line of a nutrition label. */
@Composable
fun Rule(thickness: Dp = 1.dp, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.onSurface) =
    Spacer(modifier.fillMaxWidth().height(thickness).background(color))

@Composable
fun Hairline(modifier: Modifier = Modifier) = Rule(1.dp, modifier, MaterialTheme.colorScheme.outlineVariant)

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun GradeBadge(grade: Grade?, size: Dp = 32.dp) {
    val color = grade?.let { dietColors.of(it) } ?: MaterialTheme.colorScheme.surfaceVariant
    Box(
        Modifier.size(size).clip(RoundedCornerShape(size / 6)).background(color)
            .semantics(mergeDescendants = true) { contentDescription = grade?.let { "Health score ${it.name}" } ?: "Not scored" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            grade?.name ?: "?",
            style = MaterialTheme.typography.displaySmall.copy(fontSize = (size.value * 0.68f).sp, lineHeight = (size.value * 0.8f).sp),
            color = if (grade == null) MaterialTheme.colorScheme.onSurfaceVariant else color.readable,
        )
    }
}

/** A bar that fills up to a goal. Going over fills it completely and is up to the caller to say in words. */
@Composable
fun Meter(fraction: Double, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val track = dietColors.track
    Canvas(modifier.fillMaxWidth().height(height)) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = radius)
        val width = size.width * fraction.coerceIn(0.0, 1.0).toFloat()
        if (width > 0) drawRoundRect(color, size = Size(width.coerceAtLeast(size.height), size.height), cornerRadius = radius)
    }
}

/** A scale of colored bands with a marker at [value], and the limits written under it. */
@Composable
fun BandScale(bands: List<Band>, value: Double, modifier: Modifier = Modifier) {
    val colors = bands.map { dietColors.of(it.tone) }
    val ink = MaterialTheme.colorScheme.onSurface
    val surface = MaterialTheme.colorScheme.surface
    val from = bands.first().from
    val span = bands.last().to - from
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = "${bands.bandOf(value).label}, ${oneDecimal(value)}" }) {
        Canvas(Modifier.fillMaxWidth().height(24.dp)) {
            val gap = 2.dp.toPx()
            val top = 7.dp.toPx()
            val barHeight = 10.dp.toPx()
            bands.forEachIndexed { i, band ->
                val x1 = ((band.from - from) / span).toFloat() * size.width
                val x2 = ((band.to - from) / span).toFloat() * size.width
                drawRoundRect(
                    colors[i], Offset(x1, top), Size(x2 - x1 - if (i < bands.lastIndex) gap else 0f, barHeight), CornerRadius(3.dp.toPx()),
                )
            }
            val markerWidth = 6.dp.toPx()
            val x = (((value - from) / span).coerceIn(0.0, 1.0).toFloat() * size.width).coerceIn(markerWidth, size.width - markerWidth)
            val ring = 2.dp.toPx()
            drawRoundRect(
                surface, Offset(x - markerWidth / 2 - ring, 0f), Size(markerWidth + ring * 2, size.height), CornerRadius(5.dp.toPx()),
            )
            drawRoundRect(ink, Offset(x - markerWidth / 2, ring), Size(markerWidth, size.height - ring * 2), CornerRadius(3.dp.toPx()))
        }
        Row(Modifier.fillMaxWidth()) {
            bands.forEachIndexed { i, band ->
                Text(
                    if (i == 0) "" else grams(band.from),
                    Modifier.weight(((band.to - band.from) / span).toFloat()),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/** Choices in one line that scrolls sideways, or on several lines with [wrap]. */
@Composable
fun <T> Chips(
    options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier, wrap: Boolean = false,
) {
    val chips = @Composable {
        options.forEach { option ->
            FilterChip(
                selected = option == selected,
                onClick = { onSelect(option) },
                label = { Text(label(option)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        }
    }
    val gap = Arrangement.spacedBy(8.dp)
    if (wrap) FlowRow(modifier, horizontalArrangement = gap) { chips() }
    else Row(modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = gap) { chips() }
}

@Composable
fun SideButton(onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable RowScope.() -> Unit) = OutlinedButton(
    onClick, modifier.height(52.dp), enabled,
    shape = MaterialTheme.shapes.medium,
    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.onSurface),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    contentPadding = PaddingValues(horizontal = 12.dp),
    content = content,
)

@Composable
fun NumberField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    unit: String,
    modifier: Modifier = Modifier,
    decimals: Boolean = true,
    error: String? = null,
) = OutlinedTextField(
    value = value,
    onValueChange = { text -> onChange(text.filter { it.isDigit() || decimals && it in ".," }.take(8)) },
    modifier = modifier,
    label = { Text(label) },
    suffix = { Text(unit) },
    singleLine = true,
    isError = error != null,
    supportingText = error?.let { { Text(it) } },
    keyboardOptions = KeyboardOptions(keyboardType = if (decimals) KeyboardType.Decimal else KeyboardType.Number),
)

/** A field that opens a calendar. */
@Composable
fun DateField(
    label: String,
    date: LocalDate?,
    onChange: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    max: LocalDate = LocalDate.now(),
    error: String? = null,
    /** Opens with a field to type in, for dates that are decades away. */
    typed: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    val touch = remember { MutableInteractionSource() }
    LaunchedEffect(touch) { touch.interactions.collect { if (it is PressInteraction.Release) open = true } }
    OutlinedTextField(
        value = date?.let(::longDate).orEmpty(),
        onValueChange = {},
        readOnly = true,
        modifier = modifier,
        label = { Text(label) },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        trailingIcon = { IconButton({ open = true }) { AppIcon(R.drawable.ic_calendar_today, "Choose a date") } },
        interactionSource = touch,
        singleLine = true,
    )
    if (open) DateDialog(date ?: max, max, onDismiss = { open = false }, typed = typed) { onChange(it); open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(date: LocalDate, max: LocalDate, onDismiss: () -> Unit, typed: Boolean = false, onPick: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = if (typed) null else date.toEpochDay() * DAY_MILLIS,
        initialDisplayMode = if (typed) DisplayMode.Input else DisplayMode.Picker,
        yearRange = 1900..max.year,
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= max.toEpochDay() * DAY_MILLIS
            override fun isSelectableYear(year: Int) = year <= max.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } },
                enabled = state.selectedDateMillis != null,
            ) { Text("Choose") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    ) { DatePicker(state) }
}

private const val DAY_MILLIS = 86_400_000L

@Composable
fun ConfirmDialog(title: String, text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title) },
    text = { Text(text) },
    confirmButton = {
        TextButton({ onConfirm(); onDismiss() }) { Text(action, color = MaterialTheme.colorScheme.error) }
    },
    dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
)

@Composable
fun ErrorNote(text: String, modifier: Modifier = Modifier) = Surface(
    modifier.fillMaxWidth(),
    color = MaterialTheme.colorScheme.errorContainer,
    contentColor = MaterialTheme.colorScheme.onErrorContainer,
    shape = MaterialTheme.shapes.medium,
) { Text(text, Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium) }

/** Shown where there is nothing yet, with the way to change that. */
@Composable
fun EmptyNote(title: String, text: String, action: String? = null, onAction: () -> Unit = {}) = Panel {
    Text(title, style = MaterialTheme.typography.titleMedium)
    Muted(text, Modifier.padding(top = 2.dp))
    if (action != null) {
        SideButton(onAction, Modifier.padding(top = 12.dp)) { Text(action) }
    }
}

/** One line of a list: something in front, a title with details, and a value. */
@Composable
fun ListRow(
    title: String,
    details: String,
    value: String,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leading()
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (details.isNotEmpty()) Muted(details)
        }
        Text(value, style = MaterialTheme.typography.titleMedium)
    }
}
