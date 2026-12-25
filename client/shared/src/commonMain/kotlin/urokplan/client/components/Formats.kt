package urokplan.client.components

import kotlin.time.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime

fun money(minor: Long): String = "${minor / 100},${(minor % 100).toString().padStart(2, '0')} ₽"

fun parseMoney(text: String): Long? {
    if (!Regex("[0-9]{1,9}([.,][0-9]{1,2})?").matches(text.trim())) return null
    val parts = text.trim().replace(',', '.').split('.')
    return parts[0].toLong() * 100 + parts.getOrElse(1) { "" }.padEnd(2, '0').toLong()
}

fun localTime(instant: String): String = Instant.parse(instant).toLocalDateTime(TimeZone.currentSystemDefault()).toString().replace('T', ' ').take(16)
fun timeText(instant: String): String = Instant.parse(instant).toLocalDateTime(TimeZone.currentSystemDefault()).time.toString().take(5)
fun parseTime(text: String): Instant? = runCatching { LocalDateTime.parse(text.trim().replace(' ', 'T')).toInstant(TimeZone.currentSystemDefault()) }.getOrNull()
fun dateText(date: LocalDate, includeYear: Boolean = true): String =
    "${date.day.toString().padStart(2, '0')}.${(date.month.ordinal + 1).toString().padStart(2, '0')}" + if (includeYear) ".${date.year.toString().padStart(4, '0')}" else ""

fun parseDate(text: String): LocalDate? {
    if (!Regex("[0-9]{2}\\.[0-9]{2}\\.[0-9]{4}").matches(text)) return null
    val parts = text.split('.')
    return runCatching { LocalDate(parts[2].toInt(), parts[1].toInt(), parts[0].toInt()) }.getOrNull()?.takeIf { it.year >= 1 }
}

fun weekday(date: LocalDate, short: Boolean = false): String =
    if (short) listOf("Пн", "Вт", "Ср", "Чт", "Пт", "Сб", "Вс")[date.dayOfWeek.ordinal]
    else listOf("Понедельник", "Вторник", "Среда", "Четверг", "Пятница", "Суббота", "Воскресенье")[date.dayOfWeek.ordinal]
fun links(text: String): List<String> = text.lines().map(String::trim).filter(String::isNotEmpty)
fun validLinks(text: String): Boolean = links(text).all { it.startsWith("https://") || it.startsWith("http://") }
fun statusLabel(status: String): String = when (status) {
    "DRAFT" -> "Черновик"
    "SUBMITTED" -> "На проверке"
    "REVISION_REQUESTED" -> "Требуется доработка"
    "ACCEPTED" -> "Принято"
    "PENDING" -> "Ожидает подтверждения"
    "SUCCEEDED" -> "Оплата подтверждена"
    "FAILED" -> "Банк отклонил оплату"
    "CANCELLED" -> "Отменено"
    "PRESENT" -> "Присутствовал"
    "EXCUSED_ABSENCE" -> "Уважительный пропуск"
    "UNEXCUSED_ABSENCE" -> "Неуважительный пропуск"
    "UNKNOWN" -> "Не отмечено"
    "ACTIVE" -> "Активно"
    "REJECTED" -> "Отклонено"
    else -> "Запланировано"
}
