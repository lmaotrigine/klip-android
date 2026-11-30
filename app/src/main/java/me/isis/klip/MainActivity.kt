package me.isis.klip

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import me.isis.klip.ui.components.About
import me.isis.klip.ui.screens.ConfigFileSelectionScreen
import me.isis.klip.ui.screens.KlipScreen
import me.isis.klip.ui.screens.LoadingScreen
import me.isis.klip.ui.theme.KlipTheme
import me.isis.klip.util.toast

const val TAG = "Klip"

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            KlipTheme {
                Scaffold(
                    bottomBar = {
                        Surface(modifier = Modifier.fillMaxWidth()) {
                            About()
                        }
                    },
                ) { innerPadding ->
                    KlipApp(innerPadding)
                }
            }
        }
    }
}

@Composable
private fun KlipApp(padding: PaddingValues, viewModel: KlipViewModel = viewModel()) {
    val context = LocalContext.current
    LaunchedEffect(Unit) {
        viewModel.toastRx.collect { msg -> context.toast(msg) }
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    when {
        !state.loaded -> LoadingScreen(padding)

        state.config == null || state.updatingConfig -> {
            ConfigFileSelectionScreen(
                padding = padding,
                canGoBack = state.config != null,
                importing = state.importing,
                error = state.importError ?: state.configLoadError,
                onBack = viewModel::cancelConfigUpdate,
                onFileSelected = viewModel::importConfig,
            )
        }

        else -> {
            KlipScreen(
                padding = padding,
                state = state,
                onCopy = viewModel::klipCopy,
                onPaste = viewModel::klipPaste,
                onUpdateConfig = viewModel::updateConfig,
            )
        }
    }
}
