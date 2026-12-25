package fr.scodocprime.app.edt

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.IsoFields

data class IsoWeek(val year: Int, val week: Int)

enum class DayRef(val code: String) { M("m"), TU("tu"), W("w"), TH("th"), F("f"), SA("sa"), SU("su") }

fun dayRefOf(code: String): DayRef? = DayRef.entries.firstOrNull { it.code == code }

fun isoWeekOf(d: LocalDate): IsoWeek =
    IsoWeek(d.get(IsoFields.WEEK_BASED_YEAR), d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))

private fun week1Monday(year: Int): LocalDate {
    val jan4 = LocalDate.of(year, 1, 4)
    return jan4.minusDays((jan4.dayOfWeek.value - 1).toLong())
}

fun dateOf(w: IsoWeek, day: DayRef): LocalDate =
    week1Monday(w.year).plusDays((w.week - 1) * 7L + day.ordinal)

fun addWeeks(w: IsoWeek, n: Int): IsoWeek = isoWeekOf(dateOf(w, DayRef.M).plusWeeks(n.toLong()))

fun displayWeekFor(now: LocalDate): IsoWeek {
    val w = isoWeekOf(now)
    return if (now.dayOfWeek == DayOfWeek.SATURDAY || now.dayOfWeek == DayOfWeek.SUNDAY) addWeeks(w, 1) else w
}

fun formatTime(min: Int): String = "${min / 60}h${(min % 60).toString().padStart(2, '0')}"

private val LONG_DAYS = listOf("Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche")
private val MONTHS = listOf("janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre")
private val SHORT_MONTHS = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")

private fun dayNumber(d: LocalDate) = if (d.dayOfMonth == 1) "1er" else "${d.dayOfMonth}"

fun formatLongDay(d: LocalDate): String = "${LONG_DAYS[d.dayOfWeek.value - 1]} ${dayNumber(d)} ${MONTHS[d.monthValue - 1]}"

fun formatWeekLabel(w: IsoWeek, lastDay: DayRef = DayRef.F): String {
    val a = dateOf(w, DayRef.M)
    val b = dateOf(w, lastDay)
    val range = if (a.monthValue == b.monthValue) "${dayNumber(a)}–${b.dayOfMonth} ${SHORT_MONTHS[b.monthValue - 1]}"
    else "${a.dayOfMonth} ${SHORT_MONTHS[a.monthValue - 1]} – ${dayNumber(b)} ${SHORT_MONTHS[b.monthValue - 1]}"
    return "Semaine ${w.week} · $range"
}
