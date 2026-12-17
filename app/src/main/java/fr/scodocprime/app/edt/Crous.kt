package fr.scodocprime.app.edt

import java.time.LocalDate

const val CROUS_URL = "https://www.crous-toulouse.fr/restaurant/resto-u-blagnac/"
const val CROUS_RESTAURANT = "Resto U' Blagnac"

data class MenuSection(val title: String, val items: List<String>)
data class Meal(val title: String, val sections: List<MenuSection>, val subjectToChange: Boolean)
data class DayMenu(val date: LocalDate, val meals: List<Meal>)

private val NAMED = mapOf(
    "amp" to "&", "quot" to "\"", "apos" to "'", "lt" to "<", "gt" to ">", "nbsp" to " ", "rsquo" to "’", "lsquo" to "‘", "laquo" to "«", "raquo" to "»",
    "eacute" to "é", "egrave" to "è", "ecirc" to "ê", "euml" to "ë", "agrave" to "à", "acirc" to "â", "auml" to "ä", "ccedil" to "ç",
    "icirc" to "î", "iuml" to "ï", "ocirc" to "ô", "ouml" to "ö", "ucirc" to "û", "ugrave" to "ù", "uuml" to "ü", "oelig" to "œ",
    "Eacute" to "É", "Egrave" to "È", "Ecirc" to "Ê", "Agrave" to "À", "Ccedil" to "Ç", "OElig" to "Œ",
)

private val ENTITY = Regex("&(#x[0-9a-f]+|#\\d+|[a-z]+);", RegexOption.IGNORE_CASE)

private fun decode(s: String): String = ENTITY.replace(s) { m ->
    val e = m.groupValues[1]
    if (e[0] == '#') {
        val cp = if (e[1] == 'x' || e[1] == 'X') e.substring(2).toInt(16) else e.substring(1).toInt()
        String(Character.toChars(cp))
    } else NAMED[e] ?: m.value
}

private val TAG = Regex("<[^>]*>")
private val SPACES = Regex("\\s+")
private fun text(html: String) = decode(html.replace(TAG, " ")).replace(SPACES, " ").trim()

private val SECTION_NAMES = mapOf("ENTREES" to "Entrées", "ENTRÉES" to "Entrées", "MENU TRADITIONNEL" to "Menu traditionnel", "DESSERTS" to "Desserts")

private fun sectionTitle(raw: String): String {
    val t = raw.trim()
    SECTION_NAMES[t.uppercase()]?.let { return it }
    return t.take(1).uppercase() + t.drop(1).lowercase()
}

private val RESERVE = Regex("sous r[ée]serve", RegexOption.IGNORE_CASE)
private val DATE = Regex("""datetime="(\d{4}-\d{2}-\d{2})"""")
private val MEAL_TITLE = Regex("""<h4 class="meal_title">([\s\S]*?)</h4>""")
private val FOODIES = Regex("""<ul class="meal_foodies">([\s\S]*)</ul>""")
private val SECTION = Regex("""<li>([^<]*)<ul>([\s\S]*?)</ul>\s*</li>""")
private val ITEM = Regex("""<li>([\s\S]*?)</li>""")
private val STAR = Regex("""^\*\s*""")

fun parseCrousMenu(html: String): List<DayMenu> {
    val days = mutableListOf<DayMenu>()
    for (block in html.split("<div class=\"menu\">").drop(1)) {
        val date = DATE.find(block)?.groupValues?.get(1)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: continue
        val meals = mutableListOf<Meal>()
        for (mealHtml in block.split("<div class=\"meal\">").drop(1)) {
            val title = text(MEAL_TITLE.find(mealHtml)?.groupValues?.get(1) ?: "Repas")
            val foodies = FOODIES.find(mealHtml)?.groupValues?.get(1) ?: ""
            val sections = mutableListOf<MenuSection>()
            var subjectToChange = false
            for (m in SECTION.findAll(foodies)) {
                val items = mutableListOf<String>()
                for (it in ITEM.findAll(m.groupValues[2])) {
                    val t = text(it.groupValues[1]).replace(STAR, "")
                    if (t.isEmpty()) continue
                    if (RESERVE.containsMatchIn(t)) subjectToChange = true else items += t
                }
                if (items.isNotEmpty()) sections += MenuSection(sectionTitle(decode(m.groupValues[1])), items)
            }
            if (sections.isNotEmpty()) meals += Meal(title, sections, subjectToChange)
        }
        if (meals.isNotEmpty()) days += DayMenu(date, meals)
    }
    return days
}

enum class MenuCourse(val label: String) { Starters("Entrées"), Mains("Plats"), Desserts("Desserts") }

private val STARTER = Regex("entr[ée]e", RegexOption.IGNORE_CASE)
private val DESSERT = Regex("dessert", RegexOption.IGNORE_CASE)

fun menuRows(meal: Meal): List<Pair<MenuCourse, List<MenuSection>>> {
    val by = meal.sections.groupBy {
        when {
            STARTER.containsMatchIn(it.title) -> MenuCourse.Starters
            DESSERT.containsMatchIn(it.title) -> MenuCourse.Desserts
            else -> MenuCourse.Mains
        }
    }
    return MenuCourse.entries.map { it to (by[it] ?: emptyList()) }
}

fun menuWeekDays(menu: List<DayMenu>, week: IsoWeek): List<DayRef> =
    DayRef.entries.filter { d -> d.ordinal < 5 || menu.any { it.date == dateOf(week, d) } }

fun stepMenuDay(menu: List<DayMenu>, date: LocalDate, step: Int): LocalDate {
    var d = date.plusDays(step.toLong())
    while (d.dayOfWeek.value > 5 && menu.none { it.date == d }) d = d.plusDays(step.toLong())
    return d
}

fun nextMenuDay(menu: List<DayMenu>, date: LocalDate): LocalDate? = menu.map { it.date }.filter { it > date }.minOrNull()
