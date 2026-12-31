package io.github.peixotorms.appdiet

import android.app.Application
import android.database.sqlite.SQLiteFullException
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import io.github.peixotorms.appdiet.ai.AiException
import io.github.peixotorms.appdiet.ai.AiSettings
import io.github.peixotorms.appdiet.ai.askAi
import io.github.peixotorms.appdiet.ai.explainInstructions
import io.github.peixotorms.appdiet.ai.explainRequest
import io.github.peixotorms.appdiet.ai.parseExplanation
import io.github.peixotorms.appdiet.ai.parseReport
import io.github.peixotorms.appdiet.ai.reportInstructions
import io.github.peixotorms.appdiet.ai.reportRequest
import io.github.peixotorms.appdiet.data.Backup
import io.github.peixotorms.appdiet.data.BackupException
import io.github.peixotorms.appdiet.data.Database
import io.github.peixotorms.appdiet.data.Restored
import io.github.peixotorms.appdiet.data.backupOf
import io.github.peixotorms.appdiet.data.newEntry
import io.github.peixotorms.appdiet.data.parseBackup
import io.github.peixotorms.appdiet.data.toJson
import io.github.peixotorms.appdiet.domain.Entry
import io.github.peixotorms.appdiet.domain.Food
import io.github.peixotorms.appdiet.domain.Profile
import io.github.peixotorms.appdiet.domain.Targets
import io.github.peixotorms.appdiet.domain.Weight
import io.github.peixotorms.appdiet.domain.reportBasis
import io.github.peixotorms.appdiet.ui.plural
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** A question to the AI other than reading food. */
sealed interface Ask {
    data object Idle : Ask
    data object Running : Ask
    data class Done(val message: String) : Ask
    data class Failed(val message: String) : Ask
}

/** A short message after something was saved, or could not be. Not a data class: the same words can come twice. */
class Notice(val text: String, val isError: Boolean = false)

class AppViewModel(application: Application, private val saved: SavedStateHandle) : AndroidViewModel(application) {
    private val app = application as App
    private val repository = app.repository

    val data = repository.data
    val ai = repository.ai
    val analysis = app.analyzer.state

    // The food being added. The note and date survive Android closing the app behind the camera.
    val note: StateFlow<String> = saved.getStateFlow("note", "")
    /** Null means today, whenever "Add" is pressed. */
    val draftDay: StateFlow<Long?> = saved.getStateFlow("day", null)
    val photos = MutableStateFlow<List<File>>(emptyList())
    /** The draft is for a pork check, not for the diary. */
    val pork: StateFlow<Boolean> = saved.getStateFlow("pork", false)
    val photoError = MutableStateFlow<String?>(null)

    val report = MutableStateFlow<Ask>(Ask.Idle)
    private val explanations = mutableMapOf<Long, MutableStateFlow<Ask>>()
    val connection = MutableStateFlow<Ask>(Ask.Idle)
    val notice = MutableStateFlow<Notice?>(null)

    /** A backup that was read and is fine, waiting for the user to choose what to do with it. */
    val backup = MutableStateFlow<Backup?>(null)

    init {
        // Nothing saved means a fresh start, so photos still here are left over from a draft that was given up.
        val fresh = saved.get<Boolean>("started") == null
        saved["started"] = true
        viewModelScope.launch(Dispatchers.IO) {
            if (fresh && analysis.value is Analysis.Idle) app.photos.clear()
            photos.value = app.photos.list()
        }
        viewModelScope.launch {
            analysis.collect {
                if (it is Analysis.Done || it is Analysis.Checked) {
                    clearDraft()
                }
            }
        }
    }

    fun setNote(text: String) {
        saved["note"] = text
    }

    fun setDraftDate(date: LocalDate?) {
        saved["day"] = date?.toEpochDay()
    }

    /** The photos and the note stay, so that food can be checked first and added after. */
    fun setPork(on: Boolean) {
        saved["pork"] = on
        resetAnalysis()
    }

    private fun clearDraft() {
        saved["note"] = ""
        saved["day"] = null
        photos.value = emptyList()
    }

    /** Photos live in the cache, which Android or the user can empty at any time. */
    fun refreshPhotos() = changePhotos {}

    fun captureFile(): File = app.photos.captureFile()

    fun addCapture() = changePhotos { app.photos.addCapture() }

    fun addPhotos(uris: List<Uri>) = changePhotos { uris.forEach(app.photos::add) }

    fun removePhoto(file: File) = changePhotos { file.delete() }

    private fun changePhotos(block: () -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            photoError.value = try {
                block()
                null
            } catch (_: Exception) {
                "That photo could not be opened. Try another one."
            }
            photos.value = app.photos.list()
        }
    }

    suspend fun thumbnail(file: File) = withContext(Dispatchers.IO) { runCatching { app.photos.thumbnail(file) }.getOrNull() }

    fun analyze() =
        if (pork.value) app.analyzer.checkPork(note.value)
        else app.analyzer.log(note.value, draftDay.value?.let(LocalDate::ofEpochDay) ?: LocalDate.now())

    fun cancelAnalysis() = app.analyzer.cancel()

    fun resetAnalysis() = app.analyzer.reset()

    // Diary

    fun addEntry(food: Food, date: LocalDate, amount: Double) = write("Added to your day") { saveEntry(newEntry(food, date, amount)) }

    /** Moves the entry to another day or changes its amount. */
    fun changeEntry(entry: Entry, date: LocalDate, amount: Double) =
        write("Change saved") { saveEntry(entry.copy(date = date, amount = amount, nutrients = entry.nutrients * (amount / entry.amount))) }

    fun deleteEntry(id: Long) = write("Removed") { deleteEntry(id) }

    fun saveWeight(weight: Weight) = write("Weight saved") { saveWeight(weight) }

    fun deleteWeight(date: LocalDate) = write("Weight deleted") { deleteWeight(date) }

    // Foods

    /** Also corrects what was eaten of it when [correctDiary] is on. */
    fun saveFood(food: Food, correctDiary: Boolean, then: () -> Unit) = write("Food saved", then) {
        val id = saveFood(food)
        if (correctDiary) correctEntries(food.copy(id = id))
    }

    /** [rating] is 1, -1, or 0 for no opinion. */
    fun rateFood(food: Food, rating: Int) =
        write(if (rating > 0) "Added to favorites" else if (rating < 0) "Marked as less favorite" else "Rating removed") { saveFood(food.copy(rating = rating)) }

    fun deleteFood(id: Long) = write("Food deleted") { deleteFood(id) }

    // Profile and settings. [then] runs only when it was saved, so a page that fails to save stays open.

    fun saveProfile(profile: Profile, then: () -> Unit) = write("Profile saved", then) { saveProfile(profile) }

    fun saveTargets(targets: Targets, then: () -> Unit) = write("Target saved", then) { saveTargets(targets) }

    fun saveAiSettings(settings: AiSettings, then: () -> Unit) = save(then) {
        repository.saveAiSettings(settings)
        connection.value = Ask.Idle
        "AI settings saved"
    }

    // Backup

    fun exportBackup(file: Uri, withKey: Boolean) = save {
        val text = backupOf(checkNotNull(data.value), ai.value, withKey, LocalDate.now()).toJson()
        withContext(Dispatchers.IO) {
            try {
                checkNotNull(app.contentResolver.openOutputStream(file, "wt")).use { it.write(text.toByteArray()) }
            } catch (_: Exception) {
                throw BackupException("The backup could not be written there. Choose another place.")
            }
        }
        "Backup saved"
    }

    /** Only reads and checks the file. Nothing changes until [restoreBackup]. */
    fun openBackup(file: Uri) = save {
        backup.value = withContext(Dispatchers.IO) {
            val text = try {
                checkNotNull(app.contentResolver.openInputStream(file)).use(::readLimited)
            } catch (e: BackupException) {
                throw e
            } catch (_: Exception) {
                throw BackupException("This file could not be opened.")
            }
            parseBackup(text)
        }
        null
    }

    fun restoreBackup(backup: Backup, overwrite: Boolean) = save({ this.backup.value = null }) {
        val added = repository.restore(backup, overwrite)
        when {
            overwrite -> "Backup restored"
            added == Restored(0, 0, 0) -> "Nothing was missing"
            else -> "Added " + listOfNotNull(
                added.days.takeIf { it > 0 }?.let { plural(it, "day") },
                added.foods.takeIf { it > 0 }?.let { plural(it, "food") },
                added.weights.takeIf { it > 0 }?.let { plural(it, "weight") },
            ).joinToString(", ")
        }
    }

    /** Asks about a small picture, because a model that cannot see is no use here. */
    fun testConnection(settings: AiSettings) = ask(connection) {
        val answer = askAi(settings, "Answer with one word.", "Which color is this picture?", listOf(RED_SQUARE))
        if (answer.contains("red", ignoreCase = true)) "It works, and the model can see photos."
        else throw AiException("The model answered, but it does not seem to see photos. It said: ${answer.trim().take(120)}")
    }

    fun makeReport() = ask(report) {
        val data = checkNotNull(data.value)
        val basis = data.reportBasis(LocalDate.now()) ?: throw AiException("Nothing with a health score was eaten in the last 30 days. Log some food first.")
        val answer = askAi(ai.value, reportInstructions, reportRequest(data, basis))
        repository.write { saveReport(parseReport(answer, basis)) }
        ""
    }

    /** How explaining the ingredients of a food is going. */
    fun explanation(foodId: Long): StateFlow<Ask> = explanations.getOrPut(foodId) { MutableStateFlow(Ask.Idle) }

    /** Asks what the harmful ingredients of a food do to health. The answer is saved with the food. */
    fun explain(food: Food) = ask(explanations.getOrPut(food.id) { MutableStateFlow(Ask.Idle) }) {
        val answer = askAi(ai.value, explainInstructions, explainRequest(food, data.value?.usage?.get(food.id)?.typicalAmount))
        val concerns = parseExplanation(answer, food)
        repository.write {
            // It may have been changed or deleted while the AI was writing.
            foods().find { it.id == food.id }?.let { saveFood(it.copy(concerns = concerns)) }
        }
        ""
    }

    private fun ask(state: MutableStateFlow<Ask>, block: suspend () -> String) {
        if (state.value is Ask.Running) return
        state.value = Ask.Running
        app.scope.launch {
            state.value = try {
                Ask.Done(block())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Ask.Failed(e.message ?: "Something went wrong. Try again.")
            }
        }
    }

    private fun write(done: String, then: () -> Unit = {}, block: Database.() -> Unit) = save(then) {
        repository.write(block)
        done
    }

    /** Runs a change and says how it went, with the text [block] returns. */
    private fun save(then: () -> Unit = {}, block: suspend () -> String?) {
        app.scope.launch {
            notice.value = try {
                block().also { then() }?.let(::Notice)
            } catch (e: CancellationException) {
                throw e
            } catch (e: BackupException) {
                Notice(e.message.orEmpty(), isError = true)
            } catch (_: SQLiteFullException) {
                Notice("Not saved. The phone's storage is full.", isError = true)
            } catch (e: Exception) {
                Log.e("Diet", "Not saved", e)
                Notice("Not saved. Please try again.", isError = true)
            }
        }
    }
}

/** Decades of logging fit in this. */
private const val MAX_BACKUP_BYTES = 50_000_000

/** Stops early, so that a video picked by mistake does not fill the memory. */
private fun readLimited(input: InputStream): String {
    val bytes = ByteArrayOutputStream()
    val buffer = ByteArray(64 * 1024)
    while (true) {
        val count = input.read(buffer)
        if (count < 0) return bytes.toString("UTF-8")
        bytes.write(buffer, 0, count)
        if (bytes.size() > MAX_BACKUP_BYTES) throw BackupException("This file is too large to be a Diet backup.")
    }
}

/** 64 x 64 pixels of red. */
private const val RED_SQUARE =
    "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAEAAAABACAIAAAAlC+aJAAAAT0lEQVR42u3PQQkAAAgEsItw/dMZxQi+hcEKLNO+FgEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQGBywLQTQDx3uY1cQAAAABJRU5ErkJggg=="
