package me.isis.klip.util

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import me.isis.klip.BuildConfig

class DebugHelper(private val context: Context) {
    suspend fun dumpLogs() = withNonCancellableContext {
        try {
            val file = context.createFileInCacheDir("klip_crash_logs.txt")
            file.appendText(getDebugInfo() + "\n\n")
            Runtime.getRuntime().exec("logcat *:E -d -f ${file.absolutePath}").waitFor()
            val uri =
                FileProvider.getUriForFile(context, BuildConfig.APPLICATION_ID + ".provider", file)
            context.startActivity(toShareIntent(uri))
        } catch (e: Throwable) {
            withUIContext { context.toast("Failed to get logs") }
        }
    }

    private fun toShareIntent(uri: Uri): Intent {
        val shareIntent =
            Intent(Intent.ACTION_SEND).apply {
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(null, uri)
                type = "text/plain"
                flags = Intent.FLAG_GRANT_READ_URI_PERMISSION
            }
        return Intent.createChooser(shareIntent, "Share").apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
    }

    fun getDebugInfo(): String {
        return """
            App version: ${BuildConfig.VERSION_NAME} (${BuildConfig.COMMIT_SHA}, ${BuildConfig.VERSION_CODE}+${BuildConfig.COMMIT_COUNT}, ${BuildConfig.BUILD_TIME})
            Android version: ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}; build ${Build.DISPLAY})
            Device brand: ${Build.BRAND}
            Device manufacturer: ${Build.MANUFACTURER}
            Device name: ${Build.DEVICE} (${Build.PRODUCT})
            Device model: ${Build.MODEL}
        """
            .trimIndent()
    }
}
