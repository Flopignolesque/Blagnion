// Thème Légendaire « Divin » (ui/LegendDivine.kt) : rayons célestes, poussière d'or, nuages, colonne de lumière
// sous le doigt, bénédiction au tap ; en-tête : gloire baroque et auréole ; calque de plumes par-dessus l'appli.
import { simCanvas, mulberry, TAU, clamp, rgba, grad, radial, numVal, line, disc, ring } from "./legend.js";

const PI = Math.PI;
const GOLD = "#C9A227";
const GOLD_LIGHT = "#E8C766";
const CREAM = "#FFF6D5";
const RAY = "#FFD970";
const DUST = "#CFA21E";
const RING_LIFE = 1.2;
const frac = (v) => v - Math.floor(v);

function sky() {
  const rnd = mulberry(7);
  const rays = Array.from({ length: 7 }, (_, i) => ({ x: (i + 0.5) / 7 + (rnd() - 0.5) * 0.1, w: 0.05 + rnd() * 0.09, ph: rnd() * TAU, sp: 0.12 + rnd() * 0.22 }));
  const dust = Array.from({ length: 56 }, () => ({ x: rnd(), y: rnd(), s: rnd(), ph: rnd() * TAU, v: 0.006 + rnd() * 0.018 }));
  const clouds = Array.from({ length: 14 }, (_, i) => ({ x: i / 14 + rnd() * 0.05, y: rnd(), r: 34 + rnd() * 36, v: 0.003 + rnd() * 0.005, ph: rnd() * TAU }));
  const s = { w: 0, h: 0, t: 0, beam: 0, bx: 0, by: 0, rings: [], sparks: [] };
  s.resize = (w, h) => Object.assign(s, { w, h });
  s.onTap = (x, y) => {
    s.rings.push({ x, y, age: 0 });
    if (s.rings.length > 6) s.rings.shift();
    for (let k = 0; k < 11; k++) {
      s.sparks.push({ x: x + (rnd() - 0.5) * 20, y: y + (rnd() - 0.5) * 12, vx: (rnd() - 0.5) * 70, vy: -(40 + rnd() * 90), age: 0, life: 0.9 + rnd() * 0.8 });
    }
    if (s.sparks.length > 64) s.sparks.splice(0, s.sparks.length - 64);
  };
  s.step = (dt, p) => {
    s.t += dt;
    const on = p.down && p.has;
    if (on) {
      if (s.beam < 0.02) Object.assign(s, { bx: p.x, by: p.y });
      else {
        const f = Math.min(1, dt * 14);
        s.bx += (p.x - s.bx) * f;
        s.by += (p.y - s.by) * f;
      }
    }
    s.beam += ((on ? 1 : 0) - s.beam) * Math.min(1, dt * (on ? 6 : 3));
    for (const r of s.rings) r.age += dt;
    s.rings = s.rings.filter((r) => r.age < RING_LIFE);
    const damp = Math.max(0, 1 - 1.5 * dt);
    for (const k of s.sparks) {
      k.age += dt;
      k.x += k.vx * dt;
      k.y += k.vy * dt;
      k.vx *= damp;
      k.vy -= 18 * dt; // les étincelles montent au ciel
    }
    s.sparks = s.sparks.filter((k) => k.age < k.life);
  };
  const quad = (g, pts) => {
    g.beginPath();
    pts.forEach(([x, y], i) => (i ? g.lineTo(x, y) : g.moveTo(x, y)));
    g.closePath();
  };
  s.draw = (g) => {
    const { w, h, t } = s;
    if (w <= 0 || h <= 0) return;
    // 1. Lueur du haut
    g.globalAlpha = 1;
    g.fillStyle = grad(g, 0, 0, 0, h, [[0, "rgba(255,241,194,0.5)"], [0.35, "rgba(255,241,194,0)"], [1, "rgba(255,241,194,0)"]]);
    g.fillRect(0, 0, w, h);
    const srcX = w * 0.5 + Math.sin(t * 0.05) * w * 0.12;
    disc(g, srcX, 0, w * 0.75, radial(g, srcX, 0, w * 0.75, [[0, "rgba(255,243,192,0.6)"], [1, "rgba(255,243,192,0)"]]));
    // 2. Rayons divins
    const rayBrush = grad(g, 0, 0, 0, h, [[0, RAY], [0.45, "rgba(255,224,138,0.6)"], [0.9, "rgba(255,224,138,0)"], [1, "rgba(255,224,138,0)"]]);
    for (const r of rays) {
      const sway = Math.sin(t * r.sp + r.ph);
      const bx = w * (r.x * 1.5 - 0.25) + sway * w * 0.05;
      const hw = w * r.w * (1 + 0.25 * Math.sin(t * r.sp * 1.3 + r.ph * 2));
      const tx = srcX + (bx - srcX) * 0.2;
      const thw = hw * 0.18;
      quad(g, [[tx - thw, -h * 0.02], [tx + thw, -h * 0.02], [bx + hw, h * 0.95], [bx - hw, h * 0.95]]);
      g.globalAlpha = 0.1 + 0.13 * (0.5 + 0.5 * Math.sin(t * r.sp * 2.1 + r.ph * 3));
      g.fillStyle = rayBrush;
      g.fill();
    }
    // 3. Poussière d'or qui monte
    for (const d of dust) {
      const x = frac(d.x + Math.sin(t * 0.3 + d.ph) * 0.02) * w;
      const y = frac(d.y - t * d.v) * h;
      let tw = 0.5 + 0.5 * Math.sin(t * (1.4 + d.s * 2.2) + d.ph);
      if (s.beam > 0.01 && Math.abs(x - s.bx) < 70 && y < s.by) tw = Math.min(1, tw + s.beam * 0.6);
      const r = 0.8 + d.s * 1.7;
      disc(g, x, y, r * 3.2, RAY, 0.22 * tw);
      disc(g, x, y, r, DUST, 0.25 + 0.6 * tw);
    }
    // 4. Nuages en bas
    for (let pass = 0; pass < 2; pass++) {
      for (const c of clouds) {
        const x = frac(c.x + t * c.v) * (w + 140) - 70;
        const y = h * (0.87 + c.y * 0.1) + Math.sin(t * 0.4 + c.ph) * 3;
        if (pass === 0) disc(g, x + 2, y + 6, c.r, "#EADBB4", 0.55);
        else disc(g, x, y, c.r, "#fff", 0.95);
      }
    }
    g.globalAlpha = 1;
    g.fillStyle = grad(g, 0, h * 0.88, 0, h, [[0, "rgba(255,255,255,0)"], [1, "rgba(255,255,255,0.9)"]]);
    g.fillRect(0, h * 0.88, w, h * 0.12);
    // 5. Colonne de lumière sur le doigt
    if (s.beam > 0.01) {
      const b = s.beam;
      const bx = s.bx;
      const by = Math.max(s.by, 40);
      quad(g, [[bx - 12, 0], [bx + 12, 0], [bx + 44, by], [bx - 44, by]]);
      g.globalAlpha = b;
      g.fillStyle = grad(g, 0, 0, 0, by, [[0, "rgba(255,224,138,0.2)"], [1, "rgba(255,212,92,0.8)"]]);
      g.fill();
      quad(g, [[bx - 3, 0], [bx + 3, 0], [bx + 13, by], [bx - 13, by]]);
      g.fillStyle = grad(g, 0, 0, 0, by, [[0, "rgba(255,243,196,0.27)"], [1, "rgba(255,233,168,0.93)"]]);
      g.fill();
      disc(g, bx, by, 80, radial(g, bx, by, 80, [[0, "rgba(255,243,196,0.87)"], [0.45, "rgba(255,212,92,0.4)"], [1, "rgba(255,212,92,0)"]]), b);
      for (let k = 0; k < 8; k++) {
        const f = frac(k / 8 + t * 0.45);
        disc(g, bx + Math.sin(t * 2 + k * 1.7) * (4 + 26 * f), f * by, 1.2 + f * 1.2, DUST, b * (0.3 + 0.6 * f));
      }
    }
    // 6. Bénédictions : anneau de lumière + éclat en croix
    for (const r of s.rings) {
      const q = r.age / RING_LIFE;
      const inv = 1 - q;
      const e = 1 - inv ** 3;
      if (q < 0.35) {
        const fr = 60 * (0.6 + 0.6 * q);
        disc(g, r.x, r.y, fr, radial(g, r.x, r.y, fr, [[0, "#FFF3C4"], [1, "rgba(255,224,138,0)"]]), (1 - q / 0.35) * 0.9);
      }
      ring(g, r.x, r.y, 14 + 110 * e, GOLD, 1 + 5 * inv, inv * 0.85);
      if (r.age > 0.15) {
        const i2 = 1 - clamp((r.age - 0.15) / (RING_LIFE - 0.15), 0, 1);
        ring(g, r.x, r.y, 8 + 70 * (1 - i2 ** 3), GOLD_LIGHT, 0.6 + 2 * i2, i2 * 0.9);
      }
      if (q < 0.5) {
        const ga = 1 - q / 0.5;
        const l = ga * 22;
        line(g, r.x - l, r.y, r.x + l, r.y, GOLD, 1.6, ga);
        line(g, r.x, r.y - l * 1.4, r.x, r.y + l * 1.4, GOLD, 1.6, ga);
      }
    }
    // 7. Étincelles qui montent
    for (const k of s.sparks) {
      const al = 1 - k.age / k.life;
      const l = 1.5 + 3 * al;
      disc(g, k.x, k.y, 4, RAY, 0.35 * al);
      line(g, k.x - l, k.y, k.x + l, k.y, GOLD, 1.1, al);
      line(g, k.x, k.y - l, k.x, k.y + l, GOLD, 1.1, al);
    }
  };
  return s;
}

// ---------------------------------------------------------------------
// En-tête : gloire baroque, lumière blanche derrière le chiffre, auréole qui flotte
// ---------------------------------------------------------------------

function glory(r) {
  const m = numVal(r && r.moyenne);
  const power = Number.isNaN(m) ? 0.6 : 0.55 + 0.45 * clamp(m / 20, 0, 1);
  const srnd = mulberry(3);
  const stars = Array.from({ length: 7 }, () => ({ ph: srnd() * TAU, a: srnd() * TAU, dist: 60 + srnd() * 70 }));
  const s = { w: 0, h: 0, t: 0 };
  s.resize = (w, h) => Object.assign(s, { w, h });
  s.step = (dt) => {
    s.t += dt;
  };
  const rays = (g, long, rr) => {
    const rIn = 34;
    g.beginPath();
    for (let i = long ? 0 : 1; i < 24; i += 2) {
      const a = (i * TAU) / 24;
      const half = long ? 0.065 : 0.045;
      g.moveTo(Math.cos(a - half * 0.35) * rIn, Math.sin(a - half * 0.35) * rIn);
      g.lineTo(Math.cos(a - half) * rr, Math.sin(a - half) * rr);
      g.lineTo(Math.cos(a + half) * rr, Math.sin(a + half) * rr);
      g.lineTo(Math.cos(a + half * 0.35) * rIn, Math.sin(a + half * 0.35) * rIn);
      g.closePath();
    }
  };
  s.draw = (g) => {
    const { w, h } = s;
    if (w <= 0 || h <= 0) return;
    const q = (s.t / 60) % 1;
    const cx = 84;
    const cy = s.ay ?? Math.min(116, h * 0.42);
    const rLong = 150 * power;
    const rShort = 95 * power;
    g.save();
    g.translate(cx, cy);
    g.save();
    g.rotate(q * TAU);
    rays(g, true, rLong);
    g.globalAlpha = 1;
    g.fillStyle = radial(g, 0, 0, rLong, [[0, rgba(GOLD_LIGHT, 0)], [0.22, rgba(GOLD_LIGHT, 0.65)], [0.6, rgba(GOLD_LIGHT, 0.33)], [1, rgba(GOLD_LIGHT, 0)]]);
    g.fill();
    g.restore();
    g.rotate(-q * TAU * 0.6 + (7.5 * PI) / 180);
    rays(g, false, rShort);
    g.fillStyle = radial(g, 0, 0, rShort, [[0, rgba(GOLD, 0)], [0.3, rgba(GOLD, 0.5)], [1, rgba(GOLD, 0)]]);
    g.fill();
    g.restore();
    disc(g, cx, cy, 90, radial(g, cx, cy, 90, [[0, "rgba(255,255,255,0.93)"], [0.5, "rgba(255,253,240,0.53)"], [1, "rgba(255,255,255,0)"]]));
    // Auréole en perspective au-dessus du chiffre
    const hy = cy - 34 + Math.sin(q * TAU * 14) * 2.5;
    const ellipse = (color, width, alpha, from = 0, to = TAU) => {
      g.globalAlpha = alpha;
      g.strokeStyle = color;
      g.lineWidth = width;
      g.lineCap = "round";
      g.beginPath();
      g.ellipse(cx, hy, 56, 8.5, 0, from, to);
      g.stroke();
    };
    ellipse("#FFE08A", 9, 0.22);
    ellipse(GOLD_LIGHT, 4.5, 0.45);
    ellipse(GOLD, 2, 0.9);
    ellipse(CREAM, 1, 0.95, (25 * PI) / 180, (155 * PI) / 180);
    const ang = q * TAU * 10;
    const front = 0.35 + 0.65 * (0.5 + 0.5 * Math.sin(ang));
    const gx = cx + Math.cos(ang) * 56;
    const gy = hy + Math.sin(ang) * 8.5;
    disc(g, gx, gy, 3.2, "#fff", 0.8 * front);
    disc(g, gx, gy, 7, RAY, 0.35 * front);
    // Petites étoiles qui scintillent
    for (const st of stars) {
      const tw = 0.5 + 0.5 * Math.sin(q * TAU * 20 + st.ph);
      if (tw < 0.15) continue;
      const l = 2 + 5 * tw;
      const x = cx + Math.cos(st.a) * st.dist * 1.3;
      const y = cy + Math.sin(st.a) * st.dist * 0.8;
      line(g, x - l, y, x + l, y, GOLD, 1.3, tw);
      line(g, x, y - l * 1.3, x, y + l * 1.3, GOLD, 1.3, tw);
    }
  };
  return s;
}

// ---------------------------------------------------------------------
// Calque par-dessus : plumes blanches qui tombent en se balançant (et au tap)
// ---------------------------------------------------------------------

const FL = 28; // longueur d'une plume

function featherPath(g) {
  const l = FL;
  g.beginPath();
  g.moveTo(0, l * 0.3);
  g.bezierCurveTo(-l * 0.24, l * 0.18, -l * 0.2, -l * 0.32, 0, -l * 0.5);
  g.bezierCurveTo(l * 0.17, -l * 0.3, l * 0.21, l * 0.14, 0, l * 0.3);
  g.closePath();
}

function feathers() {
  const rnd = mulberry(11);
  const N = 12;
  const AMBIENT = 5;
  const f = Array.from({ length: N }, () => ({ alive: false }));
  const s = { w: 0, h: 0, t: 0, inited: false, next: AMBIENT };
  const setup = (i) => Object.assign(f[i], { vy: 18 + rnd() * 14, amp: 14 + rnd() * 16, freq: 0.9 + rnd() * 0.6, ph: rnd() * TAU, sc: 0.75 + rnd() * 0.4, rot0: (rnd() - 0.5) * 80, bx: 0, by: 0, alive: true });
  s.resize = (w, h) => {
    Object.assign(s, { w, h });
    if (!s.inited && w > 0) {
      for (let i = 0; i < AMBIENT; i++) {
        setup(i);
        Object.assign(f[i], { x0: rnd() * w, y: rnd() * h, age: 2 });
      }
      s.inited = true;
    }
  };
  s.onTap = (px, py) => {
    const count = rnd() < 0.5 ? 3 : 4;
    for (let c = 0; c < count; c++) {
      const i = s.next;
      s.next = s.next + 1 >= N ? AMBIENT : s.next + 1;
      setup(i);
      Object.assign(f[i], { vy: 22 + rnd() * 12, amp: 10 + rnd() * 12, sc: 0.6 + rnd() * 0.35, x0: px, y: py, bx: (rnd() - 0.5) * 140, by: -(50 + rnd() * 70), age: 0 });
      f[i].ph = -s.t * f[i].freq + (rnd() < 0.5 ? 0 : PI);
    }
  };
  s.step = (dt) => {
    s.t += dt;
    const dampY = Math.max(0, 1 - 2.2 * dt);
    const dampX = Math.max(0, 1 - 1.8 * dt);
    f.forEach((p, i) => {
      if (!p.alive) return;
      const c = Math.cos(s.t * p.freq + p.ph);
      p.y += (p.vy * (0.45 + 0.55 * Math.abs(c)) + p.by) * dt;
      p.by *= dampY;
      p.x0 += p.bx * dt;
      p.bx *= dampX;
      p.age += dt;
      if (i < AMBIENT) {
        if (p.y > s.h + 40) {
          setup(i);
          Object.assign(p, { x0: rnd() * s.w, y: -30 - rnd() * s.h * 0.3, age: 0 });
        }
      } else if (p.y > s.h + 40 || p.age > 9) p.alive = false;
    });
  };
  s.draw = (g) => {
    if (!s.inited) return;
    f.forEach((p, i) => {
      if (!p.alive) return;
      const phase = s.t * p.freq + p.ph;
      const x = p.x0 + p.amp * Math.sin(phase);
      const rot = ((p.rot0 + 32 * Math.cos(phase)) * PI) / 180;
      const a = i < AMBIENT ? Math.min(1, p.age / 1.5) : Math.min(1, p.age / 0.2) * (p.age > 7.5 ? Math.max(0, (9 - p.age) / 1.5) : 1);
      if (a <= 0) return;
      const at = (dx, dy, body) => {
        g.save();
        g.translate(x + dx, p.y + dy);
        g.rotate(rot);
        g.scale(p.sc, p.sc);
        body();
        g.restore();
      };
      at(1.5, 2.5, () => {
        featherPath(g);
        g.globalAlpha = 0.16 * a;
        g.fillStyle = "#6B5018";
        g.fill();
      });
      at(0, 0, () => {
        featherPath(g);
        g.globalAlpha = 0.95 * a;
        g.fillStyle = "#fff";
        g.fill();
        g.globalAlpha = 0.4 * a;
        g.strokeStyle = "#B8A070";
        g.lineWidth = 0.7;
        g.stroke();
        // Barbes
        g.beginPath();
        for (let k = 1; k <= 7; k++) {
          const y = FL * 0.26 - k * ((FL * 0.68) / 8);
          const wv = FL * 0.18 * Math.sin(PI * ((FL * 0.3 - y) / (FL * 0.8)));
          g.moveTo(0, y);
          g.lineTo(-wv * 0.9, y - FL * 0.07);
          g.moveTo(0, y);
          g.lineTo(wv * 0.82, y - FL * 0.07);
        }
        g.globalAlpha = 0.25 * a;
        g.strokeStyle = "#A08850";
        g.lineWidth = 0.6;
        g.stroke();
        // Rachis
        g.beginPath();
        g.moveTo(0, FL * 0.5);
        g.quadraticCurveTo(FL * 0.05, 0, 0, -FL * 0.48);
        g.globalAlpha = 0.7 * a;
        g.strokeStyle = GOLD;
        g.lineWidth = 1.1;
        g.lineCap = "round";
        g.stroke();
      });
    });
  };
  return s;
}

const background = simCanvas(sky);
const over = simCanvas(feathers);

export const divin = {
  mount: (container, env) => background.mount(container, env),
  headerBackdrop: (container, env, r, anchor) => simCanvas(() => Object.assign(glory(r), { ay: anchor && anchor.y }), { local: true }).mount(container, env),
  overlay: (container, env) => over.mount(container, env),
};
