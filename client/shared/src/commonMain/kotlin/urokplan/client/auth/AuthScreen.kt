package urokplan.client.auth

import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import urokplan.client.components.Field
import urokplan.client.components.FormChoice
import urokplan.client.components.Screen
import org.jetbrains.compose.resources.stringResource
import urokplan.client.resources.Res
import urokplan.client.resources.app_name

@Composable
fun AuthScreen(model: SessionModel) {
    val state by model.state.collectAsState()
    var registration by rememberSaveable { mutableStateOf(false) }
    var connection by rememberSaveable { mutableStateOf(false) }
    Screen(stringResource(Res.string.app_name), state) {
        Text("Занятия, домашние задания и оплата — в одном месте.")
        TextButton(onClick = { connection = !connection }) { Text("Настройки подключения") }
        if (connection) {
            Field(model, "server", "Адрес подключения")
            Text("Desktop: http://localhost:8080\nAndroid-эмулятор: http://10.0.2.2:8080")
            Button(onClick = model::connect, enabled = !state.loading && !state.submitting) { Text("Проверить и сохранить") }
        }
        HorizontalDivider()
        Text(if (registration) "Создать аккаунт" else "Войти в аккаунт")
        if (registration) {
            Field(model, "name", "Ваше имя")
            FormChoice(model, "role", "Роль", listOf("STUDENT" to "Ученик", "TEACHER" to "Преподаватель"))
        }
        Field(model, "login", "Логин")
        Field(model, "password", "Пароль", password = true)
        if (registration) Field(model, "confirm", "Повторите пароль", password = true)
        Button(onClick = { model.authenticate(registration) }, enabled = !state.loading && !state.submitting && !state.uncertain) {
            Text(if (registration) "Создать аккаунт" else "Войти")
        }
        TextButton(onClick = { registration = !registration }, enabled = !state.submitting) {
            Text(if (registration) "Уже есть аккаунт? Войти" else "Нет аккаунта? Зарегистрироваться")
        }
    }
}
