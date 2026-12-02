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

enum class Rarity(val label: String, val prob: Double, val testProb: Double, val color: Color) {
    COMMUN("Commun", 0.01, 0.08, Color(0xFF9E9E9E)),
    RARE("Rare", 0.001, 0.04, Color(0xFF2F80ED)),
    EPIQUE("Épique", 0.0003, 0.03, Color(0xFF9B51E0)),
    LEGENDAIRE("Légendaire", 0.0001, 0.02, Color(0xFFF2B01E)),
    SECRET("Secret", 0.00001, 0.01, Color(0xFFFF4FD8));

    /** "1 %", "0,1 %", "0,03 %"… */
    val pct: String
        get() {
            val p = prob * 100
            val s = String.format(Locale.FRANCE, "%.2f", p).trimEnd('0').trimEnd(',')
            return "$s %"
        }
}

/** Style de la pastille qui affiche une note. */
enum class Pill { Default, RedCircle, Terminal, Boxed, Scoreboard, Neon, Mono, Ticker, Weather, Emoji, Roman, Chip, Flower, Glitch, Bevel, PixelBox, Bubble, Gold, Holo }

/** Forme / bordure des cartes. */
enum class CardKind { Rounded, Square, Paper, Strong, Neon, Ticket, Pillow, Term }

/** Fond animé ou décoré derrière l'appli. */
enum class Deco { None, Paper, Matrix, Synth, Grain, Clouds, Casino, Doily, Kawaii, Glitch, Rainbow, Void, Divine, PixelGrid, Aurora, Vapor, Cosmos, Aquarium, Marble, Holo, Hearts, Steam, Footprints }

/** Tous les textes que le thème peut réécrire. */
class Vocab(
    val appTitle: String = "ScoDoc Prime",
    val tabs: List<String> = listOf("Accueil", "Notes", "Nouveautés", "Absences"),
    val parisTab: String = "Paris",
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
    /** null = thème de base, toujours disponible. */
    val rarity: Rarity?,
    val goofy: Boolean = false,
    val description: String = "",
    val light: ColorScheme? = null,
    val dark: ColorScheme? = null,
    /** true = toujours sombre, false = toujours clair, null = suit le mode choisi. */
    val force: Boolean? = null,
    /** Pour les thèmes de base : 0 = couleurs du fond d'écran, 1..5 = palettes. */
    val seed: Int = 0,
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
    /** Thème de la boutique (jamais dans le gacha) : prix en Scoins. */
    val shopPrice: Int? = null,
    /** Contenu 18+ : visible seulement si l'option cachée est activée. */
    val nsfw: Boolean = false,
    /** Fond = images importées par l'utilisateur depuis sa galerie (restent sur le téléphone). */
    val userImages: Boolean = false,
    /** Couleurs de l'aperçu dans la collection. */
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

private data class Seed(
    val lp: Long, val lpc: Long, val lt: Long,
    val dp: Long, val dpc: Long, val dt: Long,
)

private val SEEDS = mapOf(
    1 to Seed(0xFF3355CC, 0xFFDCE1FF, 0xFF7A5279, 0xFFB4C5FF, 0xFF173EA8, 0xFFDEBCDF),
    2 to Seed(0xFF6B4EBF, 0xFFE9DDFF, 0xFF984061, 0xFFD0BCFF, 0xFF4F378B, 0xFFFFB0C8),
    3 to Seed(0xFF2E7D4F, 0xFFB2F1C4, 0xFF3B6470, 0xFF96D5A9, 0xFF135235, 0xFFA3CDDA),
    4 to Seed(0xFFB3541E, 0xFFFFDBCB, 0xFF6D5E0F, 0xFFFFB691, 0xFF7D2D00, 0xFFDBC66E),
    5 to Seed(0xFFB0306A, 0xFFFFD9E3, 0xFF7C5635, 0xFFFFB0CA, 0xFF8A1A51, 0xFFF0BC95),
)

fun seededScheme(seed: Int, dark: Boolean): ColorScheme {
    val s = SEEDS[seed] ?: SEEDS.getValue(1)
    return if (dark) {
        darkColorScheme(
            primary = Color(s.dp), onPrimary = Color(0xFF1A1A1A), primaryContainer = Color(s.dpc),
            onPrimaryContainer = Color(s.dp), tertiary = Color(s.dt),
        )
    } else {
        lightColorScheme(
            primary = Color(s.lp), onPrimary = Color.White, primaryContainer = Color(s.lpc),
            onPrimaryContainer = Color(s.lp).copy(alpha = 0.9f), tertiary = Color(s.lt),
        )
    }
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

    private fun base(id: String, name: String, emoji: String, seed: Int, preview: List<Long>) =
        ThemeSpec(id, name, emoji, null, seed = seed, preview = preview.map { Color(it) })

    val all: List<ThemeSpec> = listOf(
        // ---------- De base ----------
        base("auto", "Auto", "🎨", 0, listOf(0xFF6750A4, 0xFF7D5260)),
        base("bleu", "Bleu", "🔵", 1, listOf(0xFF3355CC, 0xFF7A5279)),
        base("violet", "Violet", "🟣", 2, listOf(0xFF6B4EBF, 0xFF984061)),
        base("vert", "Vert", "🟢", 3, listOf(0xFF2E7D4F, 0xFF3B6470)),
        base("orange", "Orange", "🟠", 4, listOf(0xFFB3541E, 0xFF6D5E0F)),
        base("rose", "Rose", "🌸", 5, listOf(0xFFB0306A, 0xFF7C5635)),

        // ---------- Communs ----------
        ThemeSpec(
            id = "copie", name = "Copie corrigée", emoji = "📝", rarity = Rarity.COMMUN,
            description = "Ta copie double, corrigée au stylo rouge",
            light = lightS(
                bg = 0xFFFDFBF3, surface = 0xFFFFFFFF, primary = 0xFFD32F2F, onPrimary = 0xFFFFFFFF,
                tertiary = 0xFF1E4FD6, onSurface = 0xFF1A2A6C, onVariant = 0xFF5464A0,
                container = 0xFFFFFFFF, outline = 0xFF9FB3E6, primaryContainer = 0xFFFFE5E5,
            ),
            force = false, bodyFont = PATRICK, titleFont = PATRICK, fontScale = 1.12f,
            pill = Pill.RedCircle, card = CardKind.Paper, deco = Deco.Paper,
            preview = listOf(Color(0xFFFDFBF3), Color(0xFFD32F2F)),
            vocab = Vocab(
                appTitle = "Copie double", tabs = listOf("Ma copie", "Les notes", "Corrections", "Retards"),
                moyenne = "Note finale", rang = "Classement", newBadge = "CORRIGÉ",
                emptyNews = "Aucune copie rendue pour l'instant.",
                offline = "Le prof n'a pas encore rendu les copies (pas de réseau)",
                comment = { m ->
                    when {
                        m == null -> "Copie blanche ?"
                        m >= 16 -> "Excellent travail ! 👏"
                        m >= 14 -> "Très bien."
                        m >= 12 -> "Bien, continue."
                        m >= 10 -> "Juste. Peut mieux faire."
                        m >= 8 -> "Insuffisant. Revoir le cours."
                        else -> "Hors sujet. Venez me voir."
                    }
                },
                notifTitle = { c, _ -> "Copie rendue · $c" },
                notifText = { d, v -> "$d : $v/20 (voir les annotations en rouge)" },
            ),
        ),
        ThemeSpec(
            id = "terminal", name = "Terminal hacker", emoji = "💻", rarity = Rarity.COMMUN,
            description = "root@scodoc:~$ cat moyenne.txt",
            dark = darkS(
                bg = 0xFF000000, surface = 0xFF050A05, primary = 0xFF33FF66, onPrimary = 0xFF000000,
                tertiary = 0xFF00CC44, onSurface = 0xFF33FF66, onVariant = 0xFF1FAA44,
                container = 0xFF0A140A, outline = 0xFF1F7A3A,
            ),
            force = true, bodyFont = VT323, titleFont = VT323, fontScale = 1.25f,
            pill = Pill.Terminal, card = CardKind.Term, deco = Deco.Matrix,
            preview = listOf(Color(0xFF000000), Color(0xFF33FF66)),
            vocab = Vocab(
                appTitle = "root@scodoc:~$", tabs = listOf("~/home", "~/notes", "~/logs", "~/abs"),
                moyenne = "> cat moyenne.txt", rang = "rank", newBadge = "[NEW]",
                emptyNews = "$ tail -f notes.log\n(aucune entrée)",
                offline = "ERR_CONNECTION_REFUSED : serveur injoignable",
                comment = { m ->
                    if (m != null && m >= 10) "[OK] semestre_valide.sh terminé (exit 0)"
                    else "[ERREUR] segmentation fault dans le semestre (core dumped)"
                },
                notifTitle = { c, _ -> "[notif] new_grade --module $c" },
                notifText = { d, v -> "$d = $v/20 [exit 0]" },
            ),
        ),
        ThemeSpec(
            id = "journal", name = "Journal", emoji = "📰", rarity = Rarity.COMMUN,
            description = "Tes notes font la une",
            light = lightS(
                bg = 0xFFF2EEE3, surface = 0xFFFAF7EF, primary = 0xFF111111, onPrimary = 0xFFFFFFFF,
                tertiary = 0xFF8B0000, onSurface = 0xFF111111, onVariant = 0xFF4A4A4A,
                container = 0xFFFAF7EF, outline = 0xFF111111, primaryContainer = 0xFFE5DFD0,
            ),
            force = false, bodyFont = OLD_STANDARD, titleFont = FRAKTUR,
            pill = Pill.Boxed, card = CardKind.Strong,
            preview = listOf(Color(0xFFF2EEE3), Color(0xFF111111)),
            vocab = Vocab(
                appTitle = "Le Petit Scodocien", tabs = listOf("À la une", "Économie", "Brèves", "Faits divers"),
                moyenne = "EXCLUSIF — Moyenne générale", rang = "Classement", newBadge = "FLASH",
                emptyNews = "Rien à signaler. La rédaction s'ennuie.",
                offline = "Grève des rotatives : pas de connexion",
                comment = { m ->
                    when {
                        m == null -> "Mystère autour de la moyenne de l'étudiant"
                        m >= 14 -> "« Un étudiant brillant fait sensation », titre la presse"
                        m >= 10 -> "Semestre : la situation se stabilise, selon nos sources"
                        else -> "CRISE : le semestre en péril, l'opposition réclame un rattrapage"
                    }
                },
                notifTitle = { c, _ -> "ÉDITION SPÉCIALE · $c" },
                notifText = { d, v -> "« $d » : l'étudiant décroche $v/20" },
            ),
        ),
        ThemeSpec(
            id = "sport", name = "Commentateur sportif", emoji = "📣", rarity = Rarity.COMMUN, goofy = true,
            description = "ET C'EST UN 15 !!!",
            dark = darkS(
                bg = 0xFF0B1F0E, surface = 0xFF12301A, primary = 0xFF00E676, onPrimary = 0xFF00210B,
                tertiary = 0xFFFFEA00, onSurface = 0xFFFFFFFF, onVariant = 0xFFB9E8C4,
                container = 0xFF173D21, outline = 0xFF2E7D45,
            ),
            force = true, titleFont = BEBAS, fontScale = 1.05f,
            pill = Pill.Scoreboard, card = CardKind.Square,
            preview = listOf(Color(0xFF0B1F0E), Color(0xFFFFEA00)),
            vocab = Vocab(
                appTitle = "LIGUE DES NOTES", tabs = listOf("Stade", "Matchs", "Direct", "Cartons"),
                moyenne = "SCORE FINAL", rang = "Classement", newBadge = "BUT !",
                emptyNews = "Le match n'a pas encore commencé. Les joueurs s'échauffent.",
                offline = "Coupure du direct : pas de réseau",
                comment = { m ->
                    when {
                        m == null -> "LE SUSPENSE EST INSOUTENABLE"
                        m >= 14 -> "QUELLE PERFORMANCE !!! LA FOULE EST EN DÉLIRE !!!"
                        m >= 10 -> "MATCH SOLIDE, ON VALIDE LA QUALIF !"
                        else -> "CARTON ROUGE… LE STADE EST SILENCIEUX"
                    }
                },
                notifTitle = { _, v -> "⚽ ET C'EST UN $v !!!" },
                notifText = { d, _ -> "$d : INCROYABLE ACTION, LA FOULE EN DÉLIRE !" },
            ),
        ),
        ThemeSpec(
            id = "mamie", name = "Mamie", emoji = "👵", rarity = Rarity.COMMUN, goofy = true,
            description = "Tu veux une part de gâteau ?",
            light = lightS(
                bg = 0xFFFFF6EA, surface = 0xFFFFFDF7, primary = 0xFF9C4F7A, onPrimary = 0xFFFFFFFF,
                tertiary = 0xFF6D8B4F, onSurface = 0xFF4A3B33, onVariant = 0xFF7D6A5E,
                container = 0xFFFFF2F6, outline = 0xFFD9B8C8, primaryContainer = 0xFFFFE1EE,
            ),
            force = false, bodyFont = FontFamily.Serif, titleFont = FontFamily.Serif, fontScale = 1.15f,
            pill = Pill.Flower, card = CardKind.Pillow, deco = Deco.Doily,
            preview = listOf(Color(0xFFFFF6EA), Color(0xFF9C4F7A)),
            vocab = Vocab(
                appTitle = "Chez Mamie", tabs = listOf("Accueil", "Tes notes", "Nouvelles", "Absences"),
                moyenne = "Ta moyenne, mon poussin", rang = "Ton rang (c'est pas grave)", newBadge = "TOUT CHAUD",
                emptyNews = "Pas de nouvelles, bonnes nouvelles mon chéri.",
                offline = "Mamie n'arrive pas à se connecter à l'internet",
                comment = { m ->
                    when {
                        m == null -> "Tu me montres tes notes quand tu passes ?"
                        m >= 14 -> "Oh mais c'est formidable ! Je vais le dire à tout le monde au marché."
                        m >= 10 -> "C'est très bien mon petit. Tu veux une part de gâteau ?"
                        else -> "C'est pas grave, l'important c'est la santé. Tu manges assez ?"
                    }
                },
                notifTitle = { _, _ -> "Mamie a vu ta note 👵" },
                notifText = { d, v -> "$v/20 en « $d » ! Rappelle-moi quand tu peux, bisous" },
            ),
        ),

        // ---------- Rares ----------
        ThemeSpec(
            id = "synthwave", name = "Synthwave", emoji = "🌆", rarity = Rarity.RARE,
            description = "Néons, soleil rayé et grille rétro",
            dark = darkS(
                bg = 0xFF14002B, surface = 0xFF1E0040, primary = 0xFFFF2BD6, onPrimary = 0xFF14002B,
                tertiary = 0xFF00E5FF, onSurface = 0xFFF8E6FF, onVariant = 0xFFB59CFF,
                container = 0xE6240048, outline = 0xFFFF2BD6, secondary = 0xFFFFB86C,
            ),
            force = true, titleFont = AUDIOWIDE,
            pill = Pill.Neon, card = CardKind.Neon, deco = Deco.Synth,
            preview = listOf(Color(0xFF14002B), Color(0xFFFF2BD6), Color(0xFF00E5FF)),
            vocab = Vocab(
                appTitle = "SCODOC 2084", tabs = listOf("HOME", "GRADES", "SIGNALS", "MISSING"),
                moyenne = "MOYENNE // OUTRUN", rang = "RANK", newBadge = "NEW WAVE",
                emptyNews = "NO SIGNAL… waiting for transmission",
                offline = "SIGNAL LOST // pas de réseau",
                comment = { m ->
                    when {
                        m == null -> "LOADING…"
                        m >= 14 -> "MAXIMUM OVERDRIVE ▲"
                        m >= 10 -> "CRUISING SPEED ▶"
                        else -> "SYSTEM FAILURE ▼"
                    }
                },
                notifTitle = { c, _ -> "◢ NEW SIGNAL ◣ $c" },
                notifText = { d, v -> "$d >> $v/20" },
            ),
        ),
        ThemeSpec(
            id = "noir", name = "Film noir", emoji = "🕵️", rarity = Rarity.RARE,
            description = "Il pleuvait sur la ville…",
            dark = darkS(
                bg = 0xFF0D0D0D, surface = 0xFF171717, primary = 0xFFE8E8E8, onPrimary = 0xFF0D0D0D,
                tertiary = 0xFF8C8C8C, onSurface = 0xFFEDEDED, onVariant = 0xFFA8A8A8,
                container = 0xFF1C1C1C, outline = 0xFF5C5C5C,
            ),
            force = true, bodyFont = TYPEWRITER, titleFont = TYPEWRITER,
            pill = Pill.Mono, card = CardKind.Square, deco = Deco.Grain,
            preview = listOf(Color(0xFF0D0D0D), Color(0xFFE8E8E8)),
            vocab = Vocab(
                appTitle = "Affaire n°20", tabs = listOf("Le bureau", "Les dossiers", "Les indics", "Les alibis"),
                moyenne = "Le verdict", rang = "Ma place dans la combine", newBadge = "INDICE",
                emptyNews = "Rien. Le téléphone ne sonne plus depuis des jours.",
                offline = "La ligne est coupée. Quelqu'un ne veut pas que je sache.",
                comment = { m ->
                    when {
                        m == null -> "Le dossier était vide. Trop vide."
                        m >= 14 -> "Pour une fois, la ville m'a souri."
                        m >= 10 -> "J'avais survécu. Pour l'instant."
                        else -> "Il pleuvait sur la ville. Ça sentait le rattrapage."
                    }
                },
                notifTitle = { _, _ -> "Un nouveau dossier sur mon bureau…" },
                notifText = { d, v -> "$d. $v sur 20. Je relève le col de mon imper." },
            ),
        ),
        ThemeSpec(
            id = "trader", name = "Trader", emoji = "📈", rarity = Rarity.RARE, goofy = true,
            description = "Tes notes cotées en bourse",
            dark = darkS(
                bg = 0xFF0B0E11, surface = 0xFF151A21, primary = 0xFF00C087, onPrimary = 0xFF00140D,
                tertiary = 0xFFF6465D, onSurface = 0xFFEAECEF, onVariant = 0xFF848E9C,
                container = 0xFF1B2129, outline = 0xFF2B3139, secondary = 0xFFF0B90B,
            ),
            force = true, bodyFont = FontFamily.Monospace, titleFont = FontFamily.Monospace,
            pill = Pill.Ticker, card = CardKind.Square,
            preview = listOf(Color(0xFF0B0E11), Color(0xFF00C087), Color(0xFFF6465D)),
            vocab = Vocab(
                appTitle = "SCODOC EXCHANGE", tabs = listOf("Portefeuille", "Marchés", "Flash", "Pertes"),
                moyenne = "Valeur du portefeuille", rang = "Classement Forbes", newBadge = "IPO",
                emptyNews = "Marché calme. Aucune cotation aujourd'hui.",
                offline = "Marchés fermés : pas de connexion",
                comment = { m ->
                    when {
                        m == null -> "Cotation suspendue"
                        m >= 14 -> "📈 BULL RUN — to the moon 🚀"
                        m >= 10 -> "📊 Marché stable, on HODL"
                        else -> "📉 KRACH. Vendez tout."
                    }
                },
                notifTitle = { c, _ -> "📈 $c : nouvelle cotation" },
                notifText = { d, v -> "$d clôture à $v/20" },
            ),
        ),
        ThemeSpec(
            id = "meteo", name = "Météo des notes", emoji = "🌦️", rarity = Rarity.RARE, goofy = true,
            description = "Risque de rattrapage : 70 %",
            light = lightS(
                bg = 0xFFDDEFFC, surface = 0xFFFFFFFF, primary = 0xFF1E88E5, onPrimary = 0xFFFFFFFF,
                tertiary = 0xFFFFB300, onSurface = 0xFF0D2C4A, onVariant = 0xFF4A6B8A,
                container = 0xFFF2F8FE, outline = 0xFF9CC4E8, primaryContainer = 0xFFCFE6FB,
            ),
            dark = darkS(
                bg = 0xFF0A1A2B, surface = 0xFF12263D, primary = 0xFF64B5F6, onPrimary = 0xFF002A4A,
                tertiary = 0xFFFFCA28, onSurface = 0xFFE3F2FD, onVariant = 0xFF9FC3E6,
                container = 0xFF173050, outline = 0xFF2E5680,
            ),
            pill = Pill.Weather, card = CardKind.Pillow, deco = Deco.Clouds,
            preview = listOf(Color(0xFF64B5F6), Color(0xFFFFB300)),
            vocab = Vocab(
                appTitle = "Météo des notes", tabs = listOf("Prévisions", "Régions", "Alertes", "Vigilance"),
                moyenne = "Température moyenne", rang = "Classement des villes", newBadge = "ALERTE",
                emptyNews = "Ciel dégagé : aucune note annoncée.",
                offline = "Station météo hors ligne",
                comment = { m ->
                    when {
                        m == null -> "Prévisions indisponibles 🌫️"
                        m >= 14 -> "Grand soleil sur tout le semestre ☀️"
                        m >= 10 -> "Éclaircies, quelques nuages en fin de période ⛅"
                        else -> "Vigilance orange : risque de rattrapage 70 % ⛈️"
                    }
                },
                notifTitle = { c, _ -> "🌦️ Bulletin spécial : $c" },
                notifText = { d, v -> "$d : $v/20 attendu sur la région" },
            ),
        ),
        ThemeSpec(
            id = "linkedin", name = "LinkedIn-core", emoji = "💼", rarity = Rarity.RARE, goofy = true,
            description = "Ravi d'annoncer mon 12/20 🙏",
            light = lightS(
                bg = 0xFFF3F2EF, surface = 0xFFFFFFFF, primary = 0xFF0A66C2, onPrimary = 0xFFFFFFFF,
                tertiary = 0xFF057642, onSurface = 0xFF191919, onVariant = 0xFF666666,
                container = 0xFFFFFFFF, outline = 0xFFD6D6D6, primaryContainer = 0xFFDCEBFA,
            ),
            dark = darkS(
                bg = 0xFF000000, surface = 0xFF1B1F23, primary = 0xFF70B5F9, onPrimary = 0xFF00213D,
                tertiary = 0xFF6EC68A, onSurface = 0xFFE9E9E9, onVariant = 0xFFA8A8A8,
                container = 0xFF1B1F23, outline = 0xFF38434F,
            ),
            pill = Pill.Emoji, pillEmojis = Triple("🚀", "👏", "📚"), card = CardKind.Square,
            preview = listOf(Color(0xFF0A66C2), Color(0xFFF3F2EF)),
            vocab = Vocab(
                appTitle = "ScoDoc Premium", tabs = listOf("Accueil", "Mon réseau", "Notifications", "Gap year"),
                moyenne = "Ma moyenne (#OpenToWork)", rang = "Top Voice", newBadge = "#NEW",
                emptyNews = "Aucune notification. Personne n'a vu votre profil cette semaine.",
                offline = "Votre réseau est hors ligne (comme vos recruteurs)",
                comment = { m ->
                    when {
                        m == null -> "En recherche active d'une moyenne 🔍"
                        m >= 14 -> "Ravi d'annoncer mon ${f(m)}/20 🙏 Humble et reconnaissant. #Excellence #Growth"
                        m >= 10 -> "Un ${f(m)}/20 n'est pas un échec, c'est une leçon de leadership. 🧵 1/12"
                        else -> "J'ai eu ${f(m)}/20. Voici 5 choses que ça m'a apprises sur le B2B. 👇"
                    }
                },
                notifTitle = { _, _ -> "🔔 Votre note a été vue par 1 recruteur" },
                notifText = { d, v -> "$d : $v/20. Félicitez-vous !" },
            ),
        ),
        ThemeSpec(
            id = "genz", name = "Gen Z", emoji = "💅", rarity = Rarity.RARE, goofy = true,
            description = "no cap c'est fire 🔥",
            light = lightS(
                bg = 0xFFF6F1FF, surface = 0xFFFFFFFF, primary = 0xFF7B2FF7, onPrimary = 0xFFFFFFFF,
                tertiary = 0xFF00C2A8, onSurface = 0xFF1E0B3D, onVariant = 0xFF6A5A8A,
                container = 0xFFFFFFFF, outline = 0xFFD9C8FF, primaryContainer = 0xFFEBDDFF,
            ),
            dark = darkS(
                bg = 0xFF120526, surface = 0xFF1D0B3A, primary = 0xFFC39BFF, onPrimary = 0xFF2A0060,
                tertiary = 0xFF4DF0D6, onSurface = 0xFFF2EAFF, onVariant = 0xFFB9A8DA,
                container = 0xFF261249, outline = 0xFF4B2F80,
            ),
            pill = Pill.Emoji, pillEmojis = Triple("🔥", "💅", "💀"), card = CardKind.Pillow,
            preview = listOf(Color(0xFF7B2FF7), Color(0xFF00C2A8)),
            vocab = Vocab(
                appTitle = "scodoc (real)", tabs = listOf("for you", "les notes", "tea ☕", "ghosting"),
                moyenne = "ta moyenne fr fr", rang = "ton rang no cap", newBadge = "IT'S GIVING",
                emptyNews = "c'est calme… trop calme 👀",
                offline = "le wifi nous a ghost 💀",
                comment = { m ->
                    when {
                        m == null -> "on attend, c'est un vibe check"
                        m >= 14 -> "no cap c'est fire 🔥 main character energy"
                        m >= 10 -> "c'est mid mais on valide 💅"
                        else -> "c'est pas très slay bestie 💀"
                    }
                },
                notifTitle = { _, _ -> "bestie t'as une note 👀" },
                notifText = { d, v -> "$d → $v/20, on en parle ?" },
            ),
        ),

        // ---------- Épiques ----------
        ThemeSpec(
            id = "philo", name = "Philosophe", emoji = "🏛️", rarity = Rarity.EPIQUE, goofy = true,
            description = "La note existe-t-elle sans le correcteur ?",
            light = lightS(
                bg = 0xFFF3EDE2, surface = 0xFFFBF7EF, primary = 0xFF5D4037, onPrimary = 0xFFFFFFFF,
                tertiary = 0xFF6A1B9A, onSurface = 0xFF2E241F, onVariant = 0xFF6D5D52,
                container = 0xFFFBF7EF, outline = 0xFFBCAA94, primaryContainer = 0xFFEADFCF,
            ),
            force = false, bodyFont = FontFamily.Serif, titleFont = FontFamily.Serif,
            pill = Pill.Roman, card = CardKind.Paper,
            preview = listOf(Color(0xFFF3EDE2), Color(0xFF5D4037)),
            vocab = Vocab(
                appTitle = "Critique de la note pure", tabs = listOf("L'Être", "Les Notes", "Le Devenir", "Le Néant"),
                moyenne = "La moyenne existe-t-elle ?", rang = "Le rang (construction sociale)", newBadge = "ÉPIPHANIE",
                emptyNews = "Aucune note. Ou bien la note est-elle l'absence elle-même ?",
                offline = "Le réseau est absent, comme le sens de l'existence",
                comment = { m ->
                    when {
                        m == null -> "Ce dont on ne peut parler, il faut le taire."
                        m >=14 -> "Je note, donc je suis."
                        m >=10 -> "La moyenne n'est qu'une ombre sur le mur de la caverne."
                        else -> "L'enfer, c'est les autres (surtout les correcteurs)."
                    }
                },
                notifTitle = { _, _ -> "Une note est apparue. Mais l'était-elle déjà ?" },
                notifText = { d, v -> "$d : $v/20. Qu'est-ce que cela dit de nous ?" },
            ),
        ),
        ThemeSpec(
            id = "kawaii", name = "Kawaii", emoji = "🎀", rarity = Rarity.EPIQUE, goofy = true,
            description = "UwU senpai ✨",
            light = KAWAII_LIGHT, dark = KAWAII_DARK,
            bodyFont = FontFamily.Cursive, titleFont = FontFamily.Cursive,
            pill = Pill.Emoji, pillEmojis = Triple("✨", "💖", "💀"), card = CardKind.Pillow, deco = Deco.Kawaii,
            preview = listOf(Color(0xFFFF2E93), Color(0xFF9B5DE5), Color(0xFF00B7F0)),
            vocab = Vocab(
                appTitle = "ScoDoc-chan UwU", tabs = listOf("Accueil~", "Nowotes", "Kyaa~", "Absences (｡•́︿•̀｡)"),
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

        // ---------- Légendaires ----------
        ThemeSpec(
            id = "casino", name = "Casino royal", emoji = "🎰", rarity = Rarity.EPIQUE,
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
                appTitle = "CASINO ROYAL", tabs = listOf("Le Hall", "Les Tables", "Jackpots", "Dettes"),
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
            id = "glitch", name = "Glitch", emoji = "👾", rarity = Rarity.EPIQUE, goofy = true,
            description = "L'appli a l'air de bugger. Ou pas.",
            dark = darkS(
                bg = 0xFF07070B, surface = 0xFF101018, primary = 0xFFFF2BD6, onPrimary = 0xFF07070B,
                tertiary = 0xFF00F0FF, onSurface = 0xFFF2F2F7, onVariant = 0xFF9EA3B5,
                container = 0xE6141420, outline = 0xFF00F0FF, secondary = 0xFF00F0FF,
            ),
            force = true, bodyFont = FontFamily.Monospace, titleFont = FontFamily.Monospace,
            pill = Pill.Glitch, card = CardKind.Neon, deco = Deco.Glitch,
            preview = listOf(Color(0xFF07070B), Color(0xFFFF2BD6), Color(0xFF00F0FF)),
            vocab = Vocab(
                appTitle = "ScoD̷oc P̸rime", tabs = listOf("Accueil.exe", "N0tes", "Nouveaut€s", "Abs3nces"),
                moyenne = "M0YENNE_GÉNÉRALE.dat", rang = "R4NG", newBadge = "NEW_ENTRY",
                emptyNews = "ERREUR 404 : nouveautés introuvables",
                offline = "ERREUR 418 : je suis une théière (pas de réseau)",
                comment = { m ->
                    when {
                        m == null -> "NullPointerException : moyenne introuvable"
                        m >= 14 -> "SYSTÈME STABLE ▓▓▓▓▓▓▓▓ 100 %"
                        m >= 10 -> "S̷Y̸S̶T̵È̷M̶E̴ ̴O̷K̸ (probablement)"
                        else -> "FATAL ERROR : semestre.corrupted"
                    }
                },
                notifTitle = { c, _ -> "⚠ GLITCH DÉTECTÉ · $c" },
                notifText = { d, v -> "$d : $v/20 [données corrompues… ou pas]" },
            ),
        ),

        // ================= Secrets (ultra rares, « ??? » tant qu'ils ne sont pas trouvés) =================
        ThemeSpec(
            id = "arcenciel", name = "Arc-en-ciel", emoji = "🌈", rarity = Rarity.SECRET,
            description = "Toutes les couleurs à la fois, tout le temps",
            dark = darkS(
                bg = 0xFF0B0B12, surface = 0xCC15151F, primary = 0xFFFFFFFF, onPrimary = 0xFF0B0B12,
                tertiary = 0xFFFF4FD8, onSurface = 0xFFFFFFFF, onVariant = 0xFFD6D6E6,
                container = 0xCC1C1C28, outline = 0xFFFFFFFF, secondary = 0xFF4FD8FF,
            ),
            force = true, pill = Pill.Holo, card = CardKind.Neon, deco = Deco.Rainbow,
            preview = listOf(Color(0xFFFF4F4F), Color(0xFFFFD84F), Color(0xFF4FFF8A), Color(0xFF4FB4FF), Color(0xFFD84FFF)),
            vocab = Vocab(
                appTitle = "✦ ScoDoc Prime ✦", newBadge = "✦ NEW ✦",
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
            id = "neant", name = "Le Néant", emoji = "🕳️", rarity = Rarity.SECRET,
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
                appTitle = "·", tabs = listOf("·", "··", "···", "····"), parisTab = "∅",
                moyenne = "moyenne", rang = "rang", newBadge = "·",
                emptyNews = "…", offline = "Le néant ne répond pas.",
                comment = { _ -> "Tout finit par disparaître. Même les rattrapages." },
            ),
        ),
        ThemeSpec(
            id = "divin", name = "Divin", emoji = "👼", rarity = Rarity.SECRET,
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
                appTitle = "ScoDoc Céleste", tabs = listOf("Paradis", "Tables de la loi", "Révélations", "Péchés"), parisTab = "Offrandes",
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

        // ================= Boutique (exclusifs, achetables en Scoins) =================
        ThemeSpec(
            id = "bureau98", name = "Bureau 98", emoji = "🖥️", rarity = Rarity.EPIQUE, shopPrice = 150,
            description = "Voulez-vous vraiment afficher vos notes ?",
            light = lightS(
                bg = 0xFF008080, surface = 0xFFC0C0C0, primary = 0xFF000080, onPrimary = 0xFFFFFFFF,
                tertiary = 0xFF1084D0, onSurface = 0xFF000000, onVariant = 0xFF333333,
                container = 0xFFC0C0C0, outline = 0xFF808080, primaryContainer = 0xFFDFDFDF,
            ),
            force = false, pill = Pill.Bevel, card = CardKind.Strong,
            preview = listOf(Color(0xFF008080), Color(0xFF000080), Color(0xFFC0C0C0)),
            vocab = Vocab(
                appTitle = "ScoDoc Prime.exe", tabs = listOf("Poste de travail", "Mes documents", "Messagerie", "Corbeille"),
                parisTab = "Démineur", moyenne = "Propriétés de la moyenne", rang = "Rang (lecture seule)", newBadge = "NOUVEAU.TXT",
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
        ThemeSpec(
            id = "pixel", name = "Pixel console", emoji = "🕹️", rarity = Rarity.EPIQUE, shopPrice = 150,
            description = "4 nuances de vert, 8 bits de nostalgie",
            light = lightS(
                bg = 0xFF9BBC0F, surface = 0xFF8BAC0F, primary = 0xFF0F380F, onPrimary = 0xFF9BBC0F,
                tertiary = 0xFF306230, onSurface = 0xFF0F380F, onVariant = 0xFF306230,
                container = 0xFF8BAC0F, outline = 0xFF0F380F, primaryContainer = 0xFF8BAC0F,
            ),
            force = false, bodyFont = PRESS, titleFont = PRESS, fontScale = 0.72f,
            pill = Pill.PixelBox, card = CardKind.Strong, deco = Deco.PixelGrid,
            preview = listOf(Color(0xFF9BBC0F), Color(0xFF0F380F)),
            vocab = Vocab(
                appTitle = "SCODOC QUEST", tabs = listOf("MONDE 1", "INVENTAIRE", "QUÊTES", "PIÈGES"), parisTab = "ARCADE",
                moyenne = "POINTS DE VIE", rang = "HIGH SCORE", newBadge = "1UP",
                emptyNews = "AUCUNE QUÊTE. APPUIE SUR START.", offline = "NO SIGNAL — INSERT COIN",
                comment = { m ->
                    when {
                        m == null -> "PRESS START"
                        m >= 14 -> "★ NIVEAU TERMINÉ ★"
                        m >= 10 -> "CHECKPOINT ATTEINT"
                        else -> "GAME OVER — CONTINUE ? 9…8…7…"
                    }
                },
                notifTitle = { c, _ -> "★ OBJET OBTENU : $c ★" },
                notifText = { d, v -> "$d : $v/20 PTS" },
            ),
        ),
        ThemeSpec(
            id = "aurore", name = "Aurore boréale", emoji = "🌌", rarity = Rarity.EPIQUE, shopPrice = 150,
            description = "Des rubans de lumière dansent au-dessus de tes notes",
            dark = darkS(
                bg = 0xFF050B1A, surface = 0xCC0B1630, primary = 0xFF5CFFC8, onPrimary = 0xFF002B1F,
                tertiary = 0xFFB18CFF, onSurface = 0xFFE6F7FF, onVariant = 0xFF9FB7D6,
                container = 0xCC10203D, outline = 0xFF3A5F8F, secondary = 0xFF6EC8FF,
            ),
            force = true, pill = Pill.Neon, card = CardKind.Neon, deco = Deco.Aurora,
            preview = listOf(Color(0xFF050B1A), Color(0xFF5CFFC8), Color(0xFFB18CFF)),
            vocab = Vocab(
                appTitle = "ScoDoc Prime", tabs = listOf("Ciel", "Étoiles", "Lueurs", "Nuits blanches"), parisTab = "Paris",
                moyenne = "Moyenne sous les étoiles", rang = "Constellation", newBadge = "LUEUR",
                comment = { m ->
                    when {
                        m == null -> "Le ciel est couvert ce soir."
                        m >= 14 -> "Une aurore rare illumine ton semestre."
                        m >= 10 -> "Ciel dégagé, quelques lueurs à l'horizon."
                        else -> "Nuit polaire… le jour finira par revenir."
                    }
                },
            ),
        ),
        ThemeSpec(
            id = "vaporwave", name = "Vaporwave", emoji = "🌴", rarity = Rarity.EPIQUE, shopPrice = 150,
            description = "ＡＥＳＴＨＥＴＩＣ",
            dark = darkS(
                bg = 0xFF2B1055, surface = 0xCC3A1670, primary = 0xFFFF71CE, onPrimary = 0xFF2B1055,
                tertiary = 0xFF01CDFE, onSurface = 0xFFFFFBFF, onVariant = 0xFFB967FF,
                container = 0xCC40197A, outline = 0xFF05FFA1, secondary = 0xFFFFFB96,
            ),
            force = true, bodyFont = FontFamily.Monospace, titleFont = FontFamily.Monospace,
            pill = Pill.Neon, card = CardKind.Neon, deco = Deco.Vapor,
            preview = listOf(Color(0xFFFF71CE), Color(0xFF01CDFE), Color(0xFFB967FF)),
            vocab = Vocab(
                appTitle = "ＳＣＯＤＯＣ　ＰＲＩＭＥ", tabs = listOf("ＨＯＭＥ", "ＮＯＴＥＳ", "ＮＥＷＳ", "ＡＢＳ"), parisTab = "ＰＡＲＩＳ",
                moyenne = "ｍｏｙｅｎｎｅ　ｇｅｎｅｒａｌｅ", rang = "ＲＡＮＧ", newBadge = "ＮＥＷ",
                comment = { m ->
                    when {
                        m == null -> "ｎｏ　ｓｉｇｎａｌ"
                        m >= 14 -> "ｅｓｔｈｅｔｉｑｕｅ　ｐａｒｆａｉｔｅ　🌴"
                        m >= 10 -> "ｃｈｉｌｌ　ｖｉｂｅｓ　ｏｎｌｙ"
                        else -> "ｓａｄ　ｂｏｉ　ｈｏｕｒｓ"
                    }
                },
            ),
        ),
        ThemeSpec(
            id = "cosmos", name = "Cosmos", emoji = "🪐", rarity = Rarity.LEGENDAIRE, shopPrice = 400,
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
                appTitle = "Station ScoDoc", tabs = listOf("Orbite", "Planètes", "Signaux", "Trous noirs"), parisTab = "Paris",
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
            id = "aquarium", name = "Aquarium", emoji = "🐠", rarity = Rarity.LEGENDAIRE, shopPrice = 400,
            description = "Des poissons qui fuient ton doigt · tape pour les nourrir",
            dark = darkS(
                bg = 0xFF012A4A, surface = 0xCC013A63, primary = 0xFF7FDBFF, onPrimary = 0xFF00243D,
                tertiary = 0xFFFF9F5A, onSurface = 0xFFE8F8FF, onVariant = 0xFFA6D8F0,
                container = 0xCC01497C, outline = 0xFF2A7FB0, secondary = 0xFFFFD166,
            ),
            force = true, pill = Pill.Bubble, card = CardKind.Pillow, deco = Deco.Aquarium,
            preview = listOf(Color(0xFF012A4A), Color(0xFF7FDBFF), Color(0xFFFF9F5A)),
            vocab = Vocab(
                appTitle = "ScoDoc Aquarium", tabs = listOf("Récif", "Bancs", "Bulles", "Abysses"), parisTab = "Pêche",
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
            id = "noiror", name = "Noir & or", emoji = "🖤", rarity = Rarity.LEGENDAIRE, shopPrice = 400,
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
                appTitle = "ScoDoc Privé", tabs = listOf("Salon", "Collection", "Courrier", "Absences"), parisTab = "Salon privé",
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
            id = "hologramme", name = "Hologramme", emoji = "💿", rarity = Rarity.LEGENDAIRE, shopPrice = 400,
            description = "Chaque carte devient une carte holo : le reflet suit ton doigt, la moyenne pivote en 3D",
            dark = darkS(
                bg = 0xFF0D0D14, surface = 0xB31A1A26, primary = 0xFFE0E0FF, onPrimary = 0xFF101020,
                tertiary = 0xFFFFC2F0, onSurface = 0xFFFFFFFF, onVariant = 0xFFC9C9E6,
                container = 0xB3202030, outline = 0xFFE0E0FF, secondary = 0xFFB2FFF2,
            ),
            force = true, pill = Pill.Holo, card = CardKind.Neon, deco = Deco.Holo,
            preview = listOf(Color(0xFFFFC2F0), Color(0xFFB2FFF2), Color(0xFFE0E0FF)),
            vocab = Vocab(
                appTitle = "ScoDoc Prime ✧", newBadge = "✧ NEW",
                comment = { m ->
                    when {
                        m == null -> "Projection en cours…"
                        m >= 14 -> "✧ Éclat maximal ✧"
                        m >= 10 -> "Reflets stables"
                        else -> "Signal holographique faible"
                    }
                },
            ),
        ),

        // ================= Boutique 18+ (option cachée, images importées par l'utilisateur) =================
        ThemeSpec(
            id = "hentai", name = "Hentai", emoji = "💕", rarity = Rarity.LEGENDAIRE, shopPrice = 400, nsfw = true, userImages = true,
            description = "Senpai… ne regarde pas mes notes comme ça~",
            dark = darkS(
                bg = 0xFF1A0614, surface = 0xB32A0B22, primary = 0xFFFF5FA2, onPrimary = 0xFF3A0020,
                tertiary = 0xFFB86BFF, onSurface = 0xFFFFE6F2, onVariant = 0xFFF2A6CC,
                container = 0xB33A1030, outline = 0xFFFF5FA2, secondary = 0xFFB86BFF,
            ),
            force = true, bodyFont = FontFamily.Cursive, titleFont = FontFamily.Cursive,
            pill = Pill.Emoji, pillEmojis = Triple("💕", "😳", "💔"), card = CardKind.Pillow, deco = Deco.Hearts,
            preview = listOf(Color(0xFFFF5FA2), Color(0xFFB86BFF)),
            vocab = Vocab(
                appTitle = "ScoDoc-senpai~", tabs = listOf("Ma chambre", "Mes secrets", "Mots doux", "Fugues"), parisTab = "Jeux interdits",
                moyenne = "Ta moyenne… elle est si grande~ (⁄ ⁄>⁄ ▽ ⁄<⁄ ⁄)", rang = "Rang dans mon cœur", newBadge = "KYAAA~",
                emptyNews = "Pas encore de note… je t'attends, senpai~", offline = "Le réseau me fuit… comme toi, senpai (｡•́︿•̀｡)",
                comment = { m ->
                    when {
                        m == null -> "N-ne me fixe pas comme ça… (〃▽〃)"
                        m >= 14 -> "S-sugoi… tu m'impressionnes tellement, senpai~ 💕"
                        m >= 10 -> "Hmm~ pas mal… mais je sais que tu peux aller plus loin 😳"
                        else -> "Baka ! Tu vas devoir te faire pardonner… 💔"
                    }
                },
                notifTitle = { c, _ -> "💕 Senpai, une note t'attend en $c…" },
                notifText = { d, v -> "$d : $v/20… viens voir vite~" },
            ),
        ),
        ThemeSpec(
            id = "armpit", name = "Armpit", emoji = "💦", rarity = Rarity.LEGENDAIRE, shopPrice = 400, nsfw = true, userImages = true,
            description = "Pour les connaisseurs des creux bien chauds",
            dark = darkS(
                bg = 0xFF1C1512, surface = 0xB32A201B, primary = 0xFFFFB38A, onPrimary = 0xFF3A1A08,
                tertiary = 0xFF9FD8FF, onSurface = 0xFFFFEFE6, onVariant = 0xFFE6C3B0,
                container = 0xB3352820, outline = 0xFFFFB38A, secondary = 0xFF9FD8FF,
            ),
            force = true, pill = Pill.Emoji, pillEmojis = Triple("💦", "🧼", "🥵"), card = CardKind.Pillow, deco = Deco.Steam,
            preview = listOf(Color(0xFFFFB38A), Color(0xFF9FD8FF)),
            vocab = Vocab(
                appTitle = "ScoDoc Moite", tabs = listOf("L'aisselle", "Les creux", "Les effluves", "Le déo oublié"), parisTab = "Paris humides",
                moyenne = "Taux de transpiration académique", rang = "Classement des aisselles", newBadge = "TOUT CHAUD",
                emptyNews = "Rien de neuf… lève un peu le bras ?", offline = "Pas de réseau, juste une légère moiteur",
                comment = { m ->
                    when {
                        m == null -> "Bras levés, on attend les résultats…"
                        m >= 14 -> "Cette note mérite qu'on lève les bras bien haut 🥵"
                        m >= 10 -> "Une moyenne tiède et légèrement humide 💦"
                        else -> "Ça sent le stress… et le rattrapage 🧼"
                    }
                },
                notifTitle = { _, _ -> "💦 Ça transpire : nouvelle note" },
                notifText = { d, v -> "$d : $v/20… lève les bras pour fêter ça" },
            ),
        ),
        ThemeSpec(
            id = "feet", name = "Feet lover", emoji = "🦶", rarity = Rarity.LEGENDAIRE, shopPrice = 400, nsfw = true, userImages = true,
            description = "Tes notes, aussi belles que des orteils vernis",
            light = lightS(
                bg = 0xFFFFF0EC, surface = 0xB3FFF8F5, primary = 0xFFD9627A, onPrimary = 0xFFFFFFFF,
                tertiary = 0xFFB07A5A, onSurface = 0xFF4A2A2E, onVariant = 0xFF8A5A62,
                container = 0xB3FFE6E0, outline = 0xFFE9A3AF, primaryContainer = 0xFFFFDDE3,
            ),
            force = false, bodyFont = FontFamily.Serif, titleFont = FontFamily.Serif,
            pill = Pill.Emoji, pillEmojis = Triple("👣", "🦶", "🧦"), card = CardKind.Pillow, deco = Deco.Footprints,
            preview = listOf(Color(0xFFFFF0EC), Color(0xFFD9627A)),
            vocab = Vocab(
                appTitle = "ScoDoc Petons", tabs = listOf("Les petons", "Les orteils", "Les traces", "Pieds nus"), parisTab = "Paris pieds nus",
                moyenne = "Pointure de ta moyenne", rang = "Classement des voûtes plantaires", newBadge = "TOUT FRAIS",
                emptyNews = "Aucune trace de pas pour l'instant 👣", offline = "Le réseau a pris ses jambes à son cou",
                comment = { m ->
                    when {
                        m == null -> "On attend… en se massant les orteils."
                        m >= 14 -> "Ce ${f(m)} est aussi beau que des orteils fraîchement vernis 🦶✨"
                        m >= 10 -> "Une moyenne douce comme une voûte plantaire 👣"
                        else -> "Aïe… ça sent la chaussette du rattrapage 🧦"
                    }
                },
                notifTitle = { _, _ -> "👣 Une nouvelle trace de pas…" },
                notifText = { d, v -> "$d : $v/20, à croquer jusqu'au bout des orteils" },
            ),
        ),
    )

    val gacha: List<ThemeSpec> = all.filter { it.rarity != null && it.shopPrice == null }
    val shop: List<ThemeSpec> = all.filter { it.shopPrice != null }
    val baseThemes: List<ThemeSpec> = all.filter { it.rarity == null }
    private val byId = all.associateBy { it.id }

    fun byId(id: String?): ThemeSpec = byId[id] ?: all.first()
    fun byIdOrNull(id: String?): ThemeSpec? = byId[id]
}
