package io.github.peixotorms.appdiet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.peixotorms.appdiet.AppViewModel
import io.github.peixotorms.appdiet.Ask
import io.github.peixotorms.appdiet.BuildConfig
import io.github.peixotorms.appdiet.R
import io.github.peixotorms.appdiet.ai.AiSettings
import io.github.peixotorms.appdiet.ai.ApiFormat

@Composable
fun SettingsScreen(model: AppViewModel) {
    val saved by model.ai.collectAsStateWithLifecycle()
    val connection by model.connection.collectAsStateWithLifecycle()
    // Not saveable: an API key does not belong in the state Android writes to disk.
    var draft by remember(saved) { mutableStateOf(saved) }
    var showKey by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().imePadding()) {
        ScreenTitle("Settings")
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Muted("Any server that speaks the OpenAI format works. The model must be able to see images.")
            val address = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false)
            OutlinedTextField(
                draft.endpoint, { draft = draft.copy(endpoint = it) }, Modifier.fillMaxWidth(), label = { Text("Endpoint") }, singleLine = true,
                supportingText = {
                    if (draft.endpoint.isNotBlank()) {
                        Text("Sends to ${draft.url}" + if (draft.url.startsWith("http://")) ". Not encrypted, use only on your own network." else "")
                    }
                },
                keyboardOptions = address,
            )
            Text("Format", style = MaterialTheme.typography.titleSmall)
            Chips(ApiFormat.entries, draft.format, ApiFormat::label, { draft = draft.copy(format = it) })
            OutlinedTextField(
                draft.apiKey, { draft = draft.copy(apiKey = it) }, Modifier.fillMaxWidth(), label = { Text("API key") }, singleLine = true,
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
                supportingText = { Text("Encrypted on this phone and sent only to your endpoint.") },
                trailingIcon = {
                    IconButton({ showKey = !showKey }) {
                        AppIcon(if (showKey) R.drawable.ic_visibility_off else R.drawable.ic_visibility, if (showKey) "Hide key" else "Show key")
                    }
                },
            )
            OutlinedTextField(
                draft.model, { draft = draft.copy(model = it) }, Modifier.fillMaxWidth(), label = { Text("Model name") }, singleLine = true,
                keyboardOptions = address,
            )
            Text("Reasoning effort", style = MaterialTheme.typography.titleSmall)
            Chips(AiSettings.EFFORTS, draft.effort, { it.ifEmpty { "Not sent" }.replaceFirstChar(Char::uppercase) }, { draft = draft.copy(effort = it) })
            Muted("More effort reads labels more carefully but takes longer. Choose \"Not sent\" for models without this setting.")

            when (val state = connection) {
                is Ask.Done -> Text(state.message, style = MaterialTheme.typography.titleSmall, color = dietColors.good)
                is Ask.Failed -> ErrorNote(state.message)
                else -> Unit
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                val testing = connection is Ask.Running
                val shape = MaterialTheme.shapes.medium
                OutlinedButton({ model.testConnection(draft) }, Modifier.weight(1f).height(52.dp), enabled = draft.isReady && !testing, shape = shape) {
                    if (testing) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp) else Text("Test")
                }
                Button({ model.saveAiSettings(draft) }, Modifier.weight(1f).height(52.dp), enabled = draft != saved, shape = shape) {
                    Text(if (draft == saved && saved.isReady) "Saved" else "Save")
                }
            }
            Muted("Version ${BuildConfig.VERSION_NAME}", Modifier.padding(top = 12.dp))
        }
    }
}
