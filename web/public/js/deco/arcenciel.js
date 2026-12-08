// Thème Légendaire « Arc-en-ciel » (ui/LegendRainbow.kt) : rubans prismatiques qui ondulent et se déforment
// sous le doigt, ondes de choc au tap ; traînée arc-en-ciel par-dessus l'appli ; arc à 7 bandes dans l'en-tête.
import { simCanvas, TAU, clamp, radial, numVal, line, disc, ring } from "./legend.js";

const PI = Math.PI;
const N = 36; // points par courbe
const BANDS = 7;
const SHOCK_S = 1.4;
const TRAIL = 64;
const TRAIL_S = 0.6;
const ARC_HUES = [0, 30, 55, 120, 190, 230, 280];

/** Couleur HSV tolérante (teinte ramenée dans [0, 360[). */
export function hsv(h, s, v, a = 1) {
  h = ((h % 360) + 360) % 360;
  s = clamp(s, 0, 1);
  v = clamp(v, 0, 1);
  const f = (n) => {
    const k = (n + h / 60) % 6;
    return Math.round((v - v * s * Math.max(0, Math.min(k, 4 - k, 1))) * 255);
  };
  return `rgba(${f(5)},${f(3)},${f(1)},${clamp(a, 0, 1)})`;
}

/** Petite étoile à 4 branches. */
function star(g, x, y, r, color) {
  if (r <= 0.2) return;
  const sw = Math.max(1, r * 0.3);
  line(g, x - r, y, x + r, y, color, sw);
  line(g, x, y - r, x, y + r, color, sw);
  disc(g, x, y, sw * 0.9, color);
}

function sky() {
  const dust = Array.from({ length: 36 }, () => [Math.random(), Math.random(), Math.random(), Math.random()]);
  const pts = new Float32Array((BANDS + 1) * (N + 1) * 2);
  const s = { w: 0, h: 0, t: 0, press: 0, finger: null, tilt: { x: 0, y: 0 }, shocks: [] };
  s.resize = (w, h) => Object.assign(s, { w, h });
  s.onTap = (x, y) => {
    s.shocks.push({ x, y, age: 0 });
    if (s.shocks.length > 8) s.shocks.shift();
  };
  s.step = (dt, p, tilt) => {
    s.t += dt;
    s.tilt = tilt;
    s.finger = p.has ? p : null;
    s.press += ((p.down ? 1 : 0) - s.press) * (1 - Math.exp(-dt * 7));
    for (const k of s.shocks) k.age += dt;
    s.shocks = s.shocks.filter((k) => k.age <= SHOCK_S);
  };

  function ribbon(g, t, hue0, yA, yB, amp, freq, speed, bw, alpha) {
    const { w, h, finger, press, shocks } = s;
    const reach = w * 0.38;
    const wl = 46;
    const shockAmp = Math.min(w, h) * 0.05;
    const M = Math.max(w, h);
    for (let b = 0; b <= BANDS; b++) {
      const off = (b - BANDS / 2) * bw;
      for (let j = 0; j <= N; j++) {
        const u = j / N;
        const wob = 1 + 0.3 * Math.sin(u * 4 + t * 0.6 + b * 0.15);
        let x = w * (-0.08 + 1.16 * u) + s.tilt.x * w * 0.04;
        let y = h * (yA + (yB - yA) * u) + s.tilt.y * h * 0.04 + Math.sin(u * freq + t * speed) * amp * h + Math.sin(u * freq * 2.3 - t * speed * 1.7) * amp * 0.3 * h + off * wob;
        if (finger && press > 0.01) {
          const dx = x - finger.x;
          const dy = y - finger.y;
          const d2 = dx * dx + dy * dy;
          const gg = Math.exp(-d2 / (reach * reach)) * press;
          if (gg > 0.001) {
            const d = Math.max(1, Math.sqrt(d2));
            x += (dx / d) * gg * reach * 0.3;
            y += (dy / d) * gg * reach * 0.3;
          }
        }
        for (const k of shocks) {
          const dx = x - k.x;
          const dy = y - k.y;
          const d = Math.max(1, Math.hypot(dx, dy));
          const dd = d - k.age * M * 0.9;
          const push = Math.exp((-dd * dd) / (wl * wl)) * (1 - k.age / SHOCK_S) * shockAmp;
          x += (dx / d) * push;
          y += (dy / d) * push;
        }
        const i = (b * (N + 1) + j) * 2;
        pts[i] = x;
        pts[i + 1] = y;
      }
    }
    for (let b = 0; b < BANDS; b++) {
      const a = b * (N + 1) * 2;
      const c = (b + 1) * (N + 1) * 2;
      g.beginPath();
      g.moveTo(pts[a], pts[a + 1]);
      for (let j = 1; j <= N; j++) g.lineTo(pts[a + j * 2], pts[a + j * 2 + 1]);
      for (let j = N; j >= 0; j--) g.lineTo(pts[c + j * 2], pts[c + j * 2 + 1]);
      g.closePath();
      const hb = hue0 + b * (360 / BANDS);
      const gr = g.createLinearGradient(0, 0, w, 0);
      gr.addColorStop(0, hsv(hb, 0.85, 1, alpha));
      gr.addColorStop(0.5, hsv(hb + 70, 0.85, 1, alpha));
      gr.addColorStop(1, hsv(hb + 140, 0.85, 1, alpha));
      g.globalAlpha = 1;
      g.fillStyle = gr;
      g.fill();
    }
  }

  s.draw = (g) => {
    const { w, h, t } = s;
    if (w <= 0 || h <= 0) return;
    const hue0 = t * 36;
    // 1. Formes douces qui dérivent
    for (let i = 0; i < 5; i++) {
      const x = (0.5 + 0.4 * Math.sin(t * (0.07 + i * 0.023) + i * 1.7)) * w;
      const y = (0.5 + 0.42 * Math.cos(t * (0.05 + i * 0.019) + i * 2.3)) * h;
      const rad = w * (0.5 + 0.12 * Math.sin(t * 0.3 + i));
      disc(g, x, y, rad, radial(g, x, y, rad, [[0, hsv(hue0 + i * 72, 0.85, 1, 0.15)], [1, hsv(hue0 + i * 72, 0.85, 1, 0)]]));
    }
    // 2. Deux rubans
    ribbon(g, t, hue0, 0.18, 0.48, 0.05, 5, 0.5, h * 0.032, 0.3);
    ribbon(g, t + 37, hue0 + 180, 0.82, 0.62, 0.04, 4, -0.4, h * 0.022, 0.18);
    // 3. Lueur sous le doigt
    if (s.finger && s.press > 0.01) {
      const rr = w * 0.32;
      disc(g, s.finger.x, s.finger.y, rr, radial(g, s.finger.x, s.finger.y, rr, [[0, hsv(hue0 * 2, 0.7, 1, 0.22 * s.press)], [1, hsv(hue0 * 2, 0.7, 1, 0)]]));
    }
    // 4. Ondes de choc
    for (const k of s.shocks) {
      const fade = 1 - k.age / SHOCK_S;
      const front = k.age * Math.max(w, h) * 0.9;
      if (k.age < 0.25) disc(g, k.x, k.y, 70, radial(g, k.x, k.y, 70, [[0, `rgba(255,255,255,${0.45 * (1 - k.age / 0.25)})`], [1, "rgba(255,255,255,0)"]]));
      for (let r = 0; r < 7; r++) {
        const rr = front - r * 9;
        if (rr > 0) ring(g, k.x, k.y, rr, hsv(hue0 + r * 51.4, 0.9, 1, 0.55 * fade * fade), 5 * (0.4 + 0.6 * fade));
      }
    }
    // 5. Poussière d'étoiles
    for (const d of dust) {
      const tw = 0.5 + 0.5 * Math.sin(t * (1.5 + d[2] * 2) + d[3] * TAU);
      const x = ((d[0] + t * 0.004 * (0.5 + d[2])) % 1) * w;
      const y = ((d[1] + Math.sin(t * 0.2 + d[3] * 6) * 0.01 + 1) % 1) * h;
      const col = hsv(hue0 + d[3] * 360, 0.5, 1, 0.12 + 0.45 * tw * tw);
      const rr = (1 + 2 * d[2]) * (0.6 + 0.6 * tw);
      if (d[2] > 0.7) star(g, x, y, rr * 2.2, col);
      else disc(g, x, y, rr, col);
    }
  };
  return s;
}

/** Calque par-dessus l'appli : traînée arc-en-ciel qui suit le doigt, étincelles au tap. */
function trail() {
  const s = { w: 0, h: 0, t: 0, pts: [], stroke: 0, seq: 0, wasDown: false, sparks: [] };
  s.resize = (w, h) => Object.assign(s, { w, h });
  s.onTap = (x, y) => {
    const base = s.t * 36;
    for (let k = 0; k < 16; k++) {
      const ang = Math.random() * TAU;
      const sp = 140 + Math.random() * 320;
      s.sparks.push({ x, y, vx: Math.cos(ang) * sp, vy: Math.sin(ang) * sp - 60, life: 1, hue: base + k * (360 / 16) + Math.random() * 20 });
    }
    if (s.sparks.length > 120) s.sparks.splice(0, s.sparks.length - 120);
  };
  s.step = (dt, p) => {
    s.t += dt;
    if (p.down && p.has) {
      const last = s.pts[s.pts.length - 1];
      if (!s.wasDown) s.stroke++;
      if (!s.wasDown || !last || (p.x - last.x) ** 2 + (p.y - last.y) ** 2 > 4) {
        s.pts.push({ x: p.x, y: p.y, t: s.t, stroke: s.stroke, q: s.seq++ });
        if (s.pts.length > TRAIL) s.pts.shift();
      }
    }
    s.wasDown = p.down;
    const drag = clamp(1 - 2.5 * dt, 0, 1);
    for (const k of s.sparks) {
      k.life -= dt / 0.6;
      k.x += k.vx * dt;
      k.y += k.vy * dt;
      k.vx *= drag;
      k.vy = k.vy * drag + 420 * dt;
    }
    s.sparks = s.sparks.filter((k) => k.life > 0);
  };
  s.draw = (g) => {
    const t = s.t;
    for (let k = 1; k < s.pts.length; k++) {
      const p0 = s.pts[k - 1];
      const p1 = s.pts[k];
      if (p0.stroke !== p1.stroke) continue;
      const age = (t - p1.t) / TRAIL_S;
      if (age >= 1 || age < 0) continue;
      const a = 1 - age;
      const hue = p1.q * 9 - t * 240;
      line(g, p0.x, p0.y, p1.x, p1.y, hsv(hue, 0.8, 1, 0.14 * a), 6 * a * 2.4);
      line(g, p0.x, p0.y, p1.x, p1.y, hsv(hue, 0.75, 1, 0.55 * a), Math.max(0.5, 6 * a));
    }
    for (const k of s.sparks) star(g, k.x, k.y, 5 * (0.3 + 0.7 * k.life), hsv(k.hue + t * 120, 0.7, 1, 0.9 * k.life));
  };
  return s;
}

// ---------------------------------------------------------------------
// En-tête : arc à 7 bandes qui se dessine derrière la moyenne, nuages, étincelles
// ---------------------------------------------------------------------

function arc(r) {
  const m = numVal(r && r.moyenne);
  const glow = Number.isNaN(m) ? 0.5 : clamp(m / 20, 0, 1);
  const stars = Array.from({ length: 22 }, () => [Math.random(), Math.random(), Math.random(), Math.random()]);
  const s = { w: 0, h: 0, t: 0, age: 0 };
  s.resize = (w, h) => Object.assign(s, { w, h });
  s.step = (dt) => {
    s.t += dt;
    s.age += dt;
  };
  const stroked = (g, cx, cy, rr, from, sweep, color, width, cap = "butt") => {
    g.globalAlpha = 1;
    g.strokeStyle = color;
    g.lineWidth = width;
    g.lineCap = cap;
    g.beginPath();
    g.arc(cx, cy, rr, (from * PI) / 180, ((from + sweep) * PI) / 180);
    g.stroke();
  };
  const cloud = (g, x, y, a) => {
    const c = `rgba(255,255,255,${0.2 * a})`;
    disc(g, x - 14, y, 10, c);
    disc(g, x, y - 6, 13, c);
    disc(g, x + 14, y, 10, c);
    disc(g, x, y + 4, 11, c);
  };
  s.draw = (g) => {
    const { w, h, t } = s;
    if (w <= 0 || h <= 0) return;
    const x = clamp(s.age / 1.8, 0, 1);
    const p = 1 - (1 - x) ** 3; // tracé qui ralentit à la fin
    const hue0 = t * 36;
    const band = 7;
    const rIn = 80;
    const cx = Math.min(w * 0.3, 96);
    const cy = s.ay != null ? s.ay + 30 : Math.min(146, h * 0.62);
    const rMid = rIn + band * 3.5;
    disc(g, cx, cy, rMid * 1.3, radial(g, cx, cy, rMid * 1.3, [[0, `rgba(255,255,255,${0.06 * p})`], [1, "rgba(255,255,255,0)"]]));
    stroked(g, cx, cy, rMid, 180, 180 * p, hsv(hue0 + 120, 0.6, 1, 0.09 * p), band * 7 + 14, "round");
    for (let k = 0; k < 7; k++) {
      const pk = clamp(p * 1.35 - k * 0.05, 0, 1);
      if (pk <= 0) continue;
      stroked(g, cx, cy, rIn + band * (6 - k + 0.5), 180, 180 * pk, hsv(ARC_HUES[k] + hue0, 0.85, 1, 0.48), band * 1.04);
    }
    if (p >= 1) {
      const sh = ((t * 45) % 260) - 40;
      if (sh > -20 && sh < 162) stroked(g, cx, cy, rMid, 180 + Math.max(0, sh), 18, "rgba(255,255,255,0.13)", band * 7);
    } else {
      const ang = ((180 + 180 * Math.min(1, p * 1.35)) * PI) / 180;
      const tx = cx + Math.cos(ang) * rMid;
      const ty = cy + Math.sin(ang) * rMid;
      disc(g, tx, ty, 26, radial(g, tx, ty, 26, [[0, `rgba(255,255,255,${0.7 * (1 - p)})`], [1, "rgba(255,255,255,0)"]]));
    }
    const cf = clamp((p - 0.8) / 0.2, 0, 1);
    if (cf > 0) {
      const bob = Math.sin(t * 0.8) * 3;
      cloud(g, cx - rMid, cy + 4 + bob, cf);
      cloud(g, cx + rMid, cy + 4 - bob, cf);
    }
    const shown = Math.min(stars.length, 10 + Math.floor(glow * 12));
    for (let i = 0; i < shown; i++) {
      const st = stars[i];
      const tw = 0.5 + 0.5 * Math.sin(t * (1.2 + st[3] * 2.5) + st[2] * TAU);
      star(g, st[0] * w, st[1] * h, (2 + 3 * st[3]) * (0.5 + 0.5 * tw), hsv(hue0 + st[2] * 360, 0.55, 1, 0.65 * tw * p));
    }
  };
  return s;
}

const background = simCanvas(sky);
const over = simCanvas(trail);

export const arcenciel = {
  mount: (container, env) => background.mount(container, env),
  headerBackdrop: (container, env, r, anchor) => simCanvas(() => Object.assign(arc(r), { ay: anchor && anchor.y }), { local: true }).mount(container, env),
  overlay: (container, env) => over.mount(container, env),
};
