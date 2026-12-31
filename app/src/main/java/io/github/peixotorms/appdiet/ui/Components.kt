package io.github.peixotorms.appdiet.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonColors
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerFormatter
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.peixotorms.appdiet.Notice
import io.github.peixotorms.appdiet.R
import io.github.peixotorms.appdiet.domain.Band
import io.github.peixotorms.appdiet.domain.Grade
import io.github.peixotorms.appdiet.domain.bandOf
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.delay

/** Space between the content and the edges of the screen. */
val edge = 20.dp

// Text and structure

@Composable
fun AppIcon(@DrawableRes id: Int, description: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) =
    Icon(painterResource(id), description, modifier, tint)

/** The heading at the top of a tab. */
@Composable
fun ScreenTitle(text: String, actions: @Composable RowScope.() -> Unit = {}) = Row(
    Modifier.fillMaxWidth().statusBarsPadding().height(64.dp).padding(start = edge, end = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
    actions()
}

/** The bar of a page opened on top of a tab. */
@Composable
fun PageBar(title: String, onBack: () -> Unit, actions: @Composable RowScope.() -> Unit = {}) = Row(
    Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(horizontal = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    IconButton(onBack) { AppIcon(R.drawable.ic_arrow_back, "Back") }
    Text(title, Modifier.weight(1f).padding(start = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleLarge)
    actions()
}

/** A soft gray area that keeps related things together. */
@Composable
fun Panel(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceContainer, content: @Composable ColumnScope.() -> Unit) =
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = color) { Column(Modifier.padding(20.dp), content = content) }

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge)

@Composable
fun Hairline(modifier: Modifier = Modifier) =
    Spacer(modifier.fillMaxWidth().height(1.dp).background(MaterialTheme.colorScheme.outlineVariant))

@Composable
fun Muted(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** One line of facts: what it is, and its value. */
@Composable
fun Fact(label: String, value: String, modifier: Modifier = Modifier, quiet: Boolean = false) = Row(modifier.padding(vertical = 9.dp)) {
    Text(
        label, Modifier.weight(1f).padding(end = 12.dp), style = MaterialTheme.typography.bodyLarge,
        color = if (quiet) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified,
    )
    Text(value, style = if (quiet) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium)
}

/** One line of a list: something in front, a title with details, and a value. */
@Composable
fun ListRow(
    title: String, details: String, value: String, onClick: (() -> Unit)?, modifier: Modifier = Modifier, leading: @Composable () -> Unit = {},
) = Row(
    modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).padding(horizontal = edge, vertical = 10.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    leading()
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (details.isNotEmpty()) Muted(details)
    }
    Text(value, style = MaterialTheme.typography.titleMedium)
}

@Composable
fun ErrorNote(text: String, modifier: Modifier = Modifier) = Surface(
    modifier.fillMaxWidth(),
    color = MaterialTheme.colorScheme.errorContainer,
    contentColor = MaterialTheme.colorScheme.onErrorContainer,
    shape = MaterialTheme.shapes.medium,
) { Text(text, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium) }

/** Says that the AI is busy with something. */
@Composable
fun Working(text: String, modifier: Modifier = Modifier) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    CircularProgressIndicator(Modifier.padding(end = 12.dp).size(18.dp), strokeWidth = 2.dp)
    Muted(text)
}

/** Shown where there is nothing yet, with the way to change that. */
@Composable
fun EmptyNote(title: String, text: String, action: String? = null, onAction: () -> Unit = {}) = Panel {
    Text(title, style = MaterialTheme.typography.titleLarge)
    Muted(text, Modifier.padding(top = 4.dp))
    if (action != null) PrimaryButton(action, onAction, Modifier.padding(top = 16.dp))
}

// Buttons and choices

/** With [compact] it is as high as an icon button, to sit in a row of them. */
@Composable
fun PrimaryButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, busy: Boolean = false, compact: Boolean = false,
) = PillButton(text, onClick, modifier, enabled, null, busy, compact, ButtonDefaults.buttonColors())

@Composable
fun SoftButton(
    text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, @DrawableRes icon: Int? = null, busy: Boolean = false,
    compact: Boolean = false,
) = PillButton(
    text, onClick, modifier, enabled, icon, busy, compact,
    ButtonDefaults.buttonColors(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.colorScheme.onSurface),
)

@Composable
private fun PillButton(
    text: String, onClick: () -> Unit, modifier: Modifier, enabled: Boolean, @DrawableRes icon: Int?, busy: Boolean, compact: Boolean, colors: ButtonColors,
) = Button(
    onClick, modifier.height(if (compact) 40.dp else 52.dp), enabled, shape = CircleShape, colors = colors,
    contentPadding = PaddingValues(horizontal = if (compact) 16.dp else 20.dp),
) {
    if (busy) CircularProgressIndicator(Modifier.padding(end = 10.dp).size(18.dp), color = LocalContentColor.current, strokeWidth = 2.dp)
    if (icon != null) AppIcon(icon, null, Modifier.padding(end = 8.dp).size(20.dp))
    Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1)
}

@Composable
fun RoundButton(
    @DrawableRes icon: Int, description: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
    size: Dp = 48.dp, iconSize: Dp = 22.dp, primary: Boolean = false,
) = Surface(
    onClick, modifier.size(size), enabled, shape = CircleShape,
    color = if (!primary) MaterialTheme.colorScheme.surfaceContainerHighest
    else if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f),
) {
    Box(contentAlignment = Alignment.Center) {
        AppIcon(icon, description, Modifier.size(iconSize), LocalContentColor.current.copy(alpha = if (enabled) 1f else 0.3f))
    }
}

/** Two or more views of the same thing, one of them on. */
@Composable
fun <T> Segmented(
    options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier, spoken: (T) -> String = label,
    icon: ((T) -> Int)? = null,
) = Row(
    modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(3.dp).selectableGroup(),
) {
    options.forEach { option ->
        val on = option == selected
        Box(
            Modifier.weight(1f).height(42.dp)
                .then(if (on) Modifier.shadow(1.dp, CircleShape).background(dietColors.raised) else Modifier.clip(CircleShape))
                .selectable(on, role = Role.Tab) { onSelect(option) }
                .semantics { contentDescription = spoken(option) },
            contentAlignment = Alignment.Center,
        ) {
            val color = if (on) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
            if (icon != null) AppIcon(icon(option), null, Modifier.size(28.dp), color)
            else Text(label(option), style = MaterialTheme.typography.labelLarge, maxLines = 1, color = color)
        }
    }
}

/** Choices in one line that scrolls sideways, or on several lines with [wrap]. [inset] is where the line starts. */
@Composable
fun <T> Pills(
    options: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit, modifier: Modifier = Modifier, wrap: Boolean = false, inset: Dp = 0.dp,
) {
    val pills = @Composable {
        options.forEach { option ->
            val on = option == selected
            Box(
                Modifier.height(42.dp).clip(CircleShape)
                    .background(if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHighest)
                    .selectable(on, role = Role.RadioButton) { onSelect(option) }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label(option), style = MaterialTheme.typography.labelLarge,
                    color = if (on) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
    val gap = Arrangement.spacedBy(8.dp)
    if (wrap) FlowRow(modifier, horizontalArrangement = gap, verticalArrangement = gap) { pills() }
    else Row(modifier.horizontalScroll(rememberScrollState()).padding(horizontal = inset), horizontalArrangement = gap) { pills() }
}

/** Today, yesterday, or any other day. */
@Composable
fun DayPills(date: LocalDate, today: LocalDate, onChange: (LocalDate) -> Unit, modifier: Modifier = Modifier) {
    var choosing by remember { mutableStateOf(false) }
    val yesterday = today.minusDays(1)
    // The last pill opens the calendar, and shows the date once one is chosen.
    val other = if (date == today || date == yesterday) null else date
    Pills(listOf(today, yesterday, other), date.takeIf { it != other } ?: other, { day ->
        when (day) {
            today -> "Today"
            yesterday -> "Yesterday"
            null -> "Another day"
            else -> longDate(day)
        }
    }, { day -> if (day == null || day == other) choosing = true else onChange(day) }, modifier)
    if (choosing) DateDialog(date, today, { choosing = false }) { onChange(it); choosing = false }
}

/** A large number between a minus and a plus. It can also be typed. */
@Composable
fun NumberStepper(text: String, unit: String, label: String, onChange: (String) -> Unit, next: (Double, up: Boolean) -> Double, modifier: Modifier = Modifier) {
    val value = parseNumber(text)
    var field by remember { mutableStateOf(TextFieldValue(text)) }
    if (field.text != text) field = TextFieldValue(text, TextRange(text.length))
    var focused by remember { mutableStateOf(false) }
    // Typing replaces the number that was there.
    LaunchedEffect(focused) { if (focused) field = field.copy(selection = TextRange(0, field.text.length)) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        RoundButton(R.drawable.ic_remove, "Less", { onChange(editable(next(value ?: 0.0, false))) }, enabled = value != null)
        Row(Modifier.weight(1f), horizontalArrangement = Arrangement.Center) {
            BasicTextField(
                field,
                {
                    val clean = numeric(it.text)
                    field = if (clean == it.text) it else TextFieldValue(clean, TextRange(clean.length))
                    if (clean != text) onChange(clean)
                },
                Modifier.alignByBaseline().widthIn(min = 32.dp).width(IntrinsicSize.Min)
                    .onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label },
                textStyle = MaterialTheme.typography.displayMedium.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                decorationBox = { input ->
                    Box(contentAlignment = Alignment.Center) {
                        if (field.text.isEmpty()) Text("0", Modifier.clearAndSetSemantics {}, style = MaterialTheme.typography.displayMedium, color = MaterialTheme.colorScheme.outline)
                        input()
                    }
                },
            )
            Text(" $unit", Modifier.alignByBaseline(), style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        RoundButton(R.drawable.ic_add, "More", { onChange(editable(next(value ?: 0.0, true))) })
    }
}

// Fields

private fun numeric(text: String, decimals: Boolean = true) = text.filter { it.isDigit() || decimals && it in ".," }.take(8)

@Composable
fun Field(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    hint: String? = null,
    error: String? = null,
    unit: String? = null,
    options: KeyboardOptions = KeyboardOptions.Default,
    transformation: VisualTransformation = VisualTransformation.None,
    touch: MutableInteractionSource? = null,
    trailing: (@Composable () -> Unit)? = null,
) = TextField(
    value = value,
    onValueChange = onChange,
    modifier = modifier.fillMaxWidth(),
    readOnly = touch != null,
    label = { Text(label) },
    suffix = unit?.let { { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) } },
    trailingIcon = trailing,
    supportingText = (error ?: hint)?.let { { Text(it) } },
    isError = error != null,
    visualTransformation = transformation,
    keyboardOptions = options,
    singleLine = true,
    interactionSource = touch,
    shape = MaterialTheme.shapes.medium,
    colors = plainField(),
)

/** A gray field without the line under it. */
@Composable
fun plainField(fill: Color = MaterialTheme.colorScheme.surfaceContainerHighest) = TextFieldDefaults.colors(
    focusedContainerColor = fill, unfocusedContainerColor = fill, errorContainerColor = MaterialTheme.colorScheme.errorContainer,
    focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent, errorIndicatorColor = Color.Transparent,
    focusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
)

@Composable
fun NumberField(
    label: String, value: String, onChange: (String) -> Unit, unit: String, modifier: Modifier = Modifier, decimals: Boolean = true, error: String? = null,
) = Field(
    label, value, { onChange(numeric(it, decimals)) }, modifier, error = error, unit = unit,
    options = KeyboardOptions(keyboardType = if (decimals) KeyboardType.Decimal else KeyboardType.Number),
)

/** A field that opens a calendar. */
@Composable
fun DateField(
    label: String, date: LocalDate?, onChange: (LocalDate) -> Unit, modifier: Modifier = Modifier, max: LocalDate = LocalDate.now(), error: String? = null,
    /** Opens with a field to type in, for dates that are decades away. */
    typed: Boolean = false,
) {
    var open by remember { mutableStateOf(false) }
    val touch = remember { MutableInteractionSource() }
    LaunchedEffect(touch) { touch.interactions.collect { if (it is PressInteraction.Release) open = true } }
    Field(label, date?.let(::longDate).orEmpty(), {}, modifier, error = error, touch = touch)
    if (open) DateDialog(date ?: max, max, onDismiss = { open = false }, typed = typed) { onChange(it); open = false }
}

// Dialogs and sheets

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateDialog(date: LocalDate, max: LocalDate, onDismiss: () -> Unit, typed: Boolean = false, onPick: (LocalDate) -> Unit) {
    // Day first, whatever the language of the phone.
    val state = remember {
        DatePickerState(
            locale = Locale.UK,
            initialSelectedDateMillis = if (typed) null else date.toEpochDay() * DAY_MILLIS,
            initialDisplayMode = if (typed) DisplayMode.Input else DisplayMode.Picker,
            yearRange = 1900..max.year,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= max.toEpochDay() * DAY_MILLIS
                override fun isSelectableYear(year: Int) = year <= max.year
            },
        )
    }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = { state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } },
                enabled = state.selectedDateMillis != null,
            ) { Text("Choose") }
        },
        dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
    ) { DatePicker(state, dateFormatter = dayFirst) }
}

private const val DAY_MILLIS = 86_400_000L

@OptIn(ExperimentalMaterial3Api::class)
private val dayFirst = DatePickerDefaults.dateFormatter().let { standard ->
    object : DatePickerFormatter by standard {
        override fun formatDate(dateMillis: Long?, locale: Locale, forContentDescription: Boolean) = standard.formatDate(dateMillis, Locale.UK, forContentDescription)
    }
}

@Composable
fun ConfirmDialog(title: String, text: String, action: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismissRequest = onDismiss,
    title = { Text(title, style = MaterialTheme.typography.headlineSmall) },
    text = { Text(text) },
    confirmButton = {
        TextButton({ onConfirm(); onDismiss() }) { Text(action, color = MaterialTheme.colorScheme.error) }
    },
    dismissButton = { TextButton(onDismiss) { Text("Cancel") } },
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(
    title: String, onDismiss: () -> Unit,
    /** Shows an arrow before the title. */
    onBack: (() -> Unit)? = null,
    action: @Composable () -> Unit = {},
    /** Off when the content is a list that scrolls by itself. */
    scrolls: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) = ModalBottomSheet(
    onDismissRequest = onDismiss,
    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
) {
    Column((if (scrolls) Modifier.verticalScroll(rememberScrollState()) else Modifier).padding(start = edge, end = edge, bottom = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (onBack != null) IconButton(onBack, Modifier.offset(x = (-12).dp)) { AppIcon(R.drawable.ic_arrow_back, "Back") }
            Text(title, Modifier.weight(1f).offset(x = if (onBack != null) (-8).dp else 0.dp).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
            action()
        }
        content()
    }
}

/** Slides in at the top, where neither the keyboard nor a sheet covers it. */
@Composable
fun NoticeHost(notice: Notice?, onDone: () -> Unit, modifier: Modifier = Modifier) {
    // Still there while it slides out.
    var last by remember { mutableStateOf(notice) }
    LaunchedEffect(notice) {
        if (notice == null) return@LaunchedEffect
        last = notice
        delay(if (notice.isError) 6000 else 2500)
        onDone()
    }
    AnimatedVisibility(notice != null, modifier, enter = slideInVertically { -it } + fadeIn(), exit = slideOutVertically { -it } + fadeOut()) {
        val shown = notice ?: last ?: return@AnimatedVisibility
        Surface(
            onDone, Modifier.statusBarsPadding().padding(horizontal = edge, vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
            shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.inverseSurface, shadowElevation = 6.dp,
        ) {
            Row(Modifier.padding(start = 14.dp, end = 20.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                // The letters' colors, because these icons sit on black in light mode and on white in dark mode.
                val color = dietColors.of(if (shown.isError) Grade.E else Grade.A).color
                Box(Modifier.size(24.dp).background(color, CircleShape), contentAlignment = Alignment.Center) {
                    AppIcon(if (shown.isError) R.drawable.ic_close else R.drawable.ic_check, null, Modifier.size(16.dp), Color.White)
                }
                Text(shown.text, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

// Letters, rings and scales

/** A square whose sides curve all the way into its corners. */
fun squircle(topLeft: Offset, size: Size) = Path().apply {
    val steps = 96
    fun bend(v: Double) = sign(v) * sqrt(abs(v))
    repeat(steps) { i ->
        val angle = 2 * PI * i / steps
        val x = topLeft.x + size.width / 2 * (1 + bend(cos(angle))).toFloat()
        val y = topLeft.y + size.height / 2 * (1 + bend(sin(angle))).toFloat()
        if (i == 0) moveTo(x, y) else lineTo(x, y)
    }
    close()
}

private val Squircle = GenericShape { size, _ -> addPath(squircle(Offset.Zero, size)) }

@Composable
fun GradeBadge(grade: Grade?, size: Dp = 44.dp) {
    val tint = grade?.let { dietColors.of(it) }
    Box(
        Modifier.size(size).clip(Squircle).background(tint?.color ?: MaterialTheme.colorScheme.surfaceContainerHighest)
            .semantics(mergeDescendants = true) { contentDescription = grade?.let { "Health score ${it.name}" } ?: "Not scored" },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            grade?.name ?: "?",
            style = MaterialTheme.typography.titleLarge.copy(fontSize = (size.value * 0.45f).sp, lineHeight = (size.value * 0.6f).sp),
            color = tint?.ink ?: MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A circle that closes when a goal is reached. */
@Composable
fun Ring(fraction: Double, color: Color, modifier: Modifier = Modifier, thickness: Dp = 14.dp, content: @Composable () -> Unit) {
    val track = dietColors.track
    val shown by animateFloatAsState(fraction.coerceIn(0.0, 1.0).toFloat(), label = "ring")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val width = thickness.toPx()
            val area = Size(size.width - width, size.height - width)
            val corner = Offset(width / 2, width / 2)
            drawArc(track, 0f, 360f, false, corner, area, style = Stroke(width))
            if (shown > 0f) drawArc(color, -90f, 360 * shown, false, corner, area, style = Stroke(width, cap = StrokeCap.Round))
        }
        content()
    }
}

/** A bar that fills up to a goal. Going over fills it completely and is up to the caller to say in words. */
@Composable
fun Meter(fraction: Double, color: Color, modifier: Modifier = Modifier, height: Dp = 6.dp) {
    val track = dietColors.track
    val shown by animateFloatAsState(fraction.coerceIn(0.0, 1.0).toFloat(), label = "meter")
    Canvas(modifier.fillMaxWidth().height(height)) {
        val radius = CornerRadius(size.height / 2)
        drawRoundRect(track, cornerRadius = radius)
        if (shown > 0) drawRoundRect(color, size = Size((size.width * shown).coerceAtLeast(size.height), size.height), cornerRadius = radius)
    }
}

/** Equally wide [bands] with their limits above, their names below, and a knob at [value]. */
@Composable
fun BandScale(bands: List<Band>, value: Double, modifier: Modifier = Modifier) {
    val colors = bands.map { dietColors.of(it.tone).color }
    val current = bands.indexOf(bands.bandOf(value))
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Normal, textAlign = TextAlign.Center)
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription = "${bands[current].label}, ${oneDecimal(value)}" }) {
        // All names get the same size, small enough for the longest one.
        val widest = bands.maxOf { measurer.measure(it.label, style, softWrap = false).size.width }
        val room = constraints.maxWidth / bands.size * 0.96f
        val names = if (widest > room) style.copy(fontSize = style.fontSize * (room / widest)) else style
        Column {
            Row {
                Spacer(Modifier.weight(0.5f))
                bands.drop(1).forEach { Text(grams(it.from), Modifier.weight(1f), style = style, color = quiet, maxLines = 1) }
                Spacer(Modifier.weight(0.5f))
            }
            Canvas(Modifier.fillMaxWidth().padding(vertical = 2.dp).height(20.dp)) {
                val gap = 3.dp.toPx()
                val bar = 6.dp.toPx()
                val width = (size.width - gap * bands.lastIndex) / bands.size
                colors.forEachIndexed { i, color ->
                    drawRoundRect(color, Offset(i * (width + gap), (size.height - bar) / 2), Size(width, bar), CornerRadius(bar / 2))
                }
                val radius = size.height / 2
                val border = 1.dp.toPx()
                val band = bands[current]
                val along = ((value - band.from) / (band.to - band.from)).coerceIn(0.0, 1.0).toFloat()
                val knob = Offset((current * (width + gap) + along * width).coerceIn(radius, size.width - radius), radius)
                drawCircle(Color.White, radius, knob)
                drawCircle(colors[current], radius - border / 2, knob, style = Stroke(border))
            }
            Row { bands.forEach { Text(it.label, Modifier.weight(1f), style = names, color = quiet, maxLines = 1, softWrap = false) } }
        }
    }
}
