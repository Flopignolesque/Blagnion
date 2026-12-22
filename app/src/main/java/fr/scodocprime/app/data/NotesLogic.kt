package fr.scodocprime.app.data

const val FRESH_MS = 5 * 60_000L
const val RETRY_MS = 60_000L

fun shouldRefresh(now: Long, lastCheck: Long, lastAttempt: Long, blocked: Boolean): Boolean =
    !blocked && now - lastCheck !in 0 until FRESH_MS && now - lastAttempt !in 0 until RETRY_MS

fun seenOnPage(events: List<NoteEvent>, semId: String?, m: Module): List<NoteEvent> = events.filter { e ->
    !e.read && e.semId == semId && e.moduleCode == m.code &&
        m.evaluations.any { it.key == e.key && it.note?.value == e.value }
}
