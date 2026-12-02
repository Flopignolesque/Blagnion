package fr.scodocprime.app.ui

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/** Icône de l'appli selon le thème équipé (un activity-alias par thème, généré). */
object IconAliases {
    val ids = listOf("auto", "bleu", "violet", "vert", "orange", "rose", "copie", "terminal", "journal", "sport", "mamie", "synthwave", "noir", "trader", "meteo", "linkedin", "genz", "philo", "kawaii", "casino", "glitch", "arcenciel", "neant", "divin", "bureau98", "pixel", "aurore", "vaporwave", "cosmos", "aquarium", "noiror", "hologramme")

    private fun name(ctx: Context, id: String) = ComponentName(ctx.packageName, "${ctx.packageName}.icon.$id")

    /** Thèmes 18+ (et inconnus) : icône normale, par discrétion. */
    fun aliasFor(themeId: String): String = if (themeId in ids && !Themes.byId(themeId).nsfw) themeId else "auto"

    /** Active l'icône du thème et désactive les autres. À appeler quand on quitte l'appli. */
    fun apply(ctx: Context, themeId: String) {
        val target = aliasFor(themeId)
        val pm = ctx.packageManager
        val current = ids.firstOrNull { pm.getComponentEnabledSetting(name(ctx, it)).let { s ->
            s == PackageManager.COMPONENT_ENABLED_STATE_ENABLED || (s == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && it == "auto")
        } }
        if (current == target) return
        pm.setComponentEnabledSetting(name(ctx, target), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        for (id in ids) if (id != target) {
            pm.setComponentEnabledSetting(name(ctx, id), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }
}
