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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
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
import io.github.peixotorms.appdiet.data.LogResult
import io.github.peixotorms.appdiet.domain.AppData
import io.github.peixotorms.appdiet.domain.grade
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.delay

private const val MAX_PHOTOS = 10

/** Logs food from photos and notes, and body weight from a note or the scale button. */
@Composable
fun TrackScreen(model: AppViewModel, data: AppData, today: LocalDate, pages: Pages) {
    val analysis by model.analysis.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize()) {
        when (val state = analysis) {
            is Analysis.Done -> Added(model, data, state.result, today, pages)
            is Analysis.Running -> Reading(model, state)
            else -> BoxWithConstraints {
                val tight = maxHeight < 400.dp
                Column { Draft(model, data, (state as? Analysis.Failed)?.message, today, pages, tight) }
            }
        }
    }
}

/**
 * Written like a chat: the question in the middle, and a box with the photos and the note at the bottom.
 * [tight] is for small phones with the keyboard open, where the box needs all the room.
 */
@Composable
private fun ColumnScope.Draft(model: AppViewModel, data: AppData, failure: String?, today: LocalDate, pages: Pages, tight: Boolean) {
    val note by model.note.collectAsStateWithLifecycle()
    val draftDay by model.draftDay.collectAsStateWithLifecycle()
    val photos by model.photos.collectAsStateWithLifecycle()
    val photoError by model.photoError.collectAsStateWithLifecycle()
    val ai by model.ai.collectAsStateWithLifecycle()
    var weighing by rememberSaveable { mutableStateOf(false) }
    val date = draftDay?.let(LocalDate::ofEpochDay) ?: today
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)) { uris ->
        if (uris.isNotEmpty()) model.addPhotos(uris.take(MAX_PHOTOS - photos.size))
    }

    if (tight) Spacer(Modifier.statusBarsPadding())
    else {
        ScreenTitle("Track")
        DayPills(date, today, { model.setDraftDate(it.takeIf { day -> day != today }) }, Modifier.padding(horizontal = edge, vertical = 4.dp))
    }
    Column(
        Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = edge, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (!tight) Text("What did you eat?", Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        if (photos.isEmpty() && note.isBlank()) Text(
            "Take photos, write a note, or both. You can also write your weight, like \"81.4 kg today\". Photos are deleted once they are read.",
            Modifier.padding(horizontal = 12.dp), textAlign = TextAlign.Center,
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!ai.isReady) EmptyNote("Connect your AI first", "Reading food needs an endpoint, a key and a model.", "Open AI Settings", pages::openAi)
        photoError?.let { ErrorNote(it) }
        failure?.let { ErrorNote(it) }
    }
    Surface(
        Modifier.fillMaxWidth().padding(12.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHighest,
    ) {
        Column(Modifier.padding(8.dp)) {
            if (photos.isNotEmpty()) PhotoRow(model, photos, if (tight) 56.dp else 84.dp, Modifier.padding(6.dp), onRemove = model::removePhoto)
            TextField(
                value = note,
                onValueChange = model::setNote,
                modifier = Modifier.fillMaxWidth().heightIn(max = 168.dp),
                placeholder = { Text(if (photos.isEmpty()) "2 boiled eggs and a banana" else "Add a note, like \"ate half of it\"") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                colors = plainField(Color.Transparent),
            )
            Row(Modifier.padding(start = 4.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                val room = photos.size < MAX_PHOTOS
                IconButton(pages::openCamera, enabled = room) { AppIcon(R.drawable.ic_photo_camera, "Take photo") }
                IconButton({ gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, enabled = room) {
                    AppIcon(R.drawable.ic_image, "Choose photos")
                }
                IconButton({ weighing = true }) { AppIcon(R.drawable.ic_weight, "Enter weight") }
                Spacer(Modifier.weight(1f))
                PrimaryButton(
                    if (failure != null) "Try again" else if (date == today) "Add to today" else "Add to ${shortDate(date)}",
                    model::analyze, enabled = ai.isReady && (photos.isNotEmpty() || note.isNotBlank()), compact = true,
                )
            }
        }
    }
    if (weighing) WeightSheet(model, data, date, today) { weighing = false }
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
        CircularProgressIndicator(Modifier.padding(top = 16.dp).size(32.dp), color = dietColors.line, trackColor = dietColors.track, strokeWidth = 3.dp)
        Text(if (photos.isNotEmpty()) "Reading ${plural(photos.size, "photo")}" else "Reading your note", style = MaterialTheme.typography.titleLarge)
        Muted("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}. You can leave this screen.")
    }
    SoftButton("Cancel", model::cancelAnalysis, Modifier.align(Alignment.CenterHorizontally).padding(bottom = 20.dp))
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
                if (logged.isNew) Tag("New in your foods", null)
                else if (logged.changes.isNotEmpty()) Surface(shape = MaterialTheme.shapes.small, color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Text(
                        "Updated from the label: " + logged.changes.joinToString(", ") { "${it.label.lowercase()} ${it.from} to ${it.to}" },
                        Modifier.padding(12.dp, 8.dp), style = MaterialTheme.typography.titleSmall,
                    )
                }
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
