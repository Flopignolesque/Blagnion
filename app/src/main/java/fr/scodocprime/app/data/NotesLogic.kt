package fr.scodocprime.app.data

const val FRESH_MS = 5 * 60_000L
const val RETRY_MS = 60_000L

fun shouldRefresh(now: Long, lastCheck: Long, lastAttempt: Long, blocked: Boolean): Boolean =
    !blocked && now - lastCheck !in 0 until FRESH_MS && now - lastAttempt !in 0 until RETRY_MS

fun seenOnPage(events: List<NoteEvent>, semId: String?, m: Module): List<NoteEvent> = events.filter { e ->
    !e.read && e.semId == semId && e.moduleCode == m.code &&
        m.evaluations.any { it.key == e.key && it.note?.value == e.value }
}

fun notesOutsideHistory(r: Releve, events: List<NoteEvent>, semId: String?): List<NewNote> {
    val known = events.filter { it.semId == semId }.map { it.key }.toSet()
    return r.modules
        .flatMap { m -> m.evaluations.filter { it.hasNote && it.key !in known }.map { NewNote(m, it) } }
        .sortedByDescending { it.eval.date ?: "" }
}

fun notesCount(m: Module): String {
    val excused = m.evaluations.count { it.excused }
    val total = m.evaluations.size - excused
    return when {
        total == 0 -> if (excused == 0) "Aucune évaluation" else "Absence excusée"
        m.graded == 0 -> "Pas encore de note"
        m.graded == total -> if (total == 1) "1 note" else "$total notes"
        else -> "${m.graded} note${if (m.graded > 1) "s" else ""} sur $total"
    }
}

data class LatestNotes(val events: List<NoteEvent>, val others: List<NewNote>) {
    val size: Int get() = events.size + others.size
}

fun latestNotes(r: Releve, events: List<NoteEvent>, semId: String?, max: Int = 3): LatestNotes {
    val recent = events.filter { it.semId == semId }.distinctBy { it.key }.take(max)
    return LatestNotes(recent, notesOutsideHistory(r, events, semId).take(max - recent.size))
}

data class AbsTotals(val total: Double?, val injust: Double?) {
    val just: Double? get() = if (total != null && injust != null) (total - injust).coerceAtLeast(0.0) else null
}

fun Releve.absTotals(): AbsTotals {
    val detail = absences.filter { !it.isRetard }.takeIf { absences.isNotEmpty() }
    val total = absTotal.toD() ?: detail?.size?.toDouble()
    val injust = absInjust.toD() ?: detail?.count { !it.justifie }?.toDouble() ?: total?.takeIf { it == 0.0 }
    return AbsTotals(total, injust)
}

fun absUnit(metrique: String): String = when (metrique.trim().trimEnd('.').lowercase()) {
    "1/2 j" -> "Absences comptées en demi-journées"
    "j" -> "Absences comptées en jours"
    "h" -> "Absences comptées en heures"
    else -> "Unité des absences\u00A0: $metrique"
}

fun absWithoutDetail(total: Double?): String = when {
    total == null -> "ScoDoc n'indique pas le nombre d'absences pour ce semestre."
    total > 0 -> "ScoDoc ne donne que les totaux, sans le détail."
    else -> "Aucune absence ce semestre."
}
