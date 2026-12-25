package urokplan.client.schedule

import androidx.compose.ui.graphics.Color
import kotlin.time.Instant

enum class LessonDisplayStatus(val label: String, val background: Color, val accent: Color) {
    SCHEDULED("Запланировано", Color(0xFFEAF4EC), Color(0xFF376A49)),
    IN_PROGRESS("Сейчас идёт", Color(0xFFEEE5FA), Color(0xFF70429A)),
    FINISHED("Завершено", Color(0xFFEDF1F5), Color(0xFF526879)),
    CANCELLED("Отменено", Color(0xFFF9EAEF), Color(0xFF944B65)),
}

fun Lesson.displayStatus(now: Instant): LessonDisplayStatus = when {
    status == "CANCELLED" -> LessonDisplayStatus.CANCELLED
    now >= Instant.parse(endsAt) -> LessonDisplayStatus.FINISHED
    now >= Instant.parse(startsAt) -> LessonDisplayStatus.IN_PROGRESS
    else -> LessonDisplayStatus.SCHEDULED
}
