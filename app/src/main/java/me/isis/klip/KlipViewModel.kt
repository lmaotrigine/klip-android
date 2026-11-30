package me.isis.klip

import android.app.Application
import android.net.Uri
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import me.isis.klip.util.copyToClipboard
import me.isis.klip.util.getClipData
import me.isis.klip.util.hexToByteBuffer
import me.isis.klip.util.withIOContext
import uniffi.klip.Client

data class UiState(
    val config: Config? = null,
    val loaded: Boolean = false,
    val updatingConfig: Boolean = false,
    val configLoadError: String? = null,
    val importing: Boolean = false,
    val importError: String? = null,
    val clientInitError: String? = null,
    val operationError: String? = null,
    val isPasting: Boolean = false,
    val isCopying: Boolean = false,
) {
    val operationInProgress: Boolean
        get() = isPasting || isCopying

    val ready: Boolean
        get() = config != null && clientInitError == null && !operationInProgress
}

class KlipViewModel(application: Application) : AndroidViewModel(application) {
    private val store = application.dataStore
    private val _uiState = MutableStateFlow(UiState())
    val uiState = _uiState.asStateFlow()
    private var client: Client? = null
    private var clipboardJob: Job? = null
    private val _toastTx = Channel<String>()
    val toastRx = _toastTx.receiveAsFlow()

    init {
        viewModelScope.launch {
            try {
                store.data.collect { config ->
                    refreshClient(config)
                    _uiState.update {
                        it.copy(
                            config = config,
                            loaded = true,
                            configLoadError = null,
                        )
                    }
                }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.e(TAG, "Unable to read the saved configuration.", exception)
                _uiState.update {
                    it.copy(
                        loaded = true,
                        configLoadError =
                            exception.message ?: "Unable to read the saved configuration.",
                    )
                }
            }
        }
    }

    fun updateConfig() {
        clipboardJob?.cancel()
        clipboardJob = null
        _uiState.update {
            it.copy(
                updatingConfig = true,
                importError = null,
                operationError = null,
                isCopying = false,
                isPasting = false,
            )
        }
    }

    fun cancelConfigUpdate() {
        _uiState.update { it.copy(updatingConfig = false) }
    }

    fun importConfig(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(importing = true, importError = null) }
            try {
                val config = withIOContext {
                    val input =
                        getApplication<Application>().contentResolver.openInputStream(uri)
                            ?: throw IOException("Unable to open the selected file.")
                    val json = input.bufferedReader().use { it.readText() }
                    Json.decodeFromString<Config>(json)
                }
                store.updateData { config }
                _uiState.update { it.copy(updatingConfig = false) }
            } catch (exception: CancellationException) {
                throw exception
            } catch (exception: Exception) {
                Log.e(TAG, "Unable to load the selected JSON file.", exception)
                _uiState.update {
                    it.copy(
                        importError = exception.message ?: "Unable to load the selected JSON file.",
                    )
                }
            } finally {
                _uiState.update { it.copy(importing = false) }
            }
        }
    }

    fun klipCopy() {
        clipboardJob = viewModelScope.launch {
            runKlip("Unable to copy clipboard text.", isCopy = true) {
                val context = getApplication<Application>()
                val plain = context.getClipData().orEmpty()
                checkNotNull(client).copy(plain)
                _toastTx.send("Sent")
            }
        }
    }

    fun klipPaste() {
        clipboardJob = viewModelScope.launch {
            runKlip("Unable to paste clipboard text.", isCopy = false) {
                val pasted = checkNotNull(client).paste()
                getApplication<Application>().copyToClipboard("text", pasted)
                _toastTx.send("Pasted")
            }
        }
    }

    private suspend fun runKlip(
        errorMessage: String,
        // this is fine.jpg
        isCopy: Boolean,
        operation: suspend () -> Unit,
    ) {
        _uiState.update {
            if (isCopy) it.copy(isCopying = true, operationError = null)
            else it.copy(isPasting = true, operationError = null)
        }
        try {
            operation()
        } catch (exception: CancellationException) {
            throw exception
        } catch (exception: Exception) {
            Log.e(TAG, errorMessage, exception)
            _uiState.update { it.copy(operationError = exception.message ?: errorMessage) }
        } finally {
            _uiState.update {
                if (isCopy) it.copy(isCopying = false) else it.copy(isPasting = false)
            }
        }
    }

    private fun refreshClient(config: Config?) {
        val (newClient, error) =
            config?.let { currentConfig ->
                try {
                    Client(
                        currentConfig.connect,
                        currentConfig.psk.hexToByteBuffer(),
                        currentConfig.encrypt_sk.hexToByteBuffer(),
                        currentConfig.sign_pk.hexToByteBuffer(),
                        currentConfig.sign_sk.hexToByteBuffer(),
                    ) to null
                } catch (exception: Exception) {
                    Log.e(TAG, "Unable to initialize the client.", exception)
                    null to (exception.message ?: "Unable to initialize the client.")
                }
            } ?: (null to null)
        client?.close()
        client = newClient
        _uiState.update { it.copy(clientInitError = error) }
    }

    override fun onCleared() {
        client?.close()
        client = null
    }
}
