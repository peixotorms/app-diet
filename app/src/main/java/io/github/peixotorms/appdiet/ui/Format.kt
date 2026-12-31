package io.github.peixotorms.appdiet.ui

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val dayMonth = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
private val shortDay = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val fullDate = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
private val weekday = DateTimeFormatter.ofPattern("EEEEE", Locale.ENGLISH)

/** 1420 as "1,420". */
fun whole(value: Double): String = String.format(Locale.US, "%,d", value.roundToInt())

fun oneDecimal(value: Double): String = String.format(Locale.US, "%.1f", value)

/** Grams the way labels print them: "82", "8.4", "0.35". */
fun grams(value: Double): String = when {
    abs(value) >= 20 -> whole(value)
    abs(value) >= 1 || value == 0.0 -> oneDecimal(value).removeSuffix(".0")
    else -> String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')
}

/** 180 g, or 1.2 kg / 1.2 l from a thousand up. */
fun amountText(amount: Double, unit: String): String =
    if (amount >= 1000) "${oneDecimal(amount / 1000).removeSuffix(".0")} ${if (unit == "ml") "l" else "kg"}"
    else "${grams(amount)} $unit"

fun signed(value: Double, text: String): String = (if (value > 0) "+" else if (value < 0) "−" else "") + text

fun shortDate(date: LocalDate): String = date.format(shortDay)

fun longDate(date: LocalDate): String = date.format(fullDate)

fun dates(from: LocalDate, to: LocalDate): String = "${if (from.year == to.year) shortDate(from) else longDate(from)} to ${longDate(to)}"

fun dayTitle(date: LocalDate, today: LocalDate): String = when (date) {
    today -> "Today"
    today.minusDays(1) -> "Yesterday"
    else -> date.format(if (date.year == today.year) shortDay else fullDate)
}

fun weekdayLetter(date: LocalDate): String = date.format(weekday)

fun dayAndMonth(date: LocalDate, today: LocalDate): String = date.format(if (date.year == today.year) dayMonth else fullDate)

/** What people type: "82.4" or "82,4". */
fun parseNumber(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

/** A number as it goes into a text field: no thousands separator, no needless decimals. */
fun editable(value: Double?): String =
    if (value == null) "" else String.format(Locale.US, "%.2f", value).trimEnd('0').trimEnd('.')

fun plural(count: Int, one: String, many: String = one + "s"): String = "$count ${if (count == 1) one else many}"
