package io.github.peixotorms.appdiet.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.peixotorms.appdiet.Analysis
import io.github.peixotorms.appdiet.AppViewModel
import io.github.peixotorms.appdiet.R
import io.github.peixotorms.appdiet.ai.Pork
import io.github.peixotorms.appdiet.data.LogResult
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.grade
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.delay

private const val MAX_PHOTOS = 10

/** Logs food from photos and notes, and body weight from a note or the scale button. Behind the pig it checks food for pork instead. */
@Composable
fun TrackScreen(model: AppViewModel, data: AppData, today: LocalDate, pages: Pages) {
    val analysis by model.analysis.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        when (val state = analysis) {
            is Analysis.Done -> Added(model, data, state.result, today, pages)
            is Analysis.Checked -> Checked(model, state)
            is Analysis.Running -> Reading(model, state)
            else -> BoxWithConstraints {
                val tight = maxHeight < 400.dp
                Column { Draft(model, data, (state as? Analysis.Failed)?.message, today, pages, tight) }
            }
        }
    }
}

@Composable
private fun TrackTitle(model: AppViewModel) {
    val pork by model.pork.collectAsStateWithLifecycle()
    ScreenTitle("Track") {
        Segmented(
            listOf(false, true), pork, { if (it) "Pork check" else "Track food" }, model::setPork, Modifier.padding(end = 8.dp).width(148.dp),
            icon = { if (it) R.drawable.ic_pig else R.drawable.ic_nav_track },
        )
    }
}

/**
 * What to do in the middle, and a box for the photos and the note at the bottom.
 * [tight] is for small phones with the keyboard open, where the box needs all the room.
 */
@Composable
private fun ColumnScope.Draft(model: AppViewModel, data: AppData, failure: String?, today: LocalDate, pages: Pages, tight: Boolean) {
    val note by model.note.collectAsStateWithLifecycle()
    val draftDay by model.draftDay.collectAsStateWithLifecycle()
    val photos by model.photos.collectAsStateWithLifecycle()
    val photoError by model.photoError.collectAsStateWithLifecycle()
    val pork by model.pork.collectAsStateWithLifecycle()
    val ai by model.ai.collectAsStateWithLifecycle()
    var weighing by rememberSaveable { mutableStateOf(false) }
    val date = draftDay?.let(LocalDate::ofEpochDay) ?: today
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)) { uris ->
        if (uris.isNotEmpty()) model.addPhotos(uris.take(MAX_PHOTOS - photos.size))
    }
    val room = photos.size < MAX_PHOTOS

    if (tight) Spacer(Modifier.statusBarsPadding())
    else {
        TrackTitle(model)
        // A pork check has no day.
        if (pork) Spacer(Modifier.height(50.dp))
        else DayPills(date, today, { model.setDraftDate(it.takeIf { day -> day != today }) }, Modifier.padding(horizontal = edge, vertical = 4.dp))
    }
    val errors = listOfNotNull(photoError, failure)
    // The texts, and then the size of the buttons, give way when the keyboard or a message needs the room.
    val messages = 84.dp * errors.size + if (ai.isReady) 0.dp else 200.dp
    val notices = @Composable {
        if (messages > 0.dp) Column(Modifier.padding(top = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (!ai.isReady) EmptyNote("Connect your AI first", "Reading food needs an endpoint, a key and a model.", "Open AI Settings", pages::openAi)
            errors.forEach { ErrorNote(it) }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
        if (pork) {
            val asks = maxHeight - messages >= 148.dp
            val photoSize = (maxHeight - messages - 96.dp - if (asks) 52.dp else 0.dp).coerceIn(64.dp, 200.dp)
            Middle(Modifier.fillMaxSize()) {
                if (asks) Question("Does it contain pork?", Modifier.padding(bottom = 20.dp))
                RoundButton(R.drawable.ic_photo_camera, "Take photo", pages::openCamera, enabled = room, size = photoSize, iconSize = photoSize * 0.42f, primary = true)
                if (messages == 0.dp && photoSize >= 88.dp) Spacer(Modifier.height(80.dp))
                notices()
            }
        } else {
            val size = if (maxHeight - messages >= 108.dp) 88.dp else 64.dp
            val left = (maxHeight - messages - size - 12.dp) / LocalDensity.current.fontScale
            Column {
                Middle(Modifier.fillMaxWidth().weight(1f)) {
                    if (left >= 60.dp) Question("What did you eat?")
                    if (left >= 130.dp) Text(
                        "Take photos, write a note, or both. You can also write your weight, like \"81.4 kg today\". Photos are deleted once they are read.",
                        Modifier.padding(horizontal = 12.dp).padding(top = 12.dp), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center,
                    )
                    notices()
                }
                Row(Modifier.align(Alignment.CenterHorizontally).padding(top = 4.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    RoundButton(R.drawable.ic_photo_camera, "Take photo", pages::openCamera, enabled = room, size = size, iconSize = size * 0.41f, primary = true)
                    RoundButton(
                        R.drawable.ic_image, "Choose photos", { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        enabled = room, size = size, iconSize = size * 0.41f,
                    )
                    RoundButton(R.drawable.ic_weight, "Enter weight", { weighing = true }, size = size, iconSize = size * 0.41f)
                }
            }
        }
    }
    Surface(Modifier.fillMaxWidth().padding(12.dp), shape = RoundedCornerShape(30.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
        Row(verticalAlignment = Alignment.Bottom) {
            Column(Modifier.weight(1f)) {
                if (photos.isNotEmpty()) PhotoRow(model, photos, if (tight) 56.dp else 84.dp, Modifier.padding(start = 8.dp, top = 8.dp), onRemove = model::removePhoto)
                NoteField(
                    note, model::setNote,
                    if (photos.isEmpty()) if (pork) "Name or ingredients" else "2 boiled eggs and a banana"
                    else if (pork) "Add a note, like \"it is halal\"" else "Add a note, like \"ate half of it\"",
                )
            }
            RoundButton(
                if (pork) R.drawable.ic_search else R.drawable.ic_add,
                if (failure != null) "Try again" else if (pork) "Check" else if (date == today) "Add to today" else "Add to ${shortDate(date)}",
                model::analyze, Modifier.padding(8.dp), enabled = ai.isReady && (photos.isNotEmpty() || note.isNotBlank()),
                size = 44.dp, iconSize = 26.dp, primary = true,
            )
        }
    }
    if (weighing) WeightSheet(model, data, date, today) { weighing = false }
}

@Composable
private fun Middle(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) = Column(
    modifier.verticalScroll(rememberScrollState()).padding(horizontal = edge, vertical = 8.dp),
    verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally, content = content,
)

@Composable
private fun Question(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)

/** One line that grows with the text, up to four. */
@Composable
private fun NoteField(text: String, onChange: (String) -> Unit, hint: String) {
    val style = MaterialTheme.typography.bodyLarge
    BasicTextField(
        text, onChange, Modifier.fillMaxWidth(), textStyle = style.copy(color = MaterialTheme.colorScheme.onSurface),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface), maxLines = 4,
    ) { field ->
        Box(Modifier.heightIn(min = 60.dp).padding(start = 20.dp, end = 4.dp, top = 16.dp, bottom = 16.dp), contentAlignment = Alignment.CenterStart) {
            if (text.isEmpty()) Text(hint, style = style, color = MaterialTheme.colorScheme.onSurfaceVariant)
            field()
        }
    }
}

@Composable
private fun PhotoRow(model: AppViewModel, photos: List<File>, size: Dp, modifier: Modifier = Modifier, onRemove: ((File) -> Unit)? = null) = Row(
    modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    photos.forEachIndexed { i, file ->
        Box(Modifier.size(size).clip(MaterialTheme.shapes.medium).background(dietColors.track)) {
            val image by produceState<ImageBitmap?>(null, file) { value = model.thumbnail(file)?.asImageBitmap() }
            image?.let { Image(it, "Photo ${i + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            if (onRemove != null) Surface(
                onClick = { onRemove(file) },
                modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(28.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.inverseSurface,
            ) { AppIcon(R.drawable.ic_close, "Remove photo ${i + 1}", Modifier.padding(6.dp)) }
        }
    }
}

@Composable
private fun ColumnScope.Reading(model: AppViewModel, state: Analysis.Running) {
    val note by model.note.collectAsStateWithLifecycle()
    val photos by model.photos.collectAsStateWithLifecycle()
    var seconds by remember { mutableStateOf(0L) }
    LaunchedEffect(state.since) {
        while (true) {
            seconds = (System.currentTimeMillis() - state.since) / 1000
            delay(500)
        }
    }
    ScreenTitle("Track")
    Column(
        Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(edge),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (photos.isNotEmpty()) PhotoRow(model, photos, 112.dp)
        if (note.isNotBlank()) Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
            Text(note, Modifier.padding(horizontal = 18.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyLarge)
        }
        CircularProgressIndicator(Modifier.padding(top = 16.dp).size(32.dp), color = dietColors.neutral.color, trackColor = dietColors.track, strokeWidth = 3.dp)
        Text(if (photos.isNotEmpty()) "Reading ${plural(photos.size, "photo")}" else "Reading your note", style = MaterialTheme.typography.titleLarge)
        Muted("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}. You can leave this screen.")
    }
    SoftButton("Cancel", model::cancelAnalysis, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 20.dp))
}

@Composable
private fun ColumnScope.Checked(model: AppViewModel, result: Analysis.Checked) {
    val single = result.items.size == 1
    TrackTitle(model)
    Column(
        Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = edge, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        result.items.forEach { item ->
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (single && result.photo != null) Image(
                        result.photo.asImageBitmap(), null, Modifier.size(84.dp).clip(MaterialTheme.shapes.medium), contentScale = ContentScale.Crop,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(item.name, style = MaterialTheme.typography.titleLarge)
                        if (item.brand.isNotEmpty()) Muted(item.brand)
                    }
                }
                val (color, icon) = when (item.verdict) {
                    Pork.YES -> dietColors.bad.color to R.drawable.ic_pig
                    Pork.LIKELY -> dietColors.warning.color to R.drawable.ic_pig
                    Pork.NONE, Pork.HALAL -> dietColors.good.color to R.drawable.ic_check
                    Pork.UNKNOWN -> MaterialTheme.colorScheme.surfaceContainerHighest to R.drawable.ic_info
                }
                Surface(
                    Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge, color = color,
                    contentColor = if (item.verdict == Pork.UNKNOWN) MaterialTheme.colorScheme.onSurface else dietColors.good.ink,
                ) {
                    Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        val size = if (single) 72.dp else 44.dp
                        // The check mark has empty space on its left. Without it, it lines up with the words.
                        AppIcon(icon, null, Modifier.offset(x = if (icon == R.drawable.ic_check) size * -0.16f else 0.dp).size(size))
                        Text(item.verdict.label, style = if (single) MaterialTheme.typography.displayMedium else MaterialTheme.typography.headlineLarge)
                        if (item.reason.isNotEmpty()) Text(item.reason, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
    PrimaryButton("Check another", model::resetAnalysis, Modifier.fillMaxWidth().padding(horizontal = edge, vertical = 16.dp))
}

@Composable
private fun ColumnScope.Added(model: AppViewModel, data: AppData, result: LogResult, today: LocalDate, pages: Pages) {
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var weighing by rememberSaveable { mutableStateOf<Long?>(null) }
    val entries = result.logged.mapNotNull { logged -> data.entries.find { it.id == logged.entryId }?.let { logged to it } }
    val weights = result.weights.mapNotNull { logged -> data.loggedWeights.find { it.date == logged.date }?.let { logged to it } }
    ScreenTitle(if (result.logged.isEmpty()) "Weight saved" else "Added to ${if (result.date == today) "today" else shortDate(result.date)}")
    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 16.dp)) {
        Muted(
            if (entries.isEmpty() && weights.isEmpty()) "Everything from this answer was removed." else "Tap a line to change or remove it.",
            Modifier.padding(horizontal = edge, vertical = 4.dp),
        )
        weights.forEach { (logged, weight) ->
            ListRow(
                "Weight", dayTitle(weight.date, today) + logged.before?.let { ", was ${oneDecimal(it)} kg" }.orEmpty(), "${oneDecimal(weight.kg)} kg",
                onClick = { weighing = weight.date.toEpochDay() }, Modifier.padding(top = 8.dp),
            ) {
                Box(Modifier.size(44.dp).background(MaterialTheme.colorScheme.surfaceContainerHighest, MaterialTheme.shapes.small), contentAlignment = Alignment.Center) {
                    AppIcon(R.drawable.ic_weight, null)
                }
            }
        }
        entries.forEach { (logged, entry) ->
            // "Whole package" is no longer true once the amount was corrected.
            val note = logged.amountNote.takeIf { it.isNotEmpty() && entry.amount == logged.amount }
            ListRow(
                entry.name,
                listOf(entry.brand, amountText(entry.amount, entry.unit) + note?.let { " ($it)" }.orEmpty()).filter(String::isNotEmpty).joinToString(", "),
                "${whole(entry.nutrients.kcal)} kcal",
                onClick = { editing = entry.id },
                Modifier.padding(top = 8.dp),
            ) { GradeBadge(entry.grade) }
            Column(Modifier.padding(start = edge + 58.dp, end = edge, bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Muted(macroText(entry.nutrients))
                entry.foodId?.let { data.foodsById[it] }?.reason?.takeIf(String::isNotEmpty)?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                val news = when {
                    logged.isNew -> "New in your foods"
                    logged.changes.isNotEmpty() -> "Updated from the label: " + logged.changes.joinToString(", ") { "${it.label.lowercase()} ${it.from} to ${it.to}" }
                    else -> null
                }
                if (news != null) Text(news, style = MaterialTheme.typography.titleSmall, color = dietColors.neutralText)
                if (logged.piece != null) Text("Saved: one piece = ${amountText(logged.piece, logged.unit)}", style = MaterialTheme.typography.titleSmall, color = dietColors.neutralText)
            }
        }
        if (result.skipped.isNotEmpty()) Panel(Modifier.padding(horizontal = edge, vertical = 12.dp)) {
            Text("Not added", style = MaterialTheme.typography.titleMedium)
            result.skipped.forEach { s -> Muted(listOf(s.what, s.why).filter(String::isNotEmpty).joinToString(": "), Modifier.padding(top = 4.dp)) }
        }
    }
    Row(Modifier.padding(horizontal = edge, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        SoftButton("Track more", model::resetAnalysis, Modifier.weight(1f))
        PrimaryButton("Done", { model.resetAnalysis(); pages.tab = Tab.PROGRESS }, Modifier.weight(1f))
    }
    data.entries.find { it.id == editing }?.let { EntrySheet(model, it, today) { editing = null } }
    weighing?.let { WeightSheet(model, data, LocalDate.ofEpochDay(it), today) { weighing = null } }
}
