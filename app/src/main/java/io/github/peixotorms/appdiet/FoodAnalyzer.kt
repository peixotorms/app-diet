package io.github.peixotorms.appdiet

import android.content.Intent
import io.github.peixotorms.appdiet.ai.AiException
import io.github.peixotorms.appdiet.ai.askAi
import io.github.peixotorms.appdiet.ai.foodInstructions
import io.github.peixotorms.appdiet.ai.foodRequest
import io.github.peixotorms.appdiet.ai.parseFoodReply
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
    data class Running(val since: Long) : Analysis
    data class Failed(val message: String) : Analysis
    data class Done(val result: LogResult) : Analysis
}

/** Sends the photos and the note to the AI and logs the food and weights that come back. One at a time. */
class FoodAnalyzer(private val app: App) {
    private val _state = MutableStateFlow<Analysis>(Analysis.Idle)
    val state: StateFlow<Analysis> = _state.asStateFlow()
    private var job: Job? = null

    fun start(note: String, date: LocalDate) {
        if (_state.value is Analysis.Running) return
        _state.value = Analysis.Running(System.currentTimeMillis())
        job = app.scope.launch {
            _state.value = try {
                Analysis.Done(analyze(note, date))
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

    private suspend fun analyze(note: String, date: LocalDate): LogResult = withContext(Dispatchers.IO) {
        val data = checkNotNull(app.repository.data.value)
        val today = LocalDate.now()
        val photos = app.photos.list()
        val answer = askAi(
            settings = app.repository.ai.value,
            instructions = foodInstructions,
            text = foodRequest(data, note, photos.size, date, today),
            images = photos.map(app.photos::dataUrl),
        )
        val reply = parseFoodReply(answer, date, today)
        if (reply.items.isEmpty() && reply.weights.isEmpty()) {
            val why = reply.skipped.joinToString("\n") { listOf(it.what, it.why).filter(String::isNotEmpty).joinToString(": ") }
            throw AiException(why.ifEmpty { "The AI found no food it could log. Add a clearer photo, or describe it in the note." })
        }
        app.repository.log(reply, date).also { app.photos.clear() }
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
