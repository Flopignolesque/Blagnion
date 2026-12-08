# Regénère web/public/js/themes-data.js depuis l'appli (ui/Themes.kt + ui/Style2.kt) :
#   python3 web/scripts/extract-themes.py > /tmp/t.json && node web/scripts/write-themes.mjs /tmp/t.json
# Données seulement : couleurs, vocabulaire, textes des écrans, décor. Les textes « {code} {desc} {v} » sont des modèles.
import json, re, sys

UI = "app/src/main/java/fr/scodocprime/app/ui/"
src = open(UI + "Themes.kt").read()
style = open(UI + "Style2.kt").read()


def blocks(body, head):
    """Blocs `head(...)` de premier niveau, parenthèses équilibrées."""
    out, i = [], 0
    while True:
        j = body.find(head + "(", i)
        if j < 0:
            return out
        depth, k = 0, j + len(head)
        while True:
            c = body[k]
            if c == "(":
                depth += 1
            elif c == ")":
                depth -= 1
                if depth == 0:
                    break
            elif c == '"':  # chaîne : on saute son contenu
                k += 1
                while body[k] != '"':
                    k += 2 if body[k] == "\\" else 1
            k += 1
        out.append(body[j : k + 1])
        i = k + 1


def s(pat, b, d=None):
    m = re.search(pat, b, re.S)
    return m.group(1) if m else d


def hexc(v):
    v = v.upper()
    a, rgb = v[:2], v[2:]
    return "#" + rgb + ("" if a == "FF" else a)


def kt_str(t):
    """Chaîne Kotlin → modèle : $c → {code}, $d → {desc}, $v → {v}."""
    return t.replace("$c", "{code}").replace("$d", "{desc}").replace("$v", "{v}")


def scheme_args(b):
    return {k: hexc(v) for k, v in re.findall(r"(\w+)\s*=\s*(?:Color\()?0x([0-9A-Fa-f]{8})", b)}


def material(name):
    """Schéma déclaré en val (KAWAII_*) : on garde les rôles utiles au site."""
    b = blocks(src[src.index("private val " + name) :], "ColorScheme")[0]
    c = {}
    for k, v in re.findall(r"(\w+)\s*=\s*Color\((0x[0-9A-Fa-f]{8}|[^)]*)\)", b):
        c[k] = hexc(v[2:]) if v.startswith("0x") else None
    for k, v in re.findall(r"(\w+)\s*=\s*Color\.(White|Black|Transparent)", b):
        c[k] = {"White": "#FFFFFF", "Black": "#000000", "Transparent": "#00000000"}[v]
    return {
        "bg": c.get("background"), "surface": c.get("surface"), "primary": c.get("primary"), "onPrimary": c.get("onPrimary"),
        "tertiary": c.get("tertiary"), "secondary": c.get("secondary"), "onSurface": c.get("onSurface"),
        "onVariant": c.get("onSurfaceVariant"), "container": c.get("surfaceContainer"),
        "primaryContainer": c.get("primaryContainer"), "outline": c.get("onSurfaceVariant"),
        # Fond transparent sur Android (le décor est dessous) : couleur de fond de repli pour le site.
        "paper": c.get("surfaceVariant"),
    }


def scheme(fn, b):
    m = blocks(b, fn)
    if not m:
        return None
    a = scheme_args(m[0])
    a.setdefault("container", a["surface"])
    a.setdefault("outline", a["onVariant"])
    a.setdefault("secondary", a["tertiary"])
    a.setdefault("primaryContainer", a["container"])
    return a


# Valeurs par défaut de la classe Vocab
vb = blocks(src[src.index("class Vocab") :], "Vocab")[0]
DEFAULT = {
    "appTitle": s(r'appTitle: String = "([^"]*)"', vb), "tabs": re.findall(r'"([^"]+)"', s(r'tabs: List<String> = listOf\(((?:"[^"]*"\s*,?\s*)+)\)', vb)),
    "edtTab": s(r'edtTab: String = "([^"]*)"', vb), "moyenne": s(r'moyenne: String = "([^"]*)"', vb),
    "rang": s(r'rang: String = "([^"]*)"', vb), "newBadge": s(r'newBadge: String = "([^"]*)"', vb),
    "emptyNews": s(r'emptyNews: String = "([^"]*)"', vb), "offline": s(r'offline: String = "([^"]*)"', vb), "comment": None,
    "notifTitle": kt_str(s(r'notifTitle: .*?-> "([^"]*)"', vb)), "notifText": kt_str(s(r'notifText: .*?-> "([^"]*)"', vb)),
}


def vocab(b):
    v = dict(DEFAULT)
    m = blocks(b, "Vocab")
    if not m:
        return v
    b = m[0]
    for k in ["appTitle", "edtTab", "moyenne", "rang", "newBadge", "emptyNews", "offline"]:
        x = s(k + r' = "([^"]*)"', b)
        if x is not None:
            v[k] = x
    tabs = s(r'tabs = listOf\(((?:"[^"]*"\s*,?\s*)+)\)', b)
    if tabs:
        v["tabs"] = re.findall(r'"([^"]+)"', tabs)
    com = s(r"comment = \{(.*?)\n                \},?\n", b) or s(r"comment = \{(.*?)\},\n", b)
    if com:
        if "when" in com:
            v["comment"] = {
                "none": s(r'm == null -> "([^"]*)"', com), "high": s(r'm >= 14 -> "([^"]*)"', com),
                "ok": s(r'm >= 10 -> "([^"]*)"', com), "low": s(r'else -> "([^"]*)"', com),
            }
        else:
            v["comment"] = s(r'-> "([^"]*)"', com)
    for k in ["notifTitle", "notifText"]:
        x = s(k + r' = \{[^}]*?-> "([^"]*)" \}', b)
        if x is not None:
            v[k] = kt_str(x)
    return v


def when_map(prop):
    body = style[style.index("val ThemeSpec." + prop) :]
    body = body[: body.index("\n    }\n")]
    out, default = {}, None
    for keys, val in re.findall(r"^\s*(.+?) -> (.+)$", body, re.M):
        if keys.strip() == "else":
            default = val.strip()
        else:
            for k in re.findall(r'"(\w+)"', keys):
                out[k] = val.strip()
    return out, default


trans, trans_def = when_map("transition")
anim, anim_def = when_map("moyAnim")
texts, texts_def = when_map("screenTexts")


def screen_texts(tid):
    raw = texts.get(tid, texts_def)
    a = re.findall(r'"([^"]*)"', raw)
    return {"loginTitle": a[0], "loginSubtitle": a[1], "lockTitle": a[2]}


FONTS = {"LIMELIGHT": "limelight", "OLD_STANDARD": "serif", "AUDIOWIDE": "audiowide", "FontFamily.Serif": "serif",
         "FontFamily.Cursive": "cursive", "VT323": "mono", "PRESS": "pixel", "BEBAS": "bebas", "TYPEWRITER": "type",
         "PATRICK": "hand", "FRAKTUR": "fraktur"}

body = src[src.index("val all: List<ThemeSpec> = listOf(") :]
themes = []
for b in blocks(body, "ThemeSpec"):
    light = material("KAWAII_LIGHT") if "light = KAWAII_LIGHT" in b else scheme("lightS", b)
    dark = material("KAWAII_DARK") if "dark = KAWAII_DARK" in b else scheme("darkS", b)
    tid = s(r'id = "([^"]+)"', b)
    emo = s(r"pillEmojis = Triple\((.*?)\)", b)
    themes.append({
        "id": tid, "name": s(r'name = "([^"]+)"', b), "emoji": s(r'emoji = "([^"]+)"', b),
        "goofy": "goofy = true" in b, "desc": s(r'description = "([^"]*)"', b, ""),
        "force": {"true": "dark", "false": "light"}.get(s(r"force = (true|false)", b)),
        "colors": {"light": light, "dark": dark},
        "titleFont": FONTS.get(s(r"titleFont = ([\w.]+)", b)), "bodyFont": FONTS.get(s(r"bodyFont = ([\w.]+)", b)),
        "pill": s(r"pill = Pill\.(\w+)", b, "Default"), "pillEmojis": re.findall(r'"([^"]+)"', emo) if emo else ["✨", "💖", "💀"],
        "card": s(r"card = CardKind\.(\w+)", b, "Rounded"), "deco": s(r"deco = Deco\.(\w+)", b, "None"),
        "preview": [hexc(x) for x in re.findall(r"0x([0-9A-Fa-f]{8})", s(r"preview = (listOf\(.*?\)\))", b, ""))],
        "vocab": vocab(b), "screens": screen_texts(tid),
        "transition": trans.get(tid, trans_def).split(".")[-1], "moyAnim": anim.get(tid, anim_def).split(".")[-1],
    })

# Thème de base (« Normal ») : couleurs du téléphone sur Android, palette de repli ici (fallbackScheme).
m = re.search(r'base\("(\w+)", "([^"]+)", "([^"]+)", listOf\(0x([0-9A-F]{8}), 0x([0-9A-F]{8})\)\)', src)
fb = src[src.index("fun fallbackScheme") :]
dark_fb = scheme_args(blocks(fb, "darkColorScheme")[0])
light_fb = scheme_args(blocks(fb, "lightColorScheme")[0])
base = {
    "id": m[1], "name": m[2], "emoji": m[3], "goofy": False, "desc": s(r'description = "([^"]*)", preview', src, ""), "force": None,
    "colors": {"light": None, "dark": None, "accent": {"light": light_fb["primary"], "dark": dark_fb["primary"],
               "lightTertiary": light_fb["tertiary"], "darkTertiary": dark_fb["tertiary"]}},
    "titleFont": None, "bodyFont": None, "pill": "Default", "pillEmojis": ["✨", "💖", "💀"], "card": "Rounded", "deco": "None",
    "preview": [hexc(m[4]), hexc(m[5])], "vocab": dict(DEFAULT), "screens": screen_texts(m[1]),
    "transition": trans.get(m[1], trans_def).split(".")[-1], "moyAnim": anim.get(m[1], anim_def).split(".")[-1],
}
themes.insert(0, base)
json.dump(themes, sys.stdout, ensure_ascii=False, indent=1)
