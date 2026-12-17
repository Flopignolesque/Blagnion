package fr.scodocprime.app.data

import fr.scodocprime.app.data.NavItem.Absences
import fr.scodocprime.app.data.NavItem.Edt
import fr.scodocprime.app.data.NavItem.Exams
import fr.scodocprime.app.data.NavItem.Home
import fr.scodocprime.app.data.NavItem.Iris
import fr.scodocprime.app.data.NavItem.Mail
import fr.scodocprime.app.data.NavItem.News
import fr.scodocprime.app.data.NavItem.Menu
import fr.scodocprime.app.data.NavItem.Notes
import fr.scodocprime.app.data.NavItem.Settings
import fr.scodocprime.app.data.NavItem.Simulator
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
        assertEquals(listOf(Absences, Notes, News, Settings, Exams, Simulator, Menu), l.grid)
    }

    @Test fun homeStaysInTheBar() {
        assertEquals(d, d.move(Home, NavSlot.Grid(0)))
        assertEquals(d, d.move(Iris, NavSlot.Bar(0)))
    }

    @Test fun removedIconLandsWhereItIsDropped() {
        val far = d.move(Mail, NavSlot.Grid(19))
        assertEquals(listOf(Home, Notes, Edt), far.bar)
        assertEquals(19, far.cells.indexOf(Mail))
        assertEquals(d.cells, far.cells.take(7))
        val onIris = d.move(Mail, NavSlot.Grid(1))
        assertEquals(listOf(Absences, Mail, News, Settings, Exams, Simulator, Menu, Iris), onIris.cells)
        assertEquals(listOf(Home, Absences, Notes, Edt), onIris.move(Absences, NavSlot.Bar(1)).bar)
    }

    @Test fun iconsCanStayApart() {
        val l = d.move(Iris, NavSlot.Grid(15))
        assertEquals(listOf(Absences, null, News, Settings, Exams), l.cells.take(5))
        assertEquals(15, l.cells.indexOf(Iris))
        assertEquals(l, NavLayout.parse(l.serialize()))
        val swapped = l.move(Absences, NavSlot.Grid(15))
        assertEquals(0 to 15, swapped.cells.indexOf(Iris) to swapped.cells.indexOf(Absences))
        assertEquals(d, l.move(Iris, NavSlot.Grid(1)))
    }

    @Test fun everyMoveKeepsEveryIconOnce() {
        val seen = hashSetOf(d)
        val todo = ArrayDeque(listOf(d))
        while (todo.isNotEmpty() && seen.size < 3000) {
            val l = todo.removeFirst()
            for (item in NavItem.entries) for (i in listOf(0, 1, 3, 5, 11)) for (slot in listOf(NavSlot.Bar(i), NavSlot.Grid(i))) {
                val n = l.move(item, slot)
                assertEquals(NavItem.entries.toSet(), (n.bar + n.grid).toSet())
                assertEquals(NavItem.entries.size, n.bar.size + n.grid.size)
                assertTrue(Home in n.bar && n.bar.size <= NavLayout.MAX_BAR)
                if (seen.add(n)) todo += n
            }
        }
    }

    @Test fun savedLayoutSurvivesAndRepairs() {
        val l = d.move(Mail, NavSlot.Grid(7)).move(Home, NavSlot.Bar(2))
        assertEquals(l, NavLayout.parse(l.serialize()))
        assertEquals(d, NavLayout.parse(null))
        assertEquals(d, NavLayout.parse("n'importe quoi"))
        assertEquals(listOf(Exams, Simulator, Menu), NavLayout.parse("home,notes,edt,mail|iris,absences,news,settings").grid.takeLast(3))
        assertEquals(d, NavLayout.parse("home,notes,edt,mail|absences,iris,news,settings,exams"))
        assertEquals(listOf(Iris, null, Absences), NavLayout.parse("home,notes,edt,mail|iris,,absences,news,settings,exams,simulator,menu").let { it.copy(cells = it.cells.take(3)) }.cells)
        val fixed = NavLayout.parse("notes,notes,inconnu,edt,mail,iris,home|")
        assertEquals(listOf(Home, Notes, Edt, Mail), fixed.bar)
        assertEquals(NavItem.entries.toSet(), (fixed.bar + fixed.grid).toSet())
    }
}
