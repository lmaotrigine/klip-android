package me.isis.klip.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

@Composable
fun KlipTheme(
    isDark: Boolean = isSystemInDarkTheme(),
    isAmoled: Boolean = true,
    isDynamic: Boolean = true,
    content: @Composable () -> Unit,
) {
    val scheme =
        when {
            isDynamic && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                val context = LocalContext.current
                if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
            }
            isDark -> klipDarkColourScheme
            else -> klipLightColourScheme
        }.let {
            if (isDark && isAmoled) {
                it.copy(
                    background = Color.Black,
                    onBackground = Color.White,
                    surface = Color.Black,
                    onSurface = Color.White,
                )
            } else {
                it
            }
        }
    MaterialTheme(colorScheme = scheme, content = content)
}
