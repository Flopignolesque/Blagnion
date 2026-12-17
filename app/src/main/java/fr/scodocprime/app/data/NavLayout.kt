package fr.scodocprime.app.data

enum class NavItem(val id: String) {
    Home("home"), Notes("notes"), Edt("edt"), Mail("mail"), Absences("absences"), Iris("iris"), News("news"), Settings("settings"), Exams("exams"),
    Simulator("simulator"), Menu("menu"),
}

sealed interface NavSlot {
    val index: Int

    data class Bar(override val index: Int) : NavSlot
    data class Grid(override val index: Int) : NavSlot
}

data class NavLayout(val bar: List<NavItem>, val cells: List<NavItem?>) {
    val grid: List<NavItem> get() = cells.filterNotNull()

    fun move(item: NavItem, to: NavSlot): NavLayout = when (to) {
        is NavSlot.Bar -> toBar(item, to.index)
        is NavSlot.Grid -> toGrid(item, to.index)
    }

    private fun toBar(item: NavItem, index: Int): NavLayout {
        if (item !in bar && bar.size >= MAX_BAR) {
            val covered = bar.getOrNull(index) ?: return this
            if (covered == NavItem.Home) return this
            return of(bar.map { if (it == covered) item else it }, cells.map { if (it == item) covered else it })
        }
        val rest = bar - item
        val at = index.coerceIn(0, rest.size)
        return of(rest.take(at) + item + rest.drop(at), cells.map { if (it == item) null else it })
    }

    private fun toGrid(item: NavItem, index: Int): NavLayout {
        if (item == NavItem.Home || index < 0) return this
        val from = cells.indexOf(item)
        if (from == index) return this
        val out = cells.toMutableList()
        while (out.size <= index) out += null
        val covered = out[index]
        out[index] = item
        if (from >= 0) out[from] = covered
        else if (covered != null) {
            val free = out.indexOfFirst { it == null }
            if (free >= 0) out[free] = covered else out += covered
        }
        return of(bar - item, out)
    }

    fun serialize(): String = bar.joinToString(",") { it.id } + "|" + cells.joinToString(",") { it?.id ?: "" }

    companion object {
        const val MAX_BAR = 4
        private const val MAX_CELLS = 60

        private fun of(bar: List<NavItem>, cells: List<NavItem?>) = NavLayout(bar, cells.dropLastWhile { it == null })

        val DEFAULT = NavLayout(
            listOf(NavItem.Home, NavItem.Notes, NavItem.Edt, NavItem.Mail),
            listOf(NavItem.Absences, NavItem.Iris, NavItem.News, NavItem.Settings, NavItem.Exams, NavItem.Simulator, NavItem.Menu),
        )

        fun parse(s: String?): NavLayout {
            if (s == null || '|' !in s) return DEFAULT
            fun item(id: String) = NavItem.entries.firstOrNull { it.id == id.trim() }
            val wanted = s.substringBefore('|').split(',').mapNotNull { item(it) }.distinct()
            val bar = (if (NavItem.Home in wanted) wanted else listOf(NavItem.Home) + wanted)
                .let { l -> if (l.indexOf(NavItem.Home) >= MAX_BAR) listOf(NavItem.Home) + (l - NavItem.Home) else l }
                .take(MAX_BAR)
            val used = bar.toHashSet()
            val cells = s.substringAfter('|').split(',').take(MAX_CELLS).map { id -> item(id)?.takeIf { used.add(it) } }.toMutableList()
            for (missing in wanted + NavItem.entries) if (used.add(missing)) {
                val free = cells.indexOfFirst { it == null }
                if (free >= 0) cells[free] = missing else cells += missing
            }
            return of(bar, cells)
        }
    }
}
