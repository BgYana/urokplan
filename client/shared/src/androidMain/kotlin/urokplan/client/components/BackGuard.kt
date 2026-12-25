package urokplan.client.components

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable

@Composable
actual fun BackGuard(enabled: Boolean, onBack: () -> Unit) { BackHandler(enabled, onBack) }
