// Thème Légendaire « Le Néant » (ui/LegendVoid.kt) : poussière grise quasi invisible qui fuit le doigt et se
// dissout, mots chuchotés ; cartes qui s'effritent au tap ; trou noir discret derrière la moyenne.
import { simCanvas, mulberry, TAU, clamp, radial, conic, numVal, disc, ring } from "./legend.js";

const PI = Math.PI;
const DUST = "#9A9A9A";
const FRAG = "#C8C8C8";
const WORDS = ["rien", "ici", "tu es seul", "0", "…", "écoute", "vide"];
const WORD_FONT = "italic 15px Georgia, 'Times New Roman', serif";

function voidDust() {
  const rnd = Math.random;
  const n = 90;
  const p = Array.from({ length: n }, () => ({}));
  const words = [0, 1, 2].map(() => ({ idx: -1, x: 0, y: 0, start: 0, dur: 1 }));
  const s = { w: 0, h: 0, t: 0, inited: false };
  const spawn = (q) => {
    const k = rnd();
    Object.assign(q, { x: rnd() * s.w, y: rnd() * s.h, vx: 0, vy: 0, rad: 0.5 + k * k * 1.4, alpha: 0.06 + rnd() * 0.16, ang: rnd() * TAU, spd: 2 + rnd() * 5, dis: -1 });
  };
  const newWord = (k) => {
    let idx;
    let guard = 0;
    do {
      idx = Math.floor(rnd() * WORDS.length);
      guard++;
    } while (guard < 10 && words.some((w) => w.idx === idx));
    const width = WORDS[idx].length * 9 + 4; // largeur approximative (serif italique 15 px, espacée)
    const maxX = Math.max(16, s.w - width - 16);
    Object.assign(words[k], { idx, x: 16 + rnd() * (maxX - 16), y: s.h * 0.08 + rnd() * Math.max(0, s.h * 0.84 - 20), start: s.t + 1.5 + rnd() * 7, dur: 9 + rnd() * 6 });
  };
  s.resize = (w, h) => Object.assign(s, { w, h });
  s.step = (dt, f) => {
    if (s.w <= 0 || s.h <= 0) return;
    if (!s.inited) {
      s.inited = true;
      for (const q of p) {
        spawn(q);
        q.fade = 1;
      }
      words.forEach((w, k) => {
        newWord(k);
        w.start = s.t + 2 + k * 4.5 + rnd() * 2;
      });
    }
    s.t += dt;
    const fr = 110;
    for (const q of p) {
      if (q.dis >= 0) {
        q.dis += dt / 1.6;
        if (q.dis >= 1) {
          spawn(q);
          q.fade = 0;
        }
        continue;
      }
      if (q.fade < 1) q.fade = Math.min(1, q.fade + dt / 3);
      const a = q.ang + s.t * 0.05;
      const k = Math.min(1, dt * 0.8);
      q.vx += (Math.cos(a) * q.spd - q.vx) * k;
      q.vy += (Math.sin(a * 1.3) * q.spd - 1.2 - q.vy) * k;
      if (f.active) {
        const dx = q.x - f.x;
        const dy = q.y - f.y;
        const d2 = dx * dx + dy * dy;
        if (d2 < fr * fr) {
          const d = Math.max(1, Math.sqrt(d2));
          const push = 1 - d / fr;
          q.vx += (dx / d) * push * 260 * dt;
          q.vy += (dy / d) * push * 260 * dt;
          if (d < fr * 0.55 && rnd() < dt * 3) q.dis = 0;
        }
      }
      if (rnd() < dt * 0.004) q.dis = 0;
      q.x += q.vx * dt;
      q.y += q.vy * dt;
      if (q.x < -8) q.x = s.w + 8;
      if (q.x > s.w + 8) q.x = -8;
      if (q.y < -8) q.y = s.h + 8;
      if (q.y > s.h + 8) q.y = -8;
    }
    words.forEach((w, k) => s.t > w.start + w.dur && newWord(k));
  };
  s.draw = (g) => {
    if (!s.inited) return;
    for (const q of p) {
      if (q.dis < 0) {
        disc(g, q.x, q.y, q.rad, DUST, q.alpha * q.fade);
        continue;
      }
      const inv = 1 - q.dis;
      disc(g, q.x, q.y, Math.max(0.1, q.rad * inv), DUST, q.alpha * inv * inv);
      const spread = q.dis * 14;
      const rise = q.dis * 9;
      for (let j = 0; j < 5; j++) {
        const aj = q.ang + j * 1.2566;
        const dd = spread * (0.6 + 0.12 * j);
        disc(g, q.x + Math.cos(aj) * dd, q.y + Math.sin(aj) * dd - rise, Math.max(0.1, q.rad * 0.45 * inv), DUST, q.alpha * inv * 0.9);
      }
    }
    g.font = WORD_FONT;
    g.textBaseline = "top";
    for (const w of words) {
      if (w.idx < 0) continue;
      const u = (s.t - w.start) / w.dur;
      if (u <= 0 || u >= 1) continue;
      const e = Math.sin(u * PI);
      g.globalAlpha = 0.1 * e * e;
      g.fillStyle = "#BDBDBD";
      if ("letterSpacing" in g) g.letterSpacing = "2px";
      g.fillText(WORDS[w.idx], w.x, w.y - u * 6);
      if ("letterSpacing" in g) g.letterSpacing = "0px";
    }
  };
  return s;
}

// ---------------------------------------------------------------------
// En-tête : trou noir (disque d'accrétion, lentille, horizon) derrière le chiffre
// ---------------------------------------------------------------------

function hole(r) {
  const m = numVal(r && r.moyenne);
  const holeScale = Number.isNaN(m) ? 1 : 1 + ((20 - clamp(m, 0, 20)) / 20) * 0.3; // moyenne basse = trou plus gros
  const rnd = mulberry(16);
  const specks = Array.from({ length: 16 }, () => ({ a0: rnd() * TAU, off: rnd(), speed: 0.03 + rnd() * 0.04, sz: 0.6 + rnd() * 0.8 }));
  const s = { w: 0, h: 0, t: 0 };
  s.resize = (w, h) => Object.assign(s, { w, h });
  s.step = (dt) => {
    s.t = (s.t + dt) % 60;
  };
  s.draw = (g) => {
    const { w, h, t } = s;
    if (w <= 0 || h <= 0) return;
    const cx = Math.min(84, w * 0.3);
    const cy = s.ay ?? h * 0.4;
    const rr = 40 * holeScale;
    const spin = (t * 12 * PI) / 180;
    const tilt = (-14 * PI) / 180;
    const squash = 0.28;
    disc(g, cx, cy, rr * 3.2, radial(g, cx, cy, rr * 3.2, [[0, "rgba(255,255,255,0)"], [0.3, "rgba(255,255,255,0.086)"], [0.45, "rgba(255,255,255,0.04)"], [1, "rgba(255,255,255,0)"]]));
    const diskColors = ["rgba(255,255,255,0)", "rgba(230,230,230,0.22)", "rgba(255,255,255,0.063)", "rgba(240,240,240,0.28)", "rgba(255,255,255,0.024)", "rgba(220,220,220,0.19)", "rgba(255,255,255,0)"];
    const half = (front) => {
      g.save();
      g.translate(cx, cy);
      g.rotate(tilt);
      g.scale(1, squash);
      g.beginPath();
      g.rect(-w * 2, front ? 0 : -rr * 8, w * 4, rr * 8);
      g.clip();
      g.rotate(spin);
      ring(g, 0, 0, rr * 1.9, conic(g, 0, 0, diskColors), rr * 0.55);
      g.restore();
    };
    half(false);
    g.save();
    g.translate(cx, cy);
    g.rotate(-spin * 0.5);
    ring(g, 0, 0, rr * 1.18, conic(g, 0, 0, ["rgba(255,255,255,0.063)", "rgba(255,255,255,0.25)", "rgba(255,255,255,0.08)", "rgba(255,255,255,0.2)", "rgba(255,255,255,0.063)"]), rr * 0.16);
    g.restore();
    for (const sp of specks) {
      const u = (sp.off + t * sp.speed) % 1;
      const dist = rr * (3.2 - u * 2.2);
      const ang = sp.a0 + t * 0.9 * ((rr * 3) / dist);
      const ex = Math.cos(ang) * dist;
      const ey = Math.sin(ang) * dist * squash;
      disc(g, cx + ex * Math.cos(tilt) - ey * Math.sin(tilt), cy + ex * Math.sin(tilt) + ey * Math.cos(tilt), sp.sz * (1 - 0.5 * u), FRAG, 0.35 * Math.sin(u * PI));
    }
    disc(g, cx, cy, rr, "#000");
    ring(g, cx, cy, rr * 1.04, "#E0E0E0", 1.2, 0.22 + 0.06 * Math.sin(t * 0.8));
    half(true);
  };
  return s;
}

/** Tap sur une carte : son bord s'effrite en grains qui s'envolent, puis se reforme. */
export function cardCrumble(e) {
  const card = e.target && e.target.closest && e.target.closest(".card, .rows, .summary-card, .eval-card");
  if (!card || card.classList.contains("crumbling")) return;
  card.classList.add("crumbling");
  const b = card.getBoundingClientRect();
  const per = 2 * (b.width + b.height);
  for (let i = 0; i < 34; i++) {
    let d = Math.random() * per;
    let x;
    let y;
    let nx = 0;
    let ny = 0;
    if (d < b.width) [x, y, ny] = [d, 0, -1];
    else if ((d -= b.width) < b.height) [x, y, nx] = [b.width, d, 1];
    else if ((d -= b.height) < b.width) [x, y, ny] = [b.width - d, b.height, 1];
    else [x, y, nx] = [0, b.height - (d - b.width), -1];
    const j = (Math.random() - 0.5) * 1.2;
    const fly = 28 * (0.5 + Math.random());
    const grain = document.createElement("span");
    grain.className = "void-grain";
    grain.style.setProperty("--gx", `${x}px`);
    grain.style.setProperty("--gy", `${y}px`);
    grain.style.setProperty("--dx", `${(nx * Math.cos(j) - ny * Math.sin(j)) * fly}px`);
    grain.style.setProperty("--dy", `${(nx * Math.sin(j) + ny * Math.cos(j)) * fly - 18}px`);
    grain.style.animationDelay = `${Math.random() * 0.35}s`;
    card.appendChild(grain);
  }
  setTimeout(() => {
    card.classList.remove("crumbling");
    card.querySelectorAll(".void-grain").forEach((x) => x.remove());
  }, 1400);
}

const background = simCanvas(voidDust);

export const neant = {
  mount: (container, env) => background.mount(container, env),
  headerBackdrop: (container, env, r, anchor) => simCanvas(() => Object.assign(hole(r), { ay: anchor && anchor.y }), { local: true }).mount(container, env),
  cardTap: cardCrumble,
};
