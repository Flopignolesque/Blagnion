package fr.scodocprime.app.data

import fr.scodocprime.app.data.NavItem.Absences
import fr.scodocprime.app.data.NavItem.Edt
import fr.scodocprime.app.data.NavItem.Exams
import fr.scodocprime.app.data.NavItem.Home
import fr.scodocprime.app.data.NavItem.Iris
import fr.scodocprime.app.data.NavItem.Mail
import fr.scodocprime.app.data.NavItem.News
import fr.scodocprime.app.data.NavItem.Notes
import fr.scodocprime.app.data.NavItem.Settings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NavLayoutTest {
    private val d = NavLayout.DEFAULT

    @Test fun reordersInsideTheBar() {
        assertEquals(listOf(Notes, Edt, Mail, Home), d.move(Home, NavSlot.Bar(3)).bar)
        assertEquals(listOf(Mail, Home, Notes, Edt), d.move(Mail, NavSlot.Bar(0)).bar)
        assertEquals(d, d.move(Edt, NavSlot.Bar(2)))
    }

    @Test fun fullBarSwapsWithTheCoveredIcon() {
        val l = d.move(Iris, NavSlot.Bar(1))
        assertEquals(listOf(Home, Iris, Edt, Mail), l.bar)
        assertEquals(listOf(Absences, Notes, News, Settings, Exams), l.grid)
    }

    @Test fun homeStaysInTheBar() {
        assertEquals(d, d.move(Home, NavSlot.Grid(0)))
        assertEquals(d, d.move(Iris, NavSlot.Bar(0)))
    }

    @Test fun removedIconLandsWhereItIsDropped() {
        val l = d.move(Mail, NavSlot.Grid(1))
        assertEquals(listOf(Home, Notes, Edt), l.bar)
        assertEquals(listOf(Absences, Mail, Iris, News, Settings, Exams), l.grid)
        assertEquals(Mail, d.move(Mail, NavSlot.Grid(99)).grid.last())
        assertEquals(listOf(Home, Absences, Notes, Edt), l.move(Absences, NavSlot.Bar(1)).bar)
    }

    @Test fun reordersInsideTheGrid() {
        assertEquals(listOf(Iris, News, Absences, Settings, Exams), d.move(Absences, NavSlot.Grid(2)).grid)
    }

    @Test fun everyMoveKeepsEveryIconOnce() {
        val seen = hashSetOf(d)
        val todo = ArrayDeque(listOf(d))
        while (todo.isNotEmpty() && seen.size < 3000) {
            val l = todo.removeFirst()
            for (item in NavItem.entries) for (i in 0..8) for (slot in listOf(NavSlot.Bar(i), NavSlot.Grid(i))) {
                val n = l.move(item, slot)
                assertEquals(NavItem.entries.toSet(), (n.bar + n.grid).toSet())
                assertEquals(NavItem.entries.size, n.bar.size + n.grid.size)
                assertTrue(Home in n.bar && n.bar.size <= NavLayout.MAX_BAR)
                if (seen.add(n)) todo += n
            }
        }
    }

    @Test fun savedLayoutSurvivesAndRepairs() {
        val l = d.move(Mail, NavSlot.Grid(0)).move(Home, NavSlot.Bar(2))
        assertEquals(l, NavLayout.parse(l.serialize()))
        assertEquals(d, NavLayout.parse(null))
        assertEquals(d, NavLayout.parse("n'importe quoi"))
        assertEquals(Exams, NavLayout.parse("home,notes,edt,mail|iris,absences,news,settings").grid.last())
        val fixed = NavLayout.parse("notes,notes,inconnu,edt,mail,iris,home|")
        assertEquals(listOf(Home, Notes, Edt, Mail), fixed.bar)
        assertEquals(NavItem.entries.toSet(), (fixed.bar + fixed.grid).toSet())
    }
}
