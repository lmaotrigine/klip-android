package me.isis.klip.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import me.isis.klip.UiState

@Composable
fun KlipScreen(
    padding: PaddingValues,
    state: UiState,
    onCopy: () -> Unit,
    onPaste: () -> Unit,
    onUpdateConfig: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxSize().padding(padding).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        (state.clientInitError ?: state.operationError)?.let { message ->
            Text(message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onCopy,
                enabled = state.ready,
                modifier = Modifier.weight(1f).height(64.dp),
            ) {
                if (state.isCopying) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(
                        "Copy",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
            Button(
                onClick = onPaste,
                enabled = state.ready,
                modifier = Modifier.weight(1f).height(64.dp),
            ) {
                if (state.isPasting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp,
                    )
                } else {
                    Text(
                        "Paste",
                        style = MaterialTheme.typography.titleLarge,
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
        Button(
            onClick = onUpdateConfig,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Update configuration")
        }
    }
}
