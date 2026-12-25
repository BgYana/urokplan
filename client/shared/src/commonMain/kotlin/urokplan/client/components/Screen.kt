package urokplan.client.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import urokplan.client.network.OperationState

@Composable
fun Screen(title: String, state: OperationState = OperationState(), back: (() -> Unit)? = null, refresh: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    val colors = MaterialTheme.colorScheme
    val background = Brush.verticalGradient(listOf(colors.primaryContainer.copy(alpha = 0.45f), colors.background, colors.secondaryContainer.copy(alpha = 0.4f)))
    Column(Modifier.fillMaxSize().background(background).imePadding().verticalScroll(rememberScrollState()).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 760.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                if (back != null) TextButton(onClick = back, enabled = !state.submitting) { Text("← Назад") }
                if (refresh != null) OutlinedButton(onClick = refresh, enabled = !state.loading && !state.submitting, border = BorderStroke(1.5.dp, colors.outline)) { Text("Обновить") }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.width(5.dp).height(30.dp).background(colors.secondary, RoundedCornerShape(4.dp)))
                Text(title, style = MaterialTheme.typography.headlineMedium, color = colors.onSurface)
            }
            if (state.loading || state.submitting) Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator()
                Text(if (state.submitting) "Сохраняем изменения…" else "Загружаем данные…")
            }
            state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            state.notice?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
            if (state.uncertain) Text(when {
                refresh != null -> "Изменения могли сохраниться. Нажмите «Обновить», чтобы увидеть результат."
                back != null -> "Изменения могли сохраниться. Вернитесь назад и обновите список перед повторной попыткой."
                else -> "Действие могло выполниться. Повторная отправка пока недоступна."
            })
            content()
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
fun Field(model: FormModel, key: String, label: String, password: Boolean = false, multiline: Boolean = false) {
    val values by model.fields.collectAsState()
    val errors by model.fieldErrors.collectAsState()
    val state by model.state.collectAsState()
    OutlinedTextField(
        value = values[key].orEmpty(), onValueChange = { model.edit(key, it) },
        label = { Text(label) }, modifier = Modifier.fillMaxWidth(),
        singleLine = !multiline, minLines = if (multiline) 3 else 1,
        enabled = !state.submitting, isError = errors[key] != null,
        supportingText = errors[key]?.let { error -> { Text(error) } },
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
    )
}

@Composable
fun Choice(label: String, value: String, options: List<Pair<String, String>>, error: String? = null, enabled: Boolean = true, onSelect: (String) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Text(label, style = MaterialTheme.typography.labelLarge)
    OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth(), enabled = enabled, border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline)) {
        Text(options.firstOrNull { it.first == value }?.second ?: "Выбрать")
    }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (expanded) AlertDialog(
        onDismissRequest = { expanded = false }, title = { Text(label) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (options.isEmpty()) Text("Доступных вариантов нет")
                options.forEach { (id, name) -> TextButton(onClick = { onSelect(id); expanded = false }) { Text(name) } }
            }
        }, confirmButton = { TextButton(onClick = { expanded = false }) { Text("Закрыть") } },
    )
}

@Composable
fun FormChoice(model: FormModel, key: String, label: String, options: List<Pair<String, String>>, onSelect: ((String) -> Unit)? = null) {
    val values by model.fields.collectAsState()
    val errors by model.fieldErrors.collectAsState()
    val state by model.state.collectAsState()
    Choice(label, values[key].orEmpty(), options, errors[key], !state.loading && !state.submitting) { (onSelect ?: { model.edit(key, it) })(it) }
}

@Composable
fun InfoCard(title: String, onClick: (() -> Unit)? = null, containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow, borderColor: Color = MaterialTheme.colorScheme.outlineVariant, content: @Composable ColumnScope.() -> Unit = {}) {
    Surface(shape = MaterialTheme.shapes.large, color = containerColor, border = BorderStroke(1.5.dp, borderColor), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            content()
            if (onClick != null) TextButton(onClick = onClick) { Text("Открыть →") }
        }
    }
}

@Composable
fun ConfirmButton(label: String, question: String, enabled: Boolean = true, action: () -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Button(onClick = { confirm = true }, enabled = enabled) { Text(label) }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false }, title = { Text(label) }, text = { Text(question) },
        confirmButton = { TextButton(onClick = { confirm = false; action() }) { Text("Подтвердить") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Отмена") } },
    )
}
