package urokplan.client.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

@Composable
fun DateTimeFields(model: FormModel) {
    val fields by model.fields.collectAsState()
    val errors by model.fieldErrors.collectAsState()
    val state by model.state.collectAsState()
    var calendar by remember { mutableStateOf(false) }
    val minuteFocus = remember { FocusRequester() }
    val focus = LocalFocusManager.current
    OutlinedTextField(
        value = fields["lessonDate"].orEmpty(),
        onValueChange = { input ->
            val text = input.replace(',', '.')
            if (text.length <= 10 && text.all { it in '0'..'9' || it == '.' }) model.edit("lessonDate", text)
        },
        label = { Text("Дата") }, placeholder = { Text("ДД.ММ.ГГГГ") },
        trailingIcon = { TextButton(onClick = { focus.clearFocus(); calendar = true }, enabled = !state.submitting) { Text("Календарь ▾") } },
        singleLine = true, enabled = !state.submitting, modifier = Modifier.fillMaxWidth(),
        isError = errors["lessonDate"] != null,
        supportingText = { Text(errors["lessonDate"] ?: "ДД.ММ.ГГГГ") },
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
    Text("Время начала", style = MaterialTheme.typography.labelLarge)
    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = fields["hour"].orEmpty(),
            onValueChange = { text ->
                if (text.length <= 2 && text.all { it in '0'..'9' }) {
                    model.edit("hour", text)
                    if (text.length == 2) minuteFocus.requestFocus()
                }
            },
            label = { Text("Часы") }, placeholder = { Text("ЧЧ") },
            modifier = Modifier.width(104.dp), singleLine = true, enabled = !state.submitting,
            textStyle = MaterialTheme.typography.headlineSmall.copy(textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            keyboardActions = KeyboardActions(onNext = { minuteFocus.requestFocus() }),
            isError = errors["hour"] != null, supportingText = { Text(errors["hour"] ?: "00–23") },
        )
        Text(":", modifier = Modifier.padding(top = 20.dp), style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = fields["minute"].orEmpty(),
            onValueChange = { text -> if (text.length <= 2 && text.all { it in '0'..'9' }) model.edit("minute", text) },
            label = { Text("Минуты") }, placeholder = { Text("ММ") },
            modifier = Modifier.width(104.dp).focusRequester(minuteFocus), singleLine = true, enabled = !state.submitting,
            textStyle = MaterialTheme.typography.headlineSmall.copy(textAlign = TextAlign.Center),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
            isError = errors["minute"] != null, supportingText = { Text(errors["minute"] ?: "00–59") },
        )
    }
    errors["time"]?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (calendar) CalendarDialog(
        initialDate = parseDate(fields["lessonDate"].orEmpty()) ?: Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date,
        dismiss = { calendar = false },
        select = { model.edit("lessonDate", dateText(it)); calendar = false },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarDialog(initialDate: LocalDate, dismiss: () -> Unit, select: (LocalDate) -> Unit) {
    val picker = rememberDatePickerState(
        initialSelectedDateMillis = initialDate.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
        yearRange = minOf(1900, initialDate.year)..maxOf(2100, initialDate.year),
    )
    DatePickerDialog(
        onDismissRequest = dismiss,
        confirmButton = {
            TextButton(onClick = {
                picker.selectedDateMillis?.let { select(Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date) }
            }, enabled = picker.selectedDateMillis != null) { Text("Выбрать") }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text("Отмена") } },
    ) {
        DatePicker(
            state = picker, showModeToggle = false,
            title = { Text("Выберите дату", Modifier.padding(start = 24.dp, top = 16.dp), style = MaterialTheme.typography.labelLarge) },
            headline = {
                val selected = picker.selectedDateMillis?.let { Instant.fromEpochMilliseconds(it).toLocalDateTime(TimeZone.UTC).date }
                Text(selected?.let { dateText(it) } ?: "Дата не выбрана", Modifier.padding(horizontal = 24.dp, vertical = 12.dp), style = MaterialTheme.typography.headlineMedium)
            },
        )
    }
}
