package io.github.peixotorms.appdiet

import android.content.Intent
import android.graphics.Bitmap
import io.github.peixotorms.appdiet.ai.AiException
import io.github.peixotorms.appdiet.ai.PorkCheck
import io.github.peixotorms.appdiet.ai.askAi
import io.github.peixotorms.appdiet.ai.foodInstructions
import io.github.peixotorms.appdiet.ai.foodRequest
import io.github.peixotorms.appdiet.ai.parseFoodReply
import io.github.peixotorms.appdiet.ai.parsePorkReply
import io.github.peixotorms.appdiet.ai.porkInstructions
import io.github.peixotorms.appdiet.ai.porkRequest
import io.github.peixotorms.appdiet.data.LogResult
import java.time.LocalDate
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Analysis {
    data object Idle : Analysis
    data class Running(val since: Long, val pork: Boolean) : Analysis
    data class Failed(val message: String) : Analysis
    data class Done(val result: LogResult) : Analysis

    /** A pork check. [photo] is a small copy of the first photo, as the photos themselves are deleted. */
    data class Checked(val items: List<PorkCheck>, val photo: Bitmap?) : Analysis
}

/** Sends the photos and the note to the AI, to log the food and weights that come back or to check for pork. One at a time. */
class FoodAnalyzer(private val app: App) {
    private val _state = MutableStateFlow<Analysis>(Analysis.Idle)
    val state: StateFlow<Analysis> = _state.asStateFlow()
    private var job: Job? = null

    fun log(note: String, date: LocalDate) = start(pork = false) { Analysis.Done(logFood(note, date)) }

    /** Nothing is logged. */
    fun checkPork(note: String) = start(pork = true) { findPork(note) }

    private fun start(pork: Boolean, read: suspend () -> Analysis) {
        if (_state.value is Analysis.Running) return
        _state.value = Analysis.Running(System.currentTimeMillis(), pork)
        job = app.scope.launch {
            _state.value = try {
                withContext(Dispatchers.IO) { read() }
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                Analysis.Failed(e.message.orEmpty())
            } catch (e: Exception) {
                Analysis.Failed("Something went wrong: ${e.message ?: e.javaClass.simpleName}")
            }
        }
        // Keeps Android from freezing the app while the phone is in a pocket.
        app.startService(Intent(app, AnalysisService::class.java))
    }

    private suspend fun findPork(note: String): Analysis {
        val photos = app.photos.list()
        val answer = askAi(app.repository.ai.value, porkInstructions, porkRequest(note, photos.size), photos.map(app.photos::dataUrl))
        val items = parsePorkReply(answer).ifEmpty { throw AiException("The AI found no food to check. Add a clearer photo, or write its name in the note.") }
        val photo = photos.firstOrNull()?.let { runCatching { app.photos.thumbnail(it) }.getOrNull() }
        app.photos.clear()
        return Analysis.Checked(items, photo)
    }

    private suspend fun logFood(note: String, date: LocalDate): LogResult {
        val data = checkNotNull(app.repository.data.value)
        val today = LocalDate.now()
        val photos = app.photos.list()
        val answer = askAi(
            settings = app.repository.ai.value,
            instructions = foodInstructions,
            text = foodRequest(data, note, photos.size, date, today),
            images = photos.map(app.photos::dataUrl),
        )
        val reply = parseFoodReply(answer, date, today, data.foodsById)
        if (reply.items.isEmpty() && reply.weights.isEmpty()) {
            val why = reply.skipped.joinToString("\n") { listOf(it.what, it.why).filter(String::isNotEmpty).joinToString(": ") }
            throw AiException(why.ifEmpty { "The AI found no food it could log. Add a clearer photo, or describe it in the note." })
        }
        return app.repository.log(reply, date).also { app.photos.clear() }
    }

    fun cancel() {
        job?.cancel()
        _state.value = Analysis.Idle
    }

    /** Forgets a finished or failed analysis. */
    fun reset() {
        if (_state.value !is Analysis.Running) _state.value = Analysis.Idle
    }
}
