package urokplan.client.connections

import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import urokplan.client.components.ConfirmButton
import urokplan.client.components.Field
import urokplan.client.components.InfoCard
import urokplan.client.components.Screen
import urokplan.client.components.statusLabel

@Composable
fun ConnectionScreen(model: ConnectionModel, back: () -> Unit) {
    val state by model.state.collectAsState()
    val connections by model.connections.collectAsState()
    val requests by model.requests.collectAsState()
    val found by model.found.collectAsState()
    LaunchedEffect(Unit) { model.reload() }
    Screen("Учебные связи", state, back, model::reload) {
        Field(model, "publicId", "Публичный ID пользователя")
        Button(onClick = model::find, enabled = !state.loading && !state.submitting) { Text("Найти пользователя") }
        found?.let { account -> InfoCard(account.displayName) {
            Text("ID: ${account.publicId}")
            Button(onClick = model::invite, enabled = !state.loading && !state.submitting && !state.uncertain) { Text("Предложить учебную связь") }
        } }
        Text("Запросы")
        if (requests.isEmpty()) Text("Входящих и исходящих запросов пока нет")
        requests.forEach { request -> InfoCard("${request.owner.displayName} — ${request.student.displayName}") {
            Text(statusLabel(request.status))
            if (request.status == "PENDING" && request.requester.publicId != model.account.publicId) {
                Button(onClick = { model.decide(request.id, true) }, enabled = !state.submitting && !state.uncertain) { Text("Принять запрос") }
                ConfirmButton("Отклонить запрос", "Отклонить предложение учебной связи?", !state.submitting && !state.uncertain) { model.decide(request.id, false) }
            }
        } }
        Text("Подтверждённые связи")
        if (connections.isEmpty()) Text("Найдите пользователя по ID и дождитесь подтверждения связи")
        connections.forEach { connection -> InfoCard("${connection.owner.displayName} — ${connection.student.displayName}") { Text(statusLabel(connection.status)) } }
    }
}
