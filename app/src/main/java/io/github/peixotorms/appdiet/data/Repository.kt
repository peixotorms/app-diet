package io.github.peixotorms.appdiet.data

import io.github.peixotorms.appdiet.ai.AiSettings
import io.github.peixotorms.appdiet.ai.Change
import io.github.peixotorms.appdiet.ai.FoodReply
import io.github.peixotorms.appdiet.ai.Skipped
import io.github.peixotorms.appdiet.ai.findExisting
import io.github.peixotorms.appdiet.ai.merge
import io.github.peixotorms.appdiet.domain.AppData
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** What happened to one food of an AI answer. [piece] is the weight of one piece, when it was not saved before. */
data class Logged(
    val entryId: Long, val isNew: Boolean, val changes: List<Change>, val piece: Double?, val unit: String, val amount: Double, val amountNote: String,
)

/** A body weight from the note, and what that day said [before]. */
data class LoggedWeight(val date: LocalDate, val before: Double?)

data class LogResult(val date: LocalDate, val logged: List<Logged>, val weights: List<LoggedWeight>, val skipped: List<Skipped>)

/** The database, plus its current content in memory. Each write reloads that content. */
class Repository(private val db: Database) {
    private val lock = Mutex()
    private val _data = MutableStateFlow<AppData?>(null)
    val data: StateFlow<AppData?> = _data.asStateFlow()
    private val _ai = MutableStateFlow(AiSettings())
    val ai: StateFlow<AiSettings> = _ai.asStateFlow()

    suspend fun load() = write { _ai.value = aiSettings() }

    suspend fun <T> write(block: Database.() -> T): T = withContext(Dispatchers.IO) {
        lock.withLock { db.block().also { _data.value = db.load() } }
    }

    suspend fun saveAiSettings(settings: AiSettings) = withContext(Dispatchers.IO) {
        lock.withLock {
            db.saveAiSettings(settings)
            _ai.value = settings
        }
    }

    suspend fun restore(backup: Backup, overwrite: Boolean): Restored =
        write { restore(backup, overwrite).also { _ai.value = aiSettings() } }

    /** Saves new foods, updates known ones, and adds everything to the diary, all or nothing. */
    suspend fun log(reply: FoodReply, date: LocalDate): LogResult = write {
        transaction {
            val logged = reply.items.map { found ->
                // Read again for each item: two items of one answer can be the same new product.
                val saved = findExisting(found, foods())
                val merge = saved?.let { merge(it, found.food) }
                val food = merge?.food ?: found.food
                val stored = food.copy(id = saveFood(food))
                Logged(
                    entryId = saveEntry(newEntry(stored, date, found.amount)),
                    isNew = saved == null,
                    changes = merge?.changes.orEmpty(),
                    piece = stored.piece.takeIf { it != saved?.piece },
                    unit = stored.unit,
                    amount = found.amount,
                    amountNote = found.amountNote,
                )
            }
            val before = weights().associate { it.date to it.kg }
            reply.weights.forEach(::saveWeight)
            LogResult(date, logged, reply.weights.map { LoggedWeight(it.date, before[it.date]) }, reply.skipped)
        }
    }
}
