package fr.scodocprime.app.edt

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.IsoFields

/** Semaine ISO 8601 (portage de betterflop/src/domain/week.ts). */
data class IsoWeek(val year: Int, val week: Int)

enum class DayRef(val code: String) { M("m"), TU("tu"), W("w"), TH("th"), F("f"), SA("sa"), SU("su") }

fun dayRefOf(code: String): DayRef? = DayRef.entries.firstOrNull { it.code == code }

fun isoWeekOf(d: LocalDate): IsoWeek =
    IsoWeek(d.get(IsoFields.WEEK_BASED_YEAR), d.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))

/** Lundi de la semaine 1 (celle qui contient le 4 janvier). */
private fun week1Monday(year: Int): LocalDate {
    val jan4 = LocalDate.of(year, 1, 4)
    return jan4.minusDays((jan4.dayOfWeek.value - 1).toLong())
}

fun dateOf(w: IsoWeek, day: DayRef): LocalDate =
    week1Monday(w.year).plusDays((w.week - 1) * 7L + day.ordinal)

fun addWeeks(w: IsoWeek, n: Int): IsoWeek = isoWeekOf(dateOf(w, DayRef.M).plusWeeks(n.toLong()))

fun weeksInYear(year: Int): Int = isoWeekOf(LocalDate.of(year, 12, 28)).week

/** Le week-end, on affiche déjà la semaine suivante. */
fun displayWeekFor(now: LocalDate): IsoWeek {
    val w = isoWeekOf(now)
    return if (now.dayOfWeek == DayOfWeek.SATURDAY || now.dayOfWeek == DayOfWeek.SUNDAY) addWeeks(w, 1) else w
}

fun weekKey(w: IsoWeek): String = "${w.year}-W${w.week.toString().padStart(2, '0')}"

private val WEEK_KEY = Regex("""^(\d{4})-W(\d{1,2})$""")

fun parseWeekKey(s: String): IsoWeek? {
    val m = WEEK_KEY.matchEntire(s) ?: return null
    val year = m.groupValues[1].toInt()
    val week = m.groupValues[2].toInt()
    if (week < 1 || week > weeksInYear(year)) return null
    return IsoWeek(year, week)
}

fun formatTime(min: Int): String = "${min / 60}h${(min % 60).toString().padStart(2, '0')}"

private fun pad(n: Int) = n.toString().padStart(2, '0')

// Index 0 = lundi (DayOfWeek.value - 1)
private val SHORT_DAYS = listOf("lun.", "mar.", "mer.", "jeu.", "ven.", "sam.", "dim.")
private val LONG_DAYS = listOf("Lundi", "Mardi", "Mercredi", "Jeudi", "Vendredi", "Samedi", "Dimanche")
private val MONTHS = listOf("janvier", "février", "mars", "avril", "mai", "juin", "juillet", "août", "septembre", "octobre", "novembre", "décembre")
private val SHORT_MONTHS = listOf("janv.", "févr.", "mars", "avr.", "mai", "juin", "juil.", "août", "sept.", "oct.", "nov.", "déc.")

/** « mer. 25/11 » */
fun formatDayLabel(d: LocalDate): String = "${SHORT_DAYS[d.dayOfWeek.value - 1]} ${pad(d.dayOfMonth)}/${pad(d.monthValue)}"

/** « Mercredi 25 novembre » */
fun formatLongDay(d: LocalDate): String = "${LONG_DAYS[d.dayOfWeek.value - 1]} ${d.dayOfMonth} ${MONTHS[d.monthValue - 1]}"

/** « Semaine 48 · 23–27 nov. » */
fun formatWeekLabel(w: IsoWeek, lastDay: DayRef = DayRef.F): String {
    val a = dateOf(w, DayRef.M)
    val b = dateOf(w, lastDay)
    val range = if (a.monthValue == b.monthValue) "${a.dayOfMonth}–${b.dayOfMonth} ${SHORT_MONTHS[b.monthValue - 1]}"
    else "${a.dayOfMonth} ${SHORT_MONTHS[a.monthValue - 1]} – ${b.dayOfMonth} ${SHORT_MONTHS[b.monthValue - 1]}"
    return "Semaine ${w.week} · $range"
}
