package urokplan.client.profile

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import urokplan.client.auth.Account
import urokplan.client.auth.SessionModel
import urokplan.client.components.ConfirmButton
import urokplan.client.components.Screen

@Suppress("DEPRECATION")
@Composable
fun ProfileScreen(model: SessionModel, account: Account, connections: () -> Unit) {
    val state by model.state.collectAsState()
    val clipboard = LocalClipboardManager.current
    Screen("Профиль", state) {
        Text(account.displayName)
        Text(if (account.teacher) "Преподаватель" else "Ученик")
        Text("Публичный ID: ${account.publicId}")
        TextButton(onClick = { clipboard.setText(AnnotatedString(account.publicId)) }) { Text("Скопировать ID") }
        Button(onClick = connections) { Text("Учебные связи и запросы") }
        ConfirmButton("Выйти из аккаунта", "Выйти из аккаунта на этом устройстве?", !state.submitting) { model.logout() }
    }
}
