package io.github.peixotorms.appdiet.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.peixotorms.appdiet.AppViewModel
import io.github.peixotorms.appdiet.data.Backup
import io.github.peixotorms.appdiet.domain.AppData
import java.time.LocalDate

/** Saves everything to a JSON file, and brings such a file back in. */
@Composable
fun DataPage(model: AppViewModel, data: AppData, pages: Pages) {
    val ai by model.ai.collectAsStateWithLifecycle()
    val backup by model.backup.collectAsStateWithLifecycle()
    var withKey by rememberSaveable { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { file -> file?.let { model.exportBackup(it, withKey) } }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { file -> file?.let(model::openBackup) }

    Column(Modifier.fillMaxSize()) {
        PageBar("My Data", pages::back)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).navigationBarsPadding().padding(start = edge, end = edge, bottom = 28.dp)) {
            Panel {
                Muted("On this phone")
                Contents(data.entriesByDay.size, data.foods.size, data.loggedWeights.size)
            }

            SectionTitle("Export", Modifier.padding(top = 32.dp))
            Muted("Saves everything in one JSON file: days, foods, weights, profile, target and AI settings. Keep it somewhere safe, or use it to move to another phone.", Modifier.padding(top = 4.dp))
            if (ai.apiKey.isNotEmpty()) Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Text("Include the API key", style = MaterialTheme.typography.titleMedium)
                    Muted("It is readable in the file. Without it, type the key again on the other phone.")
                }
                Switch(withKey, { withKey = it })
            }
            PrimaryButton("Export", { export.launch("diet-backup-${LocalDate.now()}.json") }, Modifier.fillMaxWidth().padding(top = 16.dp))

            SectionTitle("Import", Modifier.padding(top = 36.dp))
            Muted("Reads an exported file. It is checked first, and then you choose to merge it or to overwrite this phone.", Modifier.padding(top = 4.dp))
            // Some file apps do not know .json, so every file can be picked. A wrong one is refused.
            SoftButton("Choose a file", { import.launch(arrayOf("*/*")) }, Modifier.fillMaxWidth().padding(top = 16.dp))
        }
    }
    backup?.let { RestoreSheet(it, hasData = data.entries.isNotEmpty() || data.foods.isNotEmpty() || data.loggedWeights.isNotEmpty(), model) }
}

@Composable
private fun Contents(days: Int, foods: Int, weights: Int) = Column(Modifier.padding(top = 2.dp)) {
    Fact("Days with food", whole(days.toDouble()))
    Fact("Foods", whole(foods.toDouble()))
    Fact("Weights", whole(weights.toDouble()))
}

@Composable
private fun RestoreSheet(backup: Backup, hasData: Boolean, model: AppViewModel) {
    var confirming by remember { mutableStateOf(false) }
    fun close() {
        model.backup.value = null
    }
    Sheet("Restore this backup?", ::close) {
        Muted("Made on ${longDate(backup.date)}")
        Panel(Modifier.padding(top = 16.dp), MaterialTheme.colorScheme.surfaceContainerHighest) {
            Contents(backup.days, backup.foods.size, backup.weights.size)
            val others = listOfNotNull("profile".takeIf { backup.profile != null }, "target".takeIf { backup.targets != null }, "AI settings".takeIf { backup.ai != null })
            if (others.isNotEmpty()) Muted("Also has: ${others.joinToString(", ")}", Modifier.padding(top = 4.dp))
        }
        PrimaryButton("Merge", { model.restoreBackup(backup, overwrite = false) }, Modifier.fillMaxWidth().padding(top = 24.dp))
        Muted("Keeps everything on this phone and adds only what is missing. Days that already have food stay as they are.", Modifier.padding(top = 8.dp))
        SoftButton("Overwrite", { if (hasData) confirming = true else model.restoreBackup(backup, overwrite = true) }, Modifier.fillMaxWidth().padding(top = 20.dp))
        Muted("Deletes everything on this phone, then puts the backup in its place.", Modifier.padding(top = 8.dp))
    }
    if (confirming) ConfirmDialog(
        "Overwrite this phone?", "All days, foods and weights on this phone are deleted and replaced by the backup. This cannot be undone.", "Overwrite",
        onDismiss = { confirming = false },
    ) { model.restoreBackup(backup, overwrite = true) }
}
