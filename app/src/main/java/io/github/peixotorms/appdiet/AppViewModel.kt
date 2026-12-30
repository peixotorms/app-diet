package io.github.peixotorms.appdiet

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import io.github.peixotorms.appdiet.ai.AiException
import io.github.peixotorms.appdiet.ai.AiSettings
import io.github.peixotorms.appdiet.ai.adviceInstructions
import io.github.peixotorms.appdiet.ai.adviceRequest
import io.github.peixotorms.appdiet.ai.askAi
import io.github.peixotorms.appdiet.ai.parseAdvice
import io.github.peixotorms.appdiet.data.Database
import io.github.peixotorms.appdiet.data.newEntry
import io.github.peixotorms.appdiet.domain.Entry
import io.github.peixotorms.appdiet.domain.Food
import io.github.peixotorms.appdiet.domain.Profile
import io.github.peixotorms.appdiet.domain.Targets
import io.github.peixotorms.appdiet.domain.Weight
import io.github.peixotorms.appdiet.domain.habitScore
import io.github.peixotorms.appdiet.domain.offenders
import java.io.File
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
    val photoError = MutableStateFlow<String?>(null)

    val advice = MutableStateFlow<Ask>(Ask.Idle)
    val connection = MutableStateFlow<Ask>(Ask.Idle)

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
                if (it is Analysis.Done) {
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

    private fun clearDraft() {
        saved["note"] = ""
        saved["day"] = null
        photos.value = emptyList()
    }

    fun captureUri(): Uri = app.photos.captureUri()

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

    fun analyze() = app.analyzer.start(note.value, draftDay.value?.let(LocalDate::ofEpochDay) ?: LocalDate.now())

    fun cancelAnalysis() = app.analyzer.cancel()

    fun resetAnalysis() = app.analyzer.reset()

    // Diary

    fun addEntry(food: Food, date: LocalDate, amount: Double) = write { saveEntry(newEntry(food, date, amount)) }

    /** Moves the entry to another day or changes its amount. */
    fun changeEntry(entry: Entry, date: LocalDate, amount: Double) =
        write { saveEntry(entry.copy(date = date, amount = amount, nutrients = entry.nutrients * (amount / entry.amount))) }

    fun deleteEntry(id: Long) = write { deleteEntry(id) }

    fun saveWeight(weight: Weight) = write { saveWeight(weight) }

    fun deleteWeight(date: LocalDate) = write { deleteWeight(date) }

    // Foods

    fun saveFood(food: Food, correctDiary: Boolean = false) = write {
        val id = saveFood(food)
        if (correctDiary) correctEntries(food.copy(id = id))
    }

    fun deleteFood(id: Long) = write { deleteFood(id) }

    // Profile and settings

    fun saveProfile(profile: Profile) = write { saveProfile(profile) }

    fun saveTargets(targets: Targets) = write { saveTargets(targets) }

    fun saveAiSettings(settings: AiSettings) {
        connection.value = Ask.Idle
        app.scope.launch { repository.saveAiSettings(settings) }
    }

    /** Asks about a small picture, because a model that cannot see is no use here. */
    fun testConnection(settings: AiSettings) = ask(connection) {
        val answer = askAi(settings, "Answer with one word.", "Which color is this picture?", listOf(RED_SQUARE))
        if (answer.contains("red", ignoreCase = true)) "It works, and the model can see photos."
        else throw AiException("The model answered, but it does not seem to see photos. It said: ${answer.trim().take(120)}")
    }

    fun askForAdvice() = ask(advice) {
        val today = LocalDate.now()
        val data = checkNotNull(data.value)
        val from = today.minusDays(29)
        val score = data.habitScore(from, today) ?: throw AiException("Log some food first.")
        val answer = askAi(ai.value, adviceInstructions, adviceRequest(data, score, data.offenders(from, today), today))
        repository.write { saveAdvice(parseAdvice(answer, today)) }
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

    private fun write(block: Database.() -> Unit) {
        app.scope.launch { repository.write(block) }
    }
}

/** 64 x 64 pixels of red. */
private const val RED_SQUARE =
    "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAEAAAABACAIAAAAlC+aJAAAAT0lEQVR42u3PQQkAAAgEsItw/dMZxQi+hcEKLNO+FgEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQGBywLQTQDx3uY1cQAAAABJRU5ErkJggg=="
