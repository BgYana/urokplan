package urokplan.client.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextOverflow
import kotlinx.coroutines.delay
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.plus
import kotlinx.datetime.toLocalDateTime
import urokplan.client.auth.Account
import urokplan.client.components.ConfirmButton
import urokplan.client.components.CalendarDialog
import urokplan.client.components.DateTimeFields
import urokplan.client.components.Field
import urokplan.client.components.FormChoice
import urokplan.client.components.InfoCard
import urokplan.client.components.Screen
import urokplan.client.components.localTime
import urokplan.client.components.dateText
import urokplan.client.components.timeText
import urokplan.client.components.weekday
import urokplan.client.components.statusLabel

@Composable
fun ScheduleScreen(model: ScheduleModel, account: Account, open: (String) -> Unit, create: () -> Unit) {
    val state by model.state.collectAsState()
    val lessons by model.lessons.collectAsState()
    val fields by model.fields.collectAsState()
    val date = LocalDate.parse(fields.getValue("date"))
    val now by produceState(Clock.System.now()) {
        while (true) { delay(30000); value = Clock.System.now() }
    }
    val today = now.toLocalDateTime(TimeZone.currentSystemDefault()).date
    val previous = date.plus(-1, DateTimeUnit.DAY)
    val next = date.plus(1, DateTimeUnit.DAY)
    var choosingDate by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { model.reload() }
    Screen("Расписание", state, refresh = model::reload) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("${weekday(date)}, ${dateText(date)}", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            if (date != today) TextButton(onClick = model::today, enabled = !state.loading) { Text("Сегодня") }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = { model.move(-1) }, enabled = !state.loading, modifier = Modifier.weight(1f).semantics { contentDescription = "Предыдущий день, ${weekday(previous)}, ${dateText(previous)}" }, border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("‹ ${weekday(previous, short = true)}", style = MaterialTheme.typography.labelLarge)
                    Text(dateText(previous, includeYear = false), style = MaterialTheme.typography.bodyLarge)
                }
            }
            FilledTonalButton(onClick = { choosingDate = true }, enabled = !state.loading, modifier = Modifier.weight(1.2f).semantics { contentDescription = "Выбрать дату в календаре" }, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (date == today) "Сегодня" else weekday(date, short = true), style = MaterialTheme.typography.labelLarge)
                    Text("${dateText(date, includeYear = false)} ▾", style = MaterialTheme.typography.bodyLarge)
                }
            }
            OutlinedButton(onClick = { model.move(1) }, enabled = !state.loading, modifier = Modifier.weight(1f).semantics { contentDescription = "Следующий день, ${weekday(next)}, ${dateText(next)}" }, border = BorderStroke(1.5.dp, MaterialTheme.colorScheme.outline), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${weekday(next, short = true)} ›", style = MaterialTheme.typography.labelLarge)
                    Text(dateText(next, includeYear = false), style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (account.teacher) Button(onClick = create) { Text("Назначить занятие") }
        if (!state.loading && lessons.isEmpty()) Text("На выбранный день занятий нет")
        lessons.forEach { lesson ->
            val appearance = lesson.displayStatus(now)
            val start = Instant.parse(lesson.startsAt).toLocalDateTime(TimeZone.currentSystemDefault())
            InfoCard(lesson.courseTitle, { open(lesson.id) }, containerColor = appearance.background, borderColor = appearance.accent.copy(alpha = 0.65f)) {
                Text("${timeText(lesson.startsAt)} — ${timeText(lesson.endsAt)}", style = MaterialTheme.typography.titleLarge)
                Text("${weekday(start.date, short = true)}, ${dateText(start.date)}", style = MaterialTheme.typography.bodyMedium)
                Surface(color = appearance.accent.copy(alpha = 0.12f), shape = RoundedCornerShape(50)) {
                    Text(appearance.label, Modifier.padding(horizontal = 10.dp, vertical = 4.dp), color = appearance.accent, style = MaterialTheme.typography.labelLarge)
                }
                Text(lesson.participants.joinToString { it.student.displayName })
            }
        }
    }
    if (choosingDate) CalendarDialog(date, { choosingDate = false }) { model.selectDate(it); choosingDate = false }
}

@Composable
fun CreateLessonScreen(model: ScheduleModel, back: () -> Unit, done: (String) -> Unit) {
    val state by model.state.collectAsState()
    val courses by model.courses.collectAsState()
    val enrollments by model.enrollments.collectAsState()
    LaunchedEffect(Unit) {
        model.prepare()
        if (model.value("duration").isEmpty()) model.edit("duration", "60")
    }
    Screen("Назначить занятие", state, back, model::prepare) {
        FormChoice(model, "course", "Индивидуальный курс", courses.map { it.id to it.title }, model::selectCourse)
        FormChoice(model, "student", "Ученик курса", enrollments.map { it.student.publicId to it.student.displayName })
        DateTimeFields(model)
        Text("Время отображается в часовом поясе устройства")
        Field(model, "duration", "Продолжительность, минут")
        Button(onClick = { model.save(null, done) }, enabled = !state.loading && !state.submitting && !state.uncertain) { Text("Назначить занятие") }
    }
}

@Composable
fun LessonScreen(model: ScheduleModel, id: String, account: Account, back: () -> Unit, assignment: () -> Unit, openAssignment: (String) -> Unit, payment: (String, String) -> Unit) {
    val state by model.state.collectAsState()
    val lesson by model.lesson.collectAsState()
    val courses by model.courses.collectAsState()
    val assignments by model.assignments.collectAsState()
    val now by produceState(Clock.System.now()) {
        while (true) { delay(1000); value = Clock.System.now() }
    }
    LaunchedEffect(id) { model.details(id) }
    Screen(lesson?.courseTitle ?: "Занятие", state, back, { model.details(id) }) {
        lesson?.let { current ->
            val colors = MaterialTheme.colorScheme
            val start = Instant.parse(current.startsAt).toLocalDateTime(TimeZone.currentSystemDefault())
            Text("${weekday(start.date)}, ${dateText(start.date)}")
            Text("${timeText(current.startsAt)} — ${timeText(current.endsAt)}", style = MaterialTheme.typography.titleLarge)
            Text(current.displayStatus(now).label)
            courses.firstOrNull()?.let { Text("Преподаватель: ${it.teacher.displayName}") }
            current.callLink?.let { Text("Ссылка на звонок: $it") }
            Text("Домашние задания", style = MaterialTheme.typography.titleMedium, color = colors.secondary)
            if (assignments.isEmpty() && !state.loading && state.error == null) Text("К этому занятию пока нет домашних заданий")
            assignments.forEach { item ->
                Surface(
                    onClick = { openAssignment(item.id) }, shape = RoundedCornerShape(12.dp),
                    color = colors.secondaryContainer.copy(alpha = 0.4f), border = BorderStroke(1.5.dp, colors.secondary.copy(alpha = 0.65f)),
                    modifier = Modifier.fillMaxWidth().semantics { contentDescription = "Открыть домашнее задание" },
                ) {
                    Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = RoundedCornerShape(8.dp), color = colors.secondaryContainer) {
                            Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Text("ДЗ", color = colors.onSecondaryContainer, style = MaterialTheme.typography.labelLarge) }
                        }
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(item.text.take(120), maxLines = 2, overflow = TextOverflow.Ellipsis, color = colors.secondary, style = MaterialTheme.typography.titleMedium)
                            Text(item.deadline?.let { "Сдать до ${localTime(it)}" } ?: "Без срока сдачи", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        Text("›", color = colors.secondary, style = MaterialTheme.typography.headlineSmall)
                    }
                }
            }
            HorizontalDivider(color = colors.outlineVariant)
            Text("Ученики и посещаемость", style = MaterialTheme.typography.titleMedium, color = colors.primary)
            val teacher = courses.firstOrNull()?.teacher?.publicId == account.publicId
            current.participants.forEach { participant -> Surface(
                color = colors.primaryContainer.copy(alpha = 0.5f), shape = MaterialTheme.shapes.large,
                border = BorderStroke(1.5.dp, colors.primary.copy(alpha = 0.7f)), modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Surface(shape = CircleShape, color = colors.primary) {
                            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                                Text(participant.student.displayName.take(1).uppercase(), color = colors.onPrimary, style = MaterialTheme.typography.titleLarge)
                            }
                        }
                        Column {
                            Text("Ученик", style = MaterialTheme.typography.labelMedium, color = colors.primary)
                            Text(participant.student.displayName, style = MaterialTheme.typography.titleLarge, color = colors.onPrimaryContainer)
                        }
                    }
                    Text("Посещаемость: ${statusLabel(participant.attendance)}")
                    OutlinedButton(onClick = { payment(current.courseId, participant.student.publicId) }, border = BorderStroke(1.5.dp, colors.primary)) { Text("Финансовая сводка") }
                    if (teacher && current.status != "CANCELLED" && Instant.parse(current.endsAt) <= now) {
                        FormChoice(model, "attendance", "Посещаемость", listOf("PRESENT", "EXCUSED_ABSENCE", "UNEXCUSED_ABSENCE").map { it to statusLabel(it) })
                        val fields by model.fields.collectAsState()
                        ConfirmButton("Сохранить посещаемость", "Посещаемость влияет на оплату занятия. Сохранить?", !state.submitting && !state.uncertain && !fields["attendance"].isNullOrEmpty()) {
                            model.attendance(id, participant.student.publicId, model.value("attendance"))
                        }
                    }
                }
            } }
            if (teacher && current.status != "CANCELLED") {
                if (Instant.parse(current.endsAt) > now) Button(onClick = assignment) { Text("Выдать домашнее задание") }
                if (Instant.parse(current.startsAt) > now) {
                    Text("Перенос занятия")
                    DateTimeFields(model)
                    Field(model, "duration", "Продолжительность, минут")
                    Button(onClick = { model.save(id) {} }, enabled = !state.submitting && !state.uncertain) { Text("Перенести занятие") }
                    ConfirmButton("Отменить занятие", "Отменённое занятие нельзя восстановить. Продолжить?", !state.submitting && !state.uncertain) { model.cancel(id) }
                }
            }
        }
    }
}
