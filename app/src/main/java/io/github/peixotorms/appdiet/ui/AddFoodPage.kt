package io.github.peixotorms.appdiet.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.input.KeyboardCapitalization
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

@Composable
fun AddFoodPage(model: AppViewModel, data: AppData, today: LocalDate, pages: Pages, openSettings: () -> Unit) {
    val analysis by model.analysis.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxSize().imePadding()) {
        when (val state = analysis) {
            is Analysis.Done -> Added(model, data, state.result, today, pages)
            else -> Draft(model, state, today, pages, openSettings)
        }
    }
}

@Composable
private fun ColumnScope.Draft(model: AppViewModel, analysis: Analysis, today: LocalDate, pages: Pages, openSettings: () -> Unit) {
    val note by model.note.collectAsStateWithLifecycle()
    val draftDay by model.draftDay.collectAsStateWithLifecycle()
    val photos by model.photos.collectAsStateWithLifecycle()
    val photoError by model.photoError.collectAsStateWithLifecycle()
    val ai by model.ai.collectAsStateWithLifecycle()
    val date = draftDay?.let(LocalDate::ofEpochDay) ?: today
    val running = analysis is Analysis.Running

    PageBar("Add food", pages::back)
    Column(
        Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (running) {
            Reading(analysis as Analysis.Running, photos.size, note, model::cancelAnalysis)
            return@Column
        }
        DayChoice(date, today) { model.setDraftDate(it.takeIf { day -> day != today }) }
        PhotoPicker(model, photos)
        photoError?.let { ErrorNote(it) }
        OutlinedTextField(
            value = note,
            onValueChange = model::setNote,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(if (photos.isEmpty()) "What did you eat?" else "Note about the photos (optional)") },
            placeholder = { Text(if (photos.isEmpty()) "2 boiled eggs and a banana" else "Ate half the pack, and two of the yoghurts") },
            minLines = 4,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        )
        Muted("Works for packaged products and for plain foods such as chicken, rice or fruit. Photos are deleted as soon as they are read.")
        if (analysis is Analysis.Failed) ErrorNote(analysis.message)
        if (!ai.isReady) EmptyNote("Connect your AI first", "Reading food needs an endpoint, a key and a model.", "Open settings", openSettings)
    }
    if (!running) {
        Button(
            model::analyze,
            Modifier.fillMaxWidth().navigationBarsPadding().padding(16.dp).height(52.dp),
            enabled = ai.isReady && (photos.isNotEmpty() || note.isNotBlank()),
            shape = MaterialTheme.shapes.medium,
        ) { Text(if (analysis is Analysis.Failed) "Try again" else if (date == today) "Add to today" else "Add to ${shortDate(date)}") }
    }
}

@Composable
private fun DayChoice(date: LocalDate, today: LocalDate, onChange: (LocalDate) -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val yesterday = today.minusDays(1)
    // The last chip opens the calendar, and shows the date once one is chosen.
    val other = if (date == today || date == yesterday) null else date
    val options = listOf(today, yesterday, other)
    Chips(options, date.takeIf { it != other } ?: other, { day ->
        when (day) {
            today -> "Today"
            yesterday -> "Yesterday"
            null -> "Another day"
            else -> longDate(day)
        }
    }, { day -> if (day == null || day == other) choosing = true else onChange(day) })
    if (choosing) DateDialog(date, today, { choosing = false }) { onChange(it); choosing = false }
}

@Composable
private fun PhotoPicker(model: AppViewModel, photos: List<File>) {
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken -> if (taken) model.addCapture() }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(MAX_PHOTOS)) { uris ->
        if (uris.isNotEmpty()) model.addPhotos(uris.take(MAX_PHOTOS - photos.size))
    }
    var noCamera by remember { mutableStateOf(false) }
    val room = photos.size < MAX_PHOTOS
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val shape = MaterialTheme.shapes.medium
        OutlinedButton(
            { noCamera = runCatching { camera.launch(model.captureUri()) }.isFailure },
            Modifier.weight(1f).height(64.dp), enabled = room, shape = shape,
        ) {
            AppIcon(R.drawable.ic_photo_camera, null)
            Text("Take photo", Modifier.padding(start = 8.dp))
        }
        OutlinedButton(
            { gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
            Modifier.weight(1f).height(64.dp), enabled = room, shape = shape,
        ) {
            AppIcon(R.drawable.ic_add_photo_alternate, null)
            Text("Gallery", Modifier.padding(start = 8.dp))
        }
    }
    if (noCamera) ErrorNote("No camera app was found on this phone.")
    if (photos.isEmpty()) return
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        photos.forEachIndexed { i, file ->
            Box(Modifier.size(112.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surfaceVariant)) {
                val image by produceState<ImageBitmap?>(null, file) { value = model.thumbnail(file)?.asImageBitmap() }
                image?.let { Image(it, "Photo ${i + 1}", Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                Surface(
                    onClick = { model.removePhoto(file) },
                    modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(32.dp),
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.inverseSurface,
                ) { AppIcon(R.drawable.ic_close, "Remove photo ${i + 1}", Modifier.padding(6.dp)) }
            }
        }
    }
}

@Composable
private fun Reading(state: Analysis.Running, photoCount: Int, note: String, onCancel: () -> Unit) = Panel {
    var seconds by remember { mutableStateOf(0L) }
    LaunchedEffect(state.since) {
        while (true) {
            seconds = (System.currentTimeMillis() - state.since) / 1000
            delay(500)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(28.dp), strokeWidth = 3.dp)
        Column(Modifier.weight(1f)) {
            Text(if (photoCount > 0) "Reading ${plural(photoCount, "photo")}" else "Reading your note", style = MaterialTheme.typography.titleMedium)
            Muted("${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}. You can leave this screen.")
        }
        TextButton(onCancel) { Text("Cancel") }
    }
    if (note.isNotBlank()) Muted(note, Modifier.padding(top = 12.dp))
}

@Composable
private fun ColumnScope.Added(model: AppViewModel, data: AppData, result: LogResult, today: LocalDate, pages: Pages) {
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    fun close() {
        model.resetAnalysis()
        pages.back()
    }
    PageBar("Added to ${if (result.date == today) "today" else shortDate(result.date)}", ::close)
    Column(
        Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        val entries = result.logged.mapNotNull { logged -> data.entries.find { it.id == logged.entryId }?.let { logged to it } }
        if (entries.isEmpty()) Panel { Muted("Everything from this answer was removed.") }
        entries.forEach { (logged, entry) ->
            Panel(padding = 0.dp) {
                ListRow(
                    entry.name,
                    listOf(entry.brand, amountText(entry.amount, entry.unit) + if (logged.amountNote.isEmpty()) "" else " (${logged.amountNote})")
                        .filter(String::isNotEmpty).joinToString(", "),
                    "${whole(entry.nutrients.kcal)} kcal",
                    onClick = { editing = entry.id },
                ) { GradeBadge(entry.grade) }
                val food = entry.foodId?.let { data.foodsById[it] }
                Column(Modifier.padding(start = 60.dp, end = 16.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val n = entry.nutrients
                    Muted("${grams(n.protein)} g protein, ${grams(n.carbs)} g carbs, ${grams(n.fat)} g fat")
                    food?.reason?.takeIf(String::isNotEmpty)?.let { Muted(it) }
                    when {
                        logged.isNew -> Text("New in your foods", style = MaterialTheme.typography.titleSmall)
                        logged.changes.isNotEmpty() -> Text(
                            "Updated from the label: " + logged.changes.joinToString(", ") { "${it.label.lowercase()} ${it.from} to ${it.to}" },
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                }
            }
        }
        if (result.skipped.isNotEmpty()) Panel {
            Text("Not added", style = MaterialTheme.typography.titleMedium)
            result.skipped.forEach { s -> Muted(listOf(s.what, s.why).filter(String::isNotEmpty).joinToString(": "), Modifier.padding(top = 4.dp)) }
        }
        if (entries.isNotEmpty()) Muted("Tap a food to correct the amount or remove it.")
    }
    Row(Modifier.navigationBarsPadding().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        val shape = MaterialTheme.shapes.medium
        OutlinedButton(model::resetAnalysis, Modifier.weight(1f).height(52.dp), shape = shape) { Text("Add more") }
        Button(::close, Modifier.weight(1f).height(52.dp), shape = shape) { Text("Done") }
    }
    data.entries.find { it.id == editing }?.let { EntryDialog(model, it, today) { editing = null } }
}
