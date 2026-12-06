package me.isis.klip.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
fun ConfigFileSelectionScreen(
    padding: PaddingValues,
    canGoBack: Boolean,
    importing: Boolean,
    error: String?,
    onBack: () -> Unit,
    onFileSelected: (Uri) -> Unit,
) {
    BackHandler(enabled = canGoBack, onBack = onBack)
    val picker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            uri?.let(onFileSelected)
        }
    Column(
        modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = "Select a configuration file",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(12.dp))
        Text(
            text =
                """
                Choose a JSON file containing hex-encoded keys.
                You can generate this by converting your client TOML configuration to JSON.
                """
                    .trimIndent(),
            textAlign = TextAlign.Center,
        )
        error?.let { message ->
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                message,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        Spacer(modifier = Modifier.height(24.dp))
        Button(
            // should we allow more mimes? well.. why are you naming your JSONs not .json anyway
            onClick = { picker.launch(arrayOf("application/json")) },
            enabled = !importing,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(if (importing) "Loading..." else "Choose file")
        }
        if (canGoBack) {
            Spacer(modifier = Modifier.height(8.dp))
            Button(
                onClick = onBack,
                enabled = !importing,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Cancel")
            }
        }
    }
}
