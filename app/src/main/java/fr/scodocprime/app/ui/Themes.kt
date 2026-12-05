package fr.scodocprime.app.ui

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import fr.scodocprime.app.R
import java.util.Locale

// =====================================================================
// Modèle
// =====================================================================

/** Style de la pastille qui affiche une note. */
enum class Pill { Default, RedCircle, Terminal, Boxed, Scoreboard, Neon, Mono, Ticker, Weather, Emoji, Roman, Chip, Flower, Glitch, Bevel, PixelBox, Bubble, Gold, Holo }

/** Forme / bordure des cartes. */
enum class CardKind { Rounded, Square, Paper, Strong, Neon, Ticket, Pillow, Term }

/** Fond animé ou décoré derrière l'appli. */
enum class Deco { None, Paper, Matrix, Synth, Grain, Clouds, Casino, Doily, Kawaii, Glitch, Rainbow, Void, Divine, PixelGrid, Aurora, Vapor, Cosmos, Aquarium, Marble, Holo, Hearts, Steam, Footprints }

/** Tous les textes que le thème peut réécrire. */
class Vocab(
    val appTitle: String = "Blagnion",
    val tabs: List<String> = listOf("Accueil", "Notes", "Nouveautés", "Absences"),
    val edtTab: String = "EDT",
    val moyenne: String = "Moyenne générale",
    val rang: String = "Rang",
    val newBadge: String = "NOUVEAU",
    val emptyNews: String = "Aucune nouvelle note pour l'instant. Dès qu'une note tombe, elle apparaît ici et tu reçois une notif.",
    val offline: String = "Pas de connexion au serveur",
    /** Petite phrase sous la moyenne générale (null = rien). */
    val comment: ((Double?) -> String)? = null,
    val notifTitle: (code: String, v: String) -> String = { c, _ -> "Nouvelle note · $c" },
    val notifText: (desc: String, v: String) -> String = { d, v -> "$d : $v/20" },
)

class ThemeSpec(
    val id: String,
    val name: String,
    val emoji: String,
    val goofy: Boolean = false,
    val description: String = "",
    val light: ColorScheme? = null,
    val dark: ColorScheme? = null,
    /** true = toujours sombre, false = toujours clair, null = suit le mode choisi. */
    val force: Boolean? = null,
    val bodyFont: FontFamily? = null,
    val titleFont: FontFamily? = null,
    val fontScale: Float = 1f,
    val pill: Pill = Pill.Default,
    /** Emojis (≥14, ≥10, <10) pour Pill.Emoji. */
    val pillEmojis: Triple<String, String, String> = Triple("✨", "💖", "💀"),
    val card: CardKind = CardKind.Rounded,
    val deco: Deco = Deco.None,
    val vocab: Vocab = Vocab(),
    val upsideDown: Boolean = false,
    /** Couleurs de l'aperçu dans le choix des thèmes. */
    val preview: List<Color>,
)

// =====================================================================
// Polices (libres, voir assets/licenses)
// =====================================================================

private val VT323 = FontFamily(Font(R.font.vt323))
private val PATRICK = FontFamily(Font(R.font.patrick_hand))
private val OLD_STANDARD = FontFamily(Font(R.font.old_standard), Font(R.font.old_standard_bold, FontWeight.Bold))
private val FRAKTUR = FontFamily(Font(R.font.unifraktur))
private val TYPEWRITER = FontFamily(Font(R.font.special_elite))
private val AUDIOWIDE = FontFamily(Font(R.font.audiowide))
private val BEBAS = FontFamily(Font(R.font.bebas_neue))
private val LIMELIGHT = FontFamily(Font(R.font.limelight))
private val PRESS = FontFamily(Font(R.font.press_start))

private fun f(d: Double?) = d?.let { fmt(it) } ?: "?"

// =====================================================================
// Palettes de base
// =====================================================================

/** Thème Normal sans Material You (Android < 12) : palette bleue fixe. */
fun fallbackScheme(dark: Boolean): ColorScheme = if (dark) {
    darkColorScheme(
        primary = Color(0xFFB4C5FF), onPrimary = Color(0xFF1A1A1A), primaryContainer = Color(0xFF173EA8),
        onPrimaryContainer = Color(0xFFB4C5FF), tertiary = Color(0xFFDEBCDF),
    )
} else {
    lightColorScheme(
        primary = Color(0xFF3355CC), onPrimary = Color.White, primaryContainer = Color(0xFFDCE1FF),
        onPrimaryContainer = Color(0xFF3355CC).copy(alpha = 0.9f), tertiary = Color(0xFF7A5279),
    )
}

// =====================================================================
// Schémas des thèmes à collectionner
// =====================================================================

/** Raccourci pour un schéma sombre complet. */
private fun darkS(
    bg: Long, surface: Long, primary: Long, onPrimary: Long, tertiary: Long, onSurface: Long, onVariant: Long,
    container: Long = surface, outline: Long = onVariant, secondary: Long = tertiary,
) = darkColorScheme(
    primary = Color(primary), onPrimary = Color(onPrimary),
    primaryContainer = Color(container), onPrimaryContainer = Color(onSurface),
    secondary = Color(secondary), tertiary = Color(tertiary),
    background = Color(bg), onBackground = Color(onSurface),
    surface = Color(surface), onSurface = Color(onSurface),
    surfaceVariant = Color(container), onSurfaceVariant = Color(onVariant),
    surfaceContainerLowest = Color(bg), surfaceContainerLow = Color(surface),
    surfaceContainer = Color(container), surfaceContainerHigh = Color(container),
    surfaceContainerHighest = Color(container),
    outline = Color(outline), outlineVariant = Color(outline).copy(alpha = 0.5f),
    error = Color(0xFFFF5370), errorContainer = Color(0xFF3B0A12), onErrorContainer = Color(0xFFFFB3BD),
    inverseSurface = Color(onSurface), inverseOnSurface = Color(bg),
)

private fun lightS(
    bg: Long, surface: Long, primary: Long, onPrimary: Long, tertiary: Long, onSurface: Long, onVariant: Long,
    container: Long = surface, outline: Long = onVariant, secondary: Long = tertiary, primaryContainer: Long = container,
) = lightColorScheme(
    primary = Color(primary), onPrimary = Color(onPrimary),
    primaryContainer = Color(primaryContainer), onPrimaryContainer = Color(onSurface),
    secondary = Color(secondary), tertiary = Color(tertiary),
    background = Color(bg), onBackground = Color(onSurface),
    surface = Color(surface), onSurface = Color(onSurface),
    surfaceVariant = Color(container), onSurfaceVariant = Color(onVariant),
    surfaceContainerLowest = Color(surface), surfaceContainerLow = Color(surface),
    surfaceContainer = Color(container), surfaceContainerHigh = Color(container),
    surfaceContainerHighest = Color(container),
    outline = Color(outline), outlineVariant = Color(outline).copy(alpha = 0.4f),
)

private val KAWAII_DARK = darkColorScheme(
    primary = Color(0xFFFF8CC6), onPrimary = Color(0xFF3D0024),
    primaryContainer = Color(0xFF6B1E4C), onPrimaryContainer = Color(0xFFFFD6EC),
    secondary = Color(0xFFC9A3FF), tertiary = Color(0xFF7FE7FF),
    background = Color.Transparent, onBackground = Color(0xFFFFE3F2),
    surface = Color(0xB834102A), onSurface = Color(0xFFFFE3F2),
    surfaceVariant = Color(0xFF2A0A20), onSurfaceVariant = Color(0xFFF5BFDD),
    surfaceContainer = Color(0xD93C1232), surfaceContainerHigh = Color(0xF0461840),
    surfaceContainerHighest = Color(0xD952204A), surfaceContainerLow = Color(0xD934102A),
)

private val KAWAII_LIGHT = lightColorScheme(
    primary = Color(0xFFFF2E93), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFD6EC), onPrimaryContainer = Color(0xFF6B0039),
    secondary = Color(0xFF9B5DE5), tertiary = Color(0xFF00B7F0),
    background = Color.Transparent, onBackground = Color(0xFF4A1030),
    surface = Color(0xB8FFF5FB), onSurface = Color(0xFF4A1030),
    surfaceVariant = Color(0xFFFFE0F0), onSurfaceVariant = Color(0xFF8A3A66),
    surfaceContainer = Color(0xD9FFE6F3), surfaceContainerHigh = Color(0xF2FFDDEE),
    surfaceContainerHighest = Color(0xD9FFD3E9), surfaceContainerLow = Color(0xD9FFEEF7),
)

// =====================================================================
// Registre
// =====================================================================

object Themes {

    private fun base(id: String, name: String, emoji: String, preview: List<Long>) =
        ThemeSpec(id, name, emoji, description = "Le thème de base, aux couleurs de ton téléphone", preview = preview.map { Color(it) })

    val all: List<ThemeSpec> = listOf(
        // ================= Boutique 18+ (option cachée, images importées par l'utilisateur) =================
        ThemeSpec(
            id = "kawaii", name = "Kawaii", emoji = "🎀", goofy = true,
            description = "UwU senpai ✨",
            light = KAWAII_LIGHT, dark = KAWAII_DARK,
            bodyFont = FontFamily.Cursive, titleFont = FontFamily.Cursive,
            pill = Pill.Emoji, pillEmojis = Triple("✨", "💖", "💀"), card = CardKind.Pillow, deco = Deco.Kawaii,
            preview = listOf(Color(0xFFFF2E93), Color(0xFF9B5DE5), Color(0xFF00B7F0)),
            vocab = Vocab(
                appTitle = "Blagnion-chan UwU", tabs = listOf("Accueil~", "Nowotes", "Kyaa~", "Absences (｡•́︿•̀｡)"), edtTab = "Mon planning",
                moyenne = "Ta moyenne-chan ✨ (◕‿◕✿)", rang = "Rang UwU", newBadge = "NYAA NEW ✨",
                emptyNews = "Pas encore de nowote senpai (・ω・)",
                offline = "Nyaa… pas de réseau (╥﹏╥)",
                comment = { m ->
                    when {
                        m == null -> "Nani?! Pas de moyenne (・_・;)"
                        m >= 14 -> "SUGOI SENPAI!!! 💖💖💖"
                        m >= 10 -> "Ganbatte ne~ (ง •̀_•́)ง"
                        else -> "Nyaa… c'est la cata (╥﹏╥)"
                    }
                },
                notifTitle = { c, _ -> "Kyaaa~ nouvelle nowote en $c ✨" },
                notifText = { d, v -> "$d : $v/20 UwU" },
            ),
        ),
        ThemeSpec(
            id = "casino", name = "Casino royal", emoji = "🎰",
            description = "Faites vos jeux",
            dark = darkS(
                bg = 0xFF0C3B22, surface = 0xFF14110D, primary = 0xFFFFC94A, onPrimary = 0xFF2A1A00,
                tertiary = 0xFFD32F2F, onSurface = 0xFFFFF4D6, onVariant = 0xFFE0C98A,
                container = 0xF01A1510, outline = 0xFFC9A13B, secondary = 0xFFD32F2F,
            ),
            force = true, titleFont = LIMELIGHT, bodyFont = FontFamily.Serif,
            pill = Pill.Chip, card = CardKind.Ticket, deco = Deco.Casino,
            preview = listOf(Color(0xFF0C3B22), Color(0xFFFFC94A), Color(0xFFD32F2F)),
            vocab = Vocab(
                appTitle = "CASINO ROYAL", tabs = listOf("Le Hall", "Les Tables", "Jackpots", "Dettes"), edtTab = "Planning",
                moyenne = "Vos gains", rang = "Classement des high rollers", newBadge = "JACKPOT",
                emptyNews = "Aucun gain pour l'instant. La maison vous observe.",
                offline = "Le casino est fermé : pas de réseau",
                comment = { m ->
                    when {
                        m == null -> "Les jeux sont faits, rien ne va plus"
                        m >= 14 -> "🎰 JACKPOT ! La maison perd."
                        m >= 10 -> "🃏 Vous repartez avec votre mise."
                        else -> "💸 La maison gagne toujours."
                    }
                },
                notifTitle = { c, _ -> "🎰 JACKPOT en $c !" },
                notifText = { d, v -> "$d : $v/20 — faites vos jeux" },
            ),
        ),
        ThemeSpec(
            id = "noiror", name = "Noir & or", emoji = "🖤",
            description = "Marbre noir, Art déco et poussière d'or qui suit ton doigt",
            dark = darkS(
                bg = 0xFF0A0A0A, surface = 0xE6121212, primary = 0xFFD4AF37, onPrimary = 0xFF1A1300,
                tertiary = 0xFFF5E6B3, onSurface = 0xFFF5F0E1, onVariant = 0xFFBFAF7F,
                container = 0xE6171717, outline = 0xFFD4AF37, secondary = 0xFFB8860B,
            ),
            force = true, titleFont = LIMELIGHT, bodyFont = OLD_STANDARD,
            pill = Pill.Gold, card = CardKind.Ticket, deco = Deco.Marble,
            preview = listOf(Color(0xFF0A0A0A), Color(0xFFD4AF37)),
            vocab = Vocab(
                appTitle = "Blagnion Privé", tabs = listOf("Salon", "Collection", "Courrier", "Absences"), edtTab = "Agenda",
                moyenne = "Cote de la moyenne", rang = "Rang du cercle", newBadge = "EXCLUSIF",
                emptyNews = "Aucune correspondance, Monsieur ou Madame.", offline = "Le majordome n'a pas pu joindre le serveur",
                comment = { m ->
                    when {
                        m == null -> "Le dossier est en cours d'expertise."
                        m >= 14 -> "Une performance digne des grandes maisons."
                        m >= 10 -> "Respectable. Le cercle approuve."
                        else -> "Une petite baisse de valeur. Rien d'irréversible."
                    }
                },
            ),
        ),
        ThemeSpec(
            id = "aquarium", name = "Aquarium", emoji = "🐠",
            description = "Des poissons qui fuient ton doigt · tape pour les nourrir",
            dark = darkS(
                bg = 0xFF012A4A, surface = 0xCC013A63, primary = 0xFF7FDBFF, onPrimary = 0xFF00243D,
                tertiary = 0xFFFF9F5A, onSurface = 0xFFE8F8FF, onVariant = 0xFFA6D8F0,
                container = 0xCC01497C, outline = 0xFF2A7FB0, secondary = 0xFFFFD166,
            ),
            force = true, pill = Pill.Bubble, card = CardKind.Pillow, deco = Deco.Aquarium,
            preview = listOf(Color(0xFF012A4A), Color(0xFF7FDBFF), Color(0xFFFF9F5A)),
            vocab = Vocab(
                appTitle = "Blagnion Aquarium", tabs = listOf("Récif", "Bancs", "Bulles", "Abysses"), edtTab = "Marées",
                moyenne = "Profondeur moyenne", rang = "Taille du poisson", newBadge = "BLOUP",
                emptyNews = "Rien ne mord pour l'instant 🎣", offline = "Le filtre de l'aquarium est débranché",
                comment = { m ->
                    when {
                        m == null -> "Bloup ?"
                        m >= 14 -> "Gros poisson ! 🐋"
                        m >= 10 -> "Ça nage tranquillement 🐟"
                        else -> "On touche le fond… 🦀"
                    }
                },
                notifTitle = { c, _ -> "🫧 Une bulle remonte : $c" },
                notifText = { d, v -> "$d : $v/20" },
            ),
        ),
        ThemeSpec(
            id = "cosmos", name = "Cosmos", emoji = "🪐",
            description = "Tes UE en orbite autour de ta moyenne · ton doigt courbe l'espace, un tap = supernova",
            dark = darkS(
                bg = 0xFF02030A, surface = 0xCC0C1022, primary = 0xFF9DB4FF, onPrimary = 0xFF07103A,
                tertiary = 0xFFFFB86B, onSurface = 0xFFEEF1FF, onVariant = 0xFF9AA3C7,
                container = 0xCC131A36, outline = 0xFF39426B, secondary = 0xFFFF7EB6,
            ),
            force = true, titleFont = AUDIOWIDE, pill = Pill.Emoji, pillEmojis = Triple("🌟", "🪐", "☄️"),
            card = CardKind.Neon, deco = Deco.Cosmos,
            preview = listOf(Color(0xFF02030A), Color(0xFF9DB4FF), Color(0xFFFFB86B)),
            vocab = Vocab(
                appTitle = "Station Blagnion", tabs = listOf("Orbite", "Planètes", "Signaux", "Trous noirs"), edtTab = "Orbites",
                moyenne = "Masse de la moyenne", rang = "Position dans la galaxie", newBadge = "SIGNAL",
                emptyNews = "Silence radio dans la galaxie.", offline = "Perte de contact avec la Terre",
                comment = { m ->
                    when {
                        m == null -> "Houston, on a un problème."
                        m >= 14 -> "Vitesse de libération atteinte 🚀"
                        m >= 10 -> "Orbite stable autour de la validation."
                        else -> "Attiré par le trou noir du rattrapage…"
                    }
                },
                notifTitle = { c, _ -> "📡 Signal reçu de $c" },
                notifText = { d, v -> "$d : $v/20 (transmission terminée)" },
            ),
        ),
        ThemeSpec(
            id = "arcenciel", name = "Arc-en-ciel", emoji = "🌈",
            description = "Toutes les couleurs à la fois, tout le temps",
            dark = darkS(
                bg = 0xFF0B0B12, surface = 0xCC15151F, primary = 0xFFFFFFFF, onPrimary = 0xFF0B0B12,
                tertiary = 0xFFFF4FD8, onSurface = 0xFFFFFFFF, onVariant = 0xFFD6D6E6,
                container = 0xCC1C1C28, outline = 0xFFFFFFFF, secondary = 0xFF4FD8FF,
            ),
            force = true, pill = Pill.Holo, card = CardKind.Neon, deco = Deco.Rainbow,
            preview = listOf(Color(0xFFFF4F4F), Color(0xFFFFD84F), Color(0xFF4FFF8A), Color(0xFF4FB4FF), Color(0xFFD84FFF)),
            vocab = Vocab(
                appTitle = "✦ Blagnion ✦", newBadge = "✦ NEW ✦",
                comment = { m ->
                    when {
                        m == null -> "Le prisme attend la lumière."
                        m >= 14 -> "Toutes les couleurs te sourient ✦"
                        m >= 10 -> "Un arc-en-ciel après la pluie."
                        else -> "Même les nuages ont des couleurs."
                    }
                },
            ),
        ),
        ThemeSpec(
            id = "neant", name = "Le Néant", emoji = "🕳️",
            description = "Rien. Absolument rien. Ou presque.",
            dark = darkS(
                bg = 0xFF000000, surface = 0xFF000000, primary = 0xFFFFFFFF, onPrimary = 0xFF000000,
                tertiary = 0xFF6E6E6E, onSurface = 0xFFE6E6E6, onVariant = 0xFF7A7A7A,
                container = 0xFF050505, outline = 0xFF2A2A2A,
            ),
            force = true, bodyFont = FontFamily.Serif, titleFont = FontFamily.Serif,
            pill = Pill.Mono, card = CardKind.Paper, deco = Deco.Void,
            preview = listOf(Color(0xFF000000), Color(0xFF1A1A1A)),
            vocab = Vocab(
                appTitle = "·", tabs = listOf("·", "··", "···", "····"), edtTab = "·····",
                moyenne = "moyenne", rang = "rang", newBadge = "·",
                emptyNews = "…", offline = "Le néant ne répond pas.",
                comment = { _ -> "Tout finit par disparaître. Même les rattrapages." },
            ),
        ),
        ThemeSpec(
            id = "divin", name = "Divin", emoji = "👼",
            description = "Les correcteurs t'ont béni",
            light = lightS(
                bg = 0xFFFFFDF5, surface = 0xE6FFFFFF, primary = 0xFFC9A227, onPrimary = 0xFFFFFFFF,
                tertiary = 0xFFE8C766, onSurface = 0xFF3A3020, onVariant = 0xFF8A7A50,
                container = 0xE6FFFBEA, outline = 0xFFE8C766, primaryContainer = 0xFFFFF3CC,
            ),
            force = false, bodyFont = FontFamily.Serif, titleFont = LIMELIGHT,
            pill = Pill.Gold, card = CardKind.Ticket, deco = Deco.Divine,
            preview = listOf(Color(0xFFFFFDF5), Color(0xFFC9A227)),
            vocab = Vocab(
                appTitle = "Blagnion Céleste", tabs = listOf("Paradis", "Tables de la loi", "Révélations", "Péchés"), edtTab = "Calendrier",
                moyenne = "Moyenne bénie", rang = "Place au paradis", newBadge = "RÉVÉLATION",
                emptyNews = "Les cieux sont silencieux.", offline = "Même le ciel n'a pas de réseau ici",
                comment = { m ->
                    when {
                        m == null -> "Les voies des correcteurs sont impénétrables."
                        m >= 14 -> "Alléluia ! Une note divine. 👼"
                        m >= 10 -> "Tu es dans la grâce. Amen."
                        else -> "Repens-toi, et révise."
                    }
                },
            ),
        ),
        ThemeSpec(
            id = "bureau98", name = "Bureau 98", emoji = "🖥️",
            description = "Voulez-vous vraiment afficher vos notes ?",
            light = lightS(
                bg = 0xFF008080, surface = 0xFFC0C0C0, primary = 0xFF000080, onPrimary = 0xFFFFFFFF,
                tertiary = 0xFF1084D0, onSurface = 0xFF000000, onVariant = 0xFF333333,
                container = 0xFFC0C0C0, outline = 0xFF808080, primaryContainer = 0xFFDFDFDF,
            ),
            force = false, pill = Pill.Bevel, card = CardKind.Strong,
            preview = listOf(Color(0xFF008080), Color(0xFF000080), Color(0xFFC0C0C0)),
            vocab = Vocab(
                appTitle = "Blagnion.exe", tabs = listOf("Poste de travail", "Mes documents", "Messagerie", "Corbeille"),
                edtTab = "Calendrier.exe", moyenne = "Propriétés de la moyenne", rang = "Rang (lecture seule)", newBadge = "NOUVEAU.TXT",
                emptyNews = "Aucun nouvel élément. Cliquez sur OK pour continuer.",
                offline = "Le réseau est introuvable. Réessayer / Annuler / Ignorer",
                comment = { m ->
                    when {
                        m == null -> "Une erreur inattendue s'est produite."
                        m >= 14 -> "L'opération s'est terminée avec succès. ✔"
                        m >= 10 -> "Installation terminée. Redémarrage conseillé."
                        else -> "Ce programme va être fermé car il a effectué une opération non conforme."
                    }
                },
                notifTitle = { c, _ -> "📨 Nouveau message : $c" },
                notifText = { d, v -> "$d.doc — $v/20 (1 pièce jointe)" },
            ),
        ),
    )

    private val byId = all.associateBy { it.id }

    fun byId(id: String?): ThemeSpec = byId[id] ?: all.first()
    fun byIdOrNull(id: String?): ThemeSpec? = byId[id]
}
