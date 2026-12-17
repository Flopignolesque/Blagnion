package fr.scodocprime.app.data

enum class NavItem(val id: String) {
    Home("home"), Notes("notes"), Edt("edt"), Mail("mail"), Absences("absences"), Iris("iris"), News("news"), Settings("settings"), Exams("exams"),
}

sealed interface NavSlot {
    val index: Int

    data class Bar(override val index: Int) : NavSlot
    data class Grid(override val index: Int) : NavSlot
}

data class NavLayout(val bar: List<NavItem>, val grid: List<NavItem>) {
    fun move(item: NavItem, to: NavSlot): NavLayout = when (to) {
        is NavSlot.Bar -> toBar(item, to.index)
        is NavSlot.Grid -> toGrid(item, to.index)
    }

    private fun toBar(item: NavItem, index: Int): NavLayout {
        if (item !in bar && bar.size >= MAX_BAR) {
            val covered = bar.getOrNull(index) ?: return this
            if (covered == NavItem.Home) return this
            return NavLayout(bar.map { if (it == covered) item else it }, grid.map { if (it == item) covered else it })
        }
        val rest = bar - item
        val at = index.coerceIn(0, rest.size)
        return NavLayout(rest.take(at) + item + rest.drop(at), grid - item)
    }

    private fun toGrid(item: NavItem, index: Int): NavLayout {
        if (item == NavItem.Home) return this
        val rest = grid - item
        val at = index.coerceIn(0, rest.size)
        return NavLayout(bar - item, rest.take(at) + item + rest.drop(at))
    }

    fun serialize(): String = bar.joinToString(",") { it.id } + "|" + grid.joinToString(",") { it.id }

    companion object {
        const val MAX_BAR = 4

        val DEFAULT = NavLayout(
            listOf(NavItem.Home, NavItem.Notes, NavItem.Edt, NavItem.Mail),
            listOf(NavItem.Absences, NavItem.Iris, NavItem.News, NavItem.Settings, NavItem.Exams),
        )

        fun parse(s: String?): NavLayout {
            if (s == null || '|' !in s) return DEFAULT
            fun items(part: String) = part.split(',').mapNotNull { id -> NavItem.entries.firstOrNull { it.id == id.trim() } }
            val wanted = items(s.substringBefore('|')).distinct()
            val bar = (if (NavItem.Home in wanted) wanted else listOf(NavItem.Home) + wanted)
                .let { l -> if (l.indexOf(NavItem.Home) >= MAX_BAR) listOf(NavItem.Home) + (l - NavItem.Home) else l }
                .take(MAX_BAR)
            val grid = (wanted + items(s.substringAfter('|')) + NavItem.entries).distinct() - bar.toSet()
            return NavLayout(bar, grid)
        }
    }
}
