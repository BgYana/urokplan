package urokplan.client.components

import androidx.compose.runtime.Composable

@Composable
expect fun BackGuard(enabled: Boolean, onBack: () -> Unit)
