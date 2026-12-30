package io.github.peixotorms.appdiet.ui

import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.peixotorms.appdiet.AppViewModel
import io.github.peixotorms.appdiet.Ask
import io.github.peixotorms.appdiet.Look
import io.github.peixotorms.appdiet.R
import io.github.peixotorms.appdiet.ai.AiSettings
import io.github.peixotorms.appdiet.ai.ApiFormat
import io.github.peixotorms.appdiet.changeLook
import io.github.peixotorms.appdiet.look

@Composable
fun AiPage(model: AppViewModel, pages: Pages) {
    val saved by model.ai.collectAsStateWithLifecycle()
    val connection by model.connection.collectAsStateWithLifecycle()
    // Not saveable: an API key does not belong in the state Android writes to disk.
    var draft by remember(saved) { mutableStateOf(saved) }
    var showKey by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().imePadding()) {
        PageBar("AI Settings", pages::back)
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = edge),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Muted("Any server that speaks the OpenAI format works. The model must be able to see images.")
            val address = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false)
            Field(
                "Endpoint", draft.endpoint, { draft = draft.copy(endpoint = it) }, options = address,
                hint = if (draft.endpoint.isBlank()) null
                else "Sends to ${draft.url}" + if (draft.url.startsWith("http://")) ". Not encrypted, use only on your own network." else "",
            )
            Segmented(ApiFormat.entries, draft.format, ApiFormat::label, { draft = draft.copy(format = it) })
            Field(
                "API key", draft.apiKey, { draft = draft.copy(apiKey = it) },
                hint = "Encrypted on this phone and sent only to your endpoint.",
                options = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                transformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                trailing = {
                    IconButton({ showKey = !showKey }) {
                        AppIcon(if (showKey) R.drawable.ic_visibility_off else R.drawable.ic_visibility, if (showKey) "Hide key" else "Show key")
                    }
                },
            )
            Field("Model name", draft.model, { draft = draft.copy(model = it) }, options = address)
            SectionTitle("Reasoning effort", Modifier.padding(top = 12.dp))
            Pills(AiSettings.EFFORTS, draft.effort, { it.ifEmpty { "Not sent" }.replaceFirstChar(Char::uppercase) }, { draft = draft.copy(effort = it) }, wrap = true)
            Muted("More effort reads labels more carefully but takes longer. Choose \"Not sent\" for models without this setting.", Modifier.padding(bottom = 8.dp))
        }
        Column(Modifier.padding(start = edge, end = edge, top = 14.dp)) {
            when (val state = connection) {
                is Ask.Done -> Text(state.message, style = MaterialTheme.typography.titleSmall, color = dietColors.goodText)
                is Ask.Failed -> ErrorNote(state.message)
                else -> Unit
            }
        }
        Row(Modifier.navigationBarsPadding().padding(horizontal = edge, vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val testing = connection is Ask.Running
            SoftButton(if (testing) "Testing" else "Test", { model.testConnection(draft) }, Modifier.weight(1f), enabled = draft.isReady && !testing, busy = testing)
            PrimaryButton("Save", { model.saveAiSettings(draft, pages::back) }, Modifier.weight(1f), enabled = draft != saved)
        }
    }
}

/** Choices about the app itself. They apply at once, so there is nothing to save. */
@Composable
fun AppPage(pages: Pages) {
    val activity = LocalActivity.current ?: return
    var look by remember { mutableStateOf(activity.look) }
    Column(Modifier.fillMaxSize()) {
        PageBar("App Settings", pages::back)
        Column(Modifier.padding(horizontal = edge), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("Light or dark mode")
            Segmented(Look.entries, look, Look::label, { look = it; activity.changeLook(it) }, Modifier.fillMaxWidth())
            Muted("Automatic follows your phone.")
        }
    }
}
