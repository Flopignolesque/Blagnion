export const FLOP_BASE = "https://flopedt.iut-blagnac.fr";
const FLOP_LANG = "fr";
export const CROUS_URL = "https://www.crous-toulouse.fr/restaurant/resto-u-blagnac/";
const EDT_TTL = 10 * 60_000;
const CROUS_TTL = 60 * 60_000;

const API_PATHS = new Set(["fetch/scheduledcourses/", "fetch/constraints/", "groups/structural/tree/", "groups/transversal/", "user/tutor/", "rooms/all/"]);
const PARAMS = new Set(["dept", "week", "year", "work_copy"]);
const SAFE = /^[A-Za-z0-9_-]{1,32}$/;

export function edtTarget(path, search) {
  const q = new URLSearchParams(search || "");
  for (const [k, v] of q) if (!PARAMS.has(k) || !SAFE.test(v)) return null;
  const qs = q.toString() ? "?" + q.toString() : "";
  if (path === "") return qs ? null : FLOP_BASE + "/";
  if (path.startsWith("api/") && API_PATHS.has(path.slice(4))) return `${FLOP_BASE}/${FLOP_LANG}/${path}${qs}`;
  let m = /^edt\/([^/]+)\/fetch_all_modules_with_desc$/.exec(path);
  if (m && SAFE.test(m[1]) && !qs) return `${FLOP_BASE}/${FLOP_LANG}/edt/${m[1]}/fetch_all_modules_with_desc`;
  m = /^ics\/([^/]+)\/$/.exec(path);
  if (m && SAFE.test(m[1]) && !qs) return `${FLOP_BASE}/${FLOP_LANG}/ics/${m[1]}/`;
  return null;
}

async function cachedText(url, ttl, { fetch, cache, now }) {
  const hit = await cache.match(url);
  if (hit && now() - Number(hit.headers.get("x-saved-at") || 0) < ttl) {
    return { body: await hit.text(), type: hit.headers.get("content-type") || "text/plain" };
  }
  let r;
  try {
    r = await fetch(url, { headers: { "User-Agent": "Blagnion", Accept: "*/*" } });
  } catch {
    return null;
  }
  if (!r.ok || (r.url && new URL(r.url).host !== new URL(url).host)) return null;
  const body = await r.text();
  const type = r.headers.get("content-type") || "text/plain";
  await cache.put(url, new Response(body, { headers: { "content-type": type, "cache-control": `max-age=${ttl / 1000}`, "x-saved-at": String(now()) } }));
  return { body, type };
}

export async function edtFetch(target, deps) {
  const got = await cachedText(target, EDT_TTL, deps);
  if (!got) return new Response(JSON.stringify({ error: "flopEDT ne répond pas" }), { status: 502, headers: { "content-type": "application/json; charset=utf-8" } });
  const type = /json/.test(got.type) ? "application/json; charset=utf-8" : /calendar/.test(got.type) ? "text/calendar; charset=utf-8" : "text/plain; charset=utf-8";
  return new Response(got.body, { status: 200, headers: { "content-type": type } });
}

const NAMED = {
  amp: "&", quot: '"', apos: "'", lt: "<", gt: ">", nbsp: " ", rsquo: "’", lsquo: "‘", laquo: "«", raquo: "»",
  eacute: "é", egrave: "è", ecirc: "ê", euml: "ë", agrave: "à", acirc: "â", auml: "ä", ccedil: "ç",
  icirc: "î", iuml: "ï", ocirc: "ô", ouml: "ö", ucirc: "û", ugrave: "ù", uuml: "ü", oelig: "œ",
  Eacute: "É", Egrave: "È", Ecirc: "Ê", Agrave: "À", Ccedil: "Ç", OElig: "Œ",
};
const decode = (s) =>
  s.replace(/&(#x[0-9a-f]+|#\d+|[a-z]+);/gi, (all, e) => {
    if (e[0] === "#") {
      const n = e[1] === "x" || e[1] === "X" ? parseInt(e.slice(2), 16) : parseInt(e.slice(1), 10);
      return n > 0 && n < 0x110000 ? String.fromCodePoint(n) : "";
    }
    return NAMED[e] ?? all;
  });
const text = (html) => decode(html.replace(/<[^>]*>/g, " ")).replace(/\s+/g, " ").trim();
const SECTION_NAMES = { ENTREES: "Entrées", ENTRÉES: "Entrées", "MENU TRADITIONNEL": "Menu traditionnel", DESSERTS: "Desserts" };
const sectionTitle = (raw) => {
  const t = raw.trim();
  return SECTION_NAMES[t.toUpperCase()] || t.slice(0, 1).toUpperCase() + t.slice(1).toLowerCase();
};

export function parseCrousMenu(html) {
  const days = [];
  for (const block of html.split('<div class="menu">').slice(1)) {
    const date = /datetime="(\d{4}-\d{2}-\d{2})"/.exec(block)?.[1];
    if (!date) continue;
    const meals = [];
    for (const mealHtml of block.split('<div class="meal">').slice(1)) {
      const title = text(/<h4 class="meal_title">([\s\S]*?)<\/h4>/.exec(mealHtml)?.[1] ?? "Repas");
      const foodies = /<ul class="meal_foodies">([\s\S]*)<\/ul>/.exec(mealHtml)?.[1] ?? "";
      const sections = [];
      let subjectToChange = false;
      for (const m of foodies.matchAll(/<li>([^<]*)<ul>([\s\S]*?)<\/ul>\s*<\/li>/g)) {
        const items = [];
        for (const it of m[2].matchAll(/<li>([\s\S]*?)<\/li>/g)) {
          const t = text(it[1]).replace(/^\*\s*/, "");
          if (!t) continue;
          if (/sous r[ée]serve/i.test(t)) subjectToChange = true;
          else items.push(t);
        }
        if (items.length) sections.push({ title: sectionTitle(decode(m[1])), items });
      }
      if (sections.length) meals.push({ title, sections, subjectToChange });
    }
    if (meals.length) days.push({ date, meals });
  }
  return days;
}

export async function crousMenu(deps) {
  const got = await cachedText(CROUS_URL, CROUS_TTL, deps);
  return got ? parseCrousMenu(got.body) : [];
}
