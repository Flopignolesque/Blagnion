// Base commune des thèmes Légendaires (ui/Legendary.kt) : doigt, taps, inclinaison du téléphone,
// et simulation dessinée sur un canvas (pas de temps dt borné à 50 ms).
import { canvasDeco } from "./canvas.js";

/** Où est le doigt (coordonnées de la fenêtre = du décor plein écran) ; derniers taps (8 max). */
export const touch = { x: 0, y: 0, has: false, down: false, lastMove: 0, taps: [] };
/** Inclinaison lissée, x et y entre -1 et 1 (0 = tenu droit). */
export const tilt = { x: 0, y: 0 };

let nextTap = 1;
let installed = false;

/** Écoute le doigt et l'inclinaison sur toute la page, sans jamais gêner clics ni défilement. */
export function installInput(env = globalThis) {
  if (installed || !env.addEventListener) return;
  installed = true;
  let downAt = 0;
  let sx = 0;
  let sy = 0;
  let moved = false;
  const now = () => (env.performance ? env.performance.now() : Date.now());
  const opts = { passive: true, capture: true };
  env.addEventListener(
    "pointerdown",
    (e) => {
      Object.assign(touch, { x: e.clientX, y: e.clientY, has: true, down: true, lastMove: now() });
      downAt = now();
      sx = e.clientX;
      sy = e.clientY;
      moved = false;
    },
    opts,
  );
  env.addEventListener(
    "pointermove",
    (e) => {
      Object.assign(touch, { x: e.clientX, y: e.clientY, has: true, lastMove: now() });
      if (Math.hypot(e.clientX - sx, e.clientY - sy) > 24) moved = true;
    },
    opts,
  );
  const up = (e) => {
    if (!touch.down) return;
    touch.down = false;
    if (!moved && now() - downAt < 300) {
      touch.taps.push({ id: nextTap++, x: e.clientX, y: e.clientY, time: now() });
      if (touch.taps.length > 8) touch.taps.shift();
    }
  };
  env.addEventListener("pointerup", up, opts);
  env.addEventListener("pointercancel", () => (touch.down = false), opts);
  // Android : l'orientation arrive sans autorisation. iPhone : demande d'autorisation, non faite ici.
  let restY = NaN;
  env.addEventListener("deviceorientation", (e) => {
    if (e.gamma == null || e.beta == null) return;
    const gx = Math.max(-1, Math.min(1, e.gamma / 45));
    const gy = Math.max(-1, Math.min(1, (e.beta - 35) / 45));
    restY = Number.isNaN(restY) ? gy : restY * 0.995 + gy * 0.005;
    tilt.x = tilt.x * 0.8 + gx * 0.2;
    tilt.y = tilt.y * 0.8 + Math.max(-1, Math.min(1, gy - restY)) * 0.2;
  });
}

/**
 * Canvas animé par une simulation : make() -> sim avec resize(w, h), onTap(x, y)?, step(dt), draw(g).
 * Les taps arrivent en coordonnées de la fenêtre ; `local` les ramène au canvas (en-tête).
 */
export function simCanvas(make, { local = false } = {}) {
  return canvasDeco({
    init(w, h, prev) {
      if (prev && prev.sim) {
        prev.sim.resize(w, h);
        return prev;
      }
      const sim = make();
      sim.resize(w, h);
      return { sim, last: null, seen: touch.taps.length ? touch.taps[touch.taps.length - 1].id : 0 };
    },
    paint(g, w, h, t, st, env) {
      installInput(env);
      const s = st.sim;
      const dt = st.last == null ? 0.016 : Math.max(0, Math.min(0.05, t - st.last));
      st.last = t;
      let ox = 0;
      let oy = 0;
      if (local && g.canvas && g.canvas.getBoundingClientRect) {
        const b = g.canvas.getBoundingClientRect();
        ox = b.left;
        oy = b.top;
        s.box = b;
      }
      for (const tp of touch.taps) {
        if (tp.id <= st.seen) continue;
        st.seen = tp.id;
        if (s.onTap) s.onTap(tp.x - ox, tp.y - oy, tp);
      }
      const nowMs = env.performance ? env.performance.now() : Date.now();
      const active = touch.down || (touch.has && nowMs - touch.lastMove < 600);
      s.step(dt, { x: touch.x - ox, y: touch.y - oy, has: touch.has, down: touch.down, active }, tilt);
      s.draw(g);
    },
  });
}

/** Vague « onde au tap » sur les cartes : petit élément ajouté au point touché, retiré après l'animation. */
export function cardRipple(e) {
  const card = e.target && e.target.closest && e.target.closest(".card, .rows, .summary-card, .eval-card");
  if (!card) return;
  const b = card.getBoundingClientRect();
  const span = document.createElement("span");
  span.className = "legend-ripple";
  span.style.setProperty("--rx", `${e.clientX - b.left}px`);
  span.style.setProperty("--ry", `${e.clientY - b.top}px`);
  card.appendChild(span);
  setTimeout(() => span.remove(), 1500);
}

export const mulberry = (seed) => () => {
  seed |= 0;
  seed = (seed + 0x6d2b79f5) | 0;
  let t = Math.imul(seed ^ (seed >>> 15), 1 | seed);
  t = (t + Math.imul(t ^ (t >>> 7), 61 | t)) ^ t;
  return ((t ^ (t >>> 14)) >>> 0) / 4294967296;
};
export const TAU = Math.PI * 2;
export const lerp = (a, b, f) => a + (b - a) * f;
export const clamp = (x, a, b) => Math.max(a, Math.min(b, x));

/** "#RRGGBB" + opacité -> "rgba(…)". */
export function rgba(hex, a = 1) {
  const n = parseInt(hex.slice(1, 7), 16);
  return `rgba(${(n >> 16) & 255},${(n >> 8) & 255},${n & 255},${a})`;
}
/** Mélange de deux couleurs "#RRGGBB". */
export function mix(h1, h2, f) {
  const a = parseInt(h1.slice(1, 7), 16);
  const b = parseInt(h2.slice(1, 7), 16);
  const c = (s) => Math.round(lerp((a >> s) & 255, (b >> s) & 255, f));
  return `rgb(${c(16)},${c(8)},${c(0)})`;
}
/** Dégradé : stops = [[position, couleur], …]. */
export function grad(g, x0, y0, x1, y1, stops) {
  const gr = g.createLinearGradient(x0, y0, x1, y1);
  for (const [p, c] of stops) gr.addColorStop(p, c);
  return gr;
}
export function radial(g, x, y, r, stops) {
  const gr = g.createRadialGradient(x, y, 0, x, y, r);
  for (const [p, c] of stops) gr.addColorStop(p, c);
  return gr;
}
/** Dégradé conique (repli : linéaire si le navigateur ne connaît pas createConicGradient). */
export function conic(g, x, y, colors) {
  const gr = g.createConicGradient ? g.createConicGradient(0, x, y) : g.createLinearGradient(x - 50, y, x + 50, y);
  colors.forEach((c, i) => gr.addColorStop(i / (colors.length - 1), c));
  return gr;
}
/** Couleur d'une note (ui/Theme.kt : noteColor). */
export function noteColor(v) {
  if (v == null || Number.isNaN(v)) return "#8A8F98";
  return v >= 14 ? "#14935A" : v >= 10 ? "#43A047" : v >= 8 ? "#E6891A" : "#D64545";
}
/** Trait (ligne) simple. */
export function line(g, x1, y1, x2, y2, color, width, alpha = 1) {
  g.globalAlpha = alpha;
  g.strokeStyle = color;
  g.lineWidth = width;
  g.lineCap = "round";
  g.beginPath();
  g.moveTo(x1, y1);
  g.lineTo(x2, y2);
  g.stroke();
}
export function disc(g, x, y, r, fill, alpha = 1) {
  if (r <= 0) return;
  g.globalAlpha = alpha;
  g.fillStyle = fill;
  g.beginPath();
  g.arc(x, y, r, 0, TAU);
  g.fill();
}
export function ring(g, x, y, r, stroke, width, alpha = 1) {
  if (r <= 0) return;
  g.globalAlpha = alpha;
  g.strokeStyle = stroke;
  g.lineWidth = width;
  g.beginPath();
  g.arc(x, y, r, 0, TAU);
  g.stroke();
}
/** Valeur numérique d'une moyenne ({ value } ou brute, virgule acceptée) ; NaN sinon. */
export function numVal(m) {
  const raw = m && typeof m === "object" ? m.value : m;
  return raw == null || raw === "" ? NaN : Number(String(raw).replace(",", "."));
}
