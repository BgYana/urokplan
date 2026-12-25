package urokplan.client.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

@Composable
fun UrokPlanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Color(0xFF326849), onPrimary = Color.White,
            primaryContainer = Color(0xFFD7EEDD), onPrimaryContainer = Color(0xFF173D27),
            secondary = Color(0xFF73509A), onSecondary = Color.White,
            secondaryContainer = Color(0xFFEADCF7), onSecondaryContainer = Color(0xFF432661),
            tertiary = Color(0xFF6D598E), background = Color(0xFFF6F3F9),
            surface = Color(0xFFFCFAFD), surfaceContainer = Color(0xFFECE4F3),
            surfaceContainerLow = Color(0xFFF4EDF9), surfaceContainerHigh = Color(0xFFE6DCEC),
            onSurface = Color(0xFF28232D), onSurfaceVariant = Color(0xFF60576A),
            outline = Color(0xFF79618D), outlineVariant = Color(0xFFB49BC7),
        ),
        content = content,
    )
}
