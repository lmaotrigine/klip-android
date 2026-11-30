package me.isis.klip.ui.components

import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import me.isis.klip.BuildConfig
import me.isis.klip.TAG
import me.isis.klip.util.DebugHelper
import me.isis.klip.util.copyToClipboard

@Composable
fun About() {
    val context = LocalContext.current
    // unserious language
    val flag = "\ud83c\udff3\ufe0f\u200d\u26a7\ufe0f"
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier =
            Modifier.fillMaxWidth()
                .wrapContentWidth(Alignment.CenterHorizontally)
                .padding(24.dp)
                .clickable {
                    val deviceInfo = DebugHelper(context).getDebugInfo()
                    context.copyToClipboard("Debug Information", deviceInfo)
                },
    ) {
        Text(
            "klip is isisware \u24b6 $flag",
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(
            getVersionName(withBuildDate = true),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

fun getVersionName(withBuildDate: Boolean): String {
    return if (BuildConfig.DEBUG) {
        "Debug ${BuildConfig.COMMIT_SHA}"
            .let {
                if (withBuildDate) {
                    "$it (${getFormattedBuildTime()})"
                } else {
                    it
                }
            }
    } else {
        "Stable ${BuildConfig.VERSION_NAME}"
            .let {
                if (withBuildDate) {
                    "$it (${getFormattedBuildTime()})"
                } else {
                    it
                }
            }
    }
}

fun getFormattedBuildTime(): String {
    return try {
        val inputDf = SimpleDateFormat("yyyy-MM-dd'T'HH:mm'Z'", Locale.UK)
        inputDf.timeZone = TimeZone.getTimeZone("UTC")
        val buildTime = inputDf.parse(BuildConfig.BUILD_TIME)
        val outputDf =
            DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, Locale.getDefault())
        outputDf.timeZone = TimeZone.getDefault()
        outputDf.format(buildTime!!)
    } catch (e: Throwable) {
        Log.e(TAG, "could not format build time", e)
        BuildConfig.BUILD_TIME
    }
}
