// Thème Légendaire « Cosmos » (ui/LegendCosmos.kt) : champ d'étoiles en parallaxe, lentille gravitationnelle
// sous le doigt, supernova au tap, planète à anneaux ; en-tête : les UE en orbite autour de la moyenne.
import { simCanvas, mulberry, TAU, clamp, rgba, grad, radial, conic, noteColor, numVal, line, disc, ring } from "./legend.js";

const PI = Math.PI;
const BLUE = "#9DB4FF";
const PINK = "#FF7EB6";
const ORANGE = "#FFB86B";
const WARM = "#FFF4E0";
const N_STARS = 120;
const MAX_BURSTS = 6;
const SHARDS = 14;

function cosmosSim() {
  const rnd = mulberry(4242);
  const palette = ["#FFFFFF", "#FFFFFF", "#DCE4FF", "#BFD0FF", "#FFE9C7", "#FFD1E6"];
  const stars = Array.from({ length: N_STARS }, (_, i) => ({
    color: palette[Math.floor(rnd() * palette.length)],
    layer: i < 66 ? 0 : i < 102 ? 1 : 2,
    x: rnd(),
    y: rnd(),
    size: rnd(),
    tw: 0.6 + rnd() * 2.6,
    ph: rnd() * TAU,
  }));
  const s = { w: 0, h: 0, t: 0, well: 0, wx: 0, wy: 0, wellInit: false, tilt: { x: 0, y: 0 }, bursts: [], next: 0, shoot: { age: 99, wait: 3 } };
  for (let b = 0; b < MAX_BURSTS; b++) s.bursts.push({ x: 0, y: 0, age: 99, shards: [] });
  s.resize = (w, h) => Object.assign(s, { w, h });
  s.onTap = (x, y) => {
    const b = s.bursts[s.next];
    s.next = (s.next + 1) % MAX_BURSTS;
    Object.assign(b, { x, y, age: 0 });
    b.shards = Array.from({ length: SHARDS }, (_, k) => ({ ang: ((k + rnd() * 0.8) / SHARDS) * TAU, spd: 0.55 + rnd() * 0.6 }));
  };
  s.step = (dt, p, tilt) => {
    s.t += dt;
    s.tilt = tilt;
    // Doigt posé = puits de gravité qui se creuse en douceur
    const target = p.down && p.has ? 1 : 0;
    s.well += (target - s.well) * Math.min(1, dt * (target > s.well ? 5 : 3));
    if (p.has) {
      if (!s.wellInit) Object.assign(s, { wx: p.x, wy: p.y, wellInit: true });
      else {
        const k = Math.min(1, dt * 14);
        s.wx += (p.x - s.wx) * k;
        s.wy += (p.y - s.wy) * k;
      }
    }
    for (const b of s.bursts) if (b.age < 50) b.age += dt;
    const sh = s.shoot;
    if (sh.age < 50) sh.age += dt;
    if (sh.age > 1.1) {
      sh.wait -= dt;
      if (sh.wait <= 0) {
        const a = (0.15 + rnd() * 0.35) * PI;
        const dir = rnd() < 0.5 ? 1 : -1;
        Object.assign(sh, { wait: 4 + rnd() * 6, age: 0, x: 0.1 + rnd() * 0.8, y: rnd() * 0.45, dx: Math.cos(a) * dir, dy: Math.sin(a) });
      }
    }
  };

  const nebula = (g, x, y, r, hex, a) => disc(g, x, y, r, radial(g, x, y, r, [[0, rgba(hex, a)], [0.5, rgba(hex, a * 0.45)], [1, rgba(hex, 0)]]));

  function planet(g, cx, cy, r, t) {
    const tiltA = (-18 * PI) / 180;
    const bands = [[1.42, 0.1, "rgba(242,215,176,0.6)"], [1.62, 0.2, "rgba(217,179,140,0.47)"], [1.9, 0.07, "rgba(201,162,122,0.33)"]];
    const rings = () => {
      for (const [k, wd, c] of bands) {
        const rx = r * k;
        g.globalAlpha = 1;
        g.strokeStyle = c;
        g.lineWidth = r * wd;
        g.beginPath();
        g.ellipse(0, 0, rx, rx * 0.26, 0, 0, TAU);
        g.stroke();
      }
    };
    const halfRing = (front) => {
      g.save();
      g.translate(cx, cy);
      g.rotate(tiltA);
      g.beginPath();
      g.rect(-r * 3, front ? 0 : -r * 3, r * 6, r * 3);
      g.clip();
      rings();
      if (front) {
        g.globalAlpha = 1;
        g.fillStyle = grad(g, r * 0.2, 0, r * 1.1, 0, [[0, "rgba(2,3,9,0)"], [1, "rgba(2,3,9,0.6)"]]);
        g.fillRect(r * 0.2, 0, r * 0.9, r * 0.6);
      }
      g.restore();
    };
    disc(g, cx, cy, r * 1.6, radial(g, cx, cy, r * 1.6, [[0, rgba(ORANGE, 0.18)], [1, rgba(ORANGE, 0)]]));
    halfRing(false);
    g.save();
    g.translate(cx, cy);
    g.beginPath();
    g.arc(0, 0, r, 0, TAU);
    g.clip();
    disc(g, 0, 0, r, radial(g, -r * 0.35, -r * 0.4, r * 1.6, [[0, "#FFE2B5"], [0.5, "#E39A55"], [1, "#8A4A22"]]));
    g.save();
    g.rotate(tiltA);
    for (let k = 0; k < 5; k++) {
      const yy = -r + (k + 0.5) * r * 0.4 + Math.sin(t * 0.3 + k) * r * 0.03;
      g.globalAlpha = 1;
      g.fillStyle = k % 2 === 0 ? "rgba(255,255,255,0.13)" : "rgba(122,52,16,0.15)";
      g.fillRect(-r * 1.5, yy, r * 3, r * 0.14 + k * r * 0.02);
    }
    g.restore();
    disc(g, r * 0.75, r * 0.7, r * 1.35, radial(g, r * 0.75, r * 0.7, r * 1.35, [[0, "rgba(2,3,9,0.95)"], [0.5, "rgba(2,3,9,0.85)"], [1, "rgba(2,3,9,0)"]]));
    g.restore();
    ring(g, cx, cy, r, "rgba(255,217,168,0.25)", r * 0.04);
    halfRing(true);
  }

  s.draw = (g) => {
    const { w, h, t } = s;
    if (w <= 0 || h <= 0) return;
    const tx = s.tilt.x;
    const ty = s.tilt.y;
    g.globalAlpha = 1;
    g.fillStyle = grad(g, 0, 0, 0, h, [[0, "#02030A"], [0.5, "#060A1E"], [1, "#03040D"]]);
    g.fillRect(0, 0, w, h);
    const M = Math.max(w, h);
    nebula(g, w * (0.22 + 0.08 * Math.sin(t * 0.031)) - tx * 6, h * (0.28 + 0.05 * Math.cos(t * 0.027)) - ty * 6, M * 0.55, "#3A1C8C", 0.25);
    nebula(g, w * (0.85 + 0.06 * Math.cos(t * 0.022 + 1)) - tx * 6, h * (0.62 + 0.06 * Math.sin(t * 0.019)) - ty * 6, M * 0.5, "#FF4F9A", 0.2);
    nebula(g, w * (0.4 + 0.1 * Math.sin(t * 0.017 + 2)) - tx * 6, h * (0.88 + 0.04 * Math.cos(t * 0.024)) - ty * 6, M * 0.45, "#2A5BD8", 0.2);
    nebula(g, w * (0.65 + 0.07 * Math.cos(t * 0.013 + 3)) - tx * 6, h * (0.15 + 0.04 * Math.sin(t * 0.021)) - ty * 6, M * 0.35, ORANGE, 0.13);

    const sw = s.well;
    const ein = 34 * sw;
    const fx = s.wx;
    const fy = s.wy;
    const lensOn = sw > 0.01;
    for (const st of stars) {
      const depth = st.layer + 1;
      const par = depth * 9;
      let x = (st.x + t * 0.0016 * depth) * w + tx * par;
      let y = st.y * h + ty * par;
      x = ((x % w) + w) % w;
      y = ((y % h) + h) % h;
      let boost = 1;
      if (lensOn) {
        const dx = x - fx;
        const dy = y - fy;
        const r = Math.hypot(dx, dy) + 0.01;
        if (r < ein * 9) {
          // Lentille : l'image s'écarte vers l'anneau d'Einstein, avec un léger tourbillon
          const m = (r + Math.sqrt(r * r + 4 * ein * ein)) * 0.5 / r;
          const swirl = ((ein * ein) / (r * r + ein * ein)) * 0.9 * sw;
          const cs = Math.cos(swirl);
          const sn = Math.sin(swirl);
          x = fx + (dx * cs - dy * sn) * m;
          y = fy + (dx * sn + dy * cs) * m;
          boost = Math.min(2.2, 1 + (m - 1) * 1.4);
        }
      }
      const tw = 0.55 + 0.45 * Math.sin(t * st.tw + st.ph);
      const a = clamp([0.35, 0.55, 0.8][st.layer] * tw * boost, 0, 1);
      const rad = 0.5 + st.layer * 0.55 + st.size * (0.4 + st.layer * 0.5);
      if (st.layer === 2 && st.size > 0.55) disc(g, x, y, rad * 3.2, st.color, a * 0.18);
      disc(g, x, y, rad, st.color, a);
    }

    planet(g, w * 0.82 + tx * 14, h * 0.15 + ty * 14, Math.min(w, h) * 0.105, t);

    const sh = s.shoot;
    if (sh.age < 1.1) {
      const p = sh.age / 1.1;
      const travel = M * 0.55;
      const hx = sh.x * w + sh.dx * travel * p;
      const hy = sh.y * h + sh.dy * travel * p;
      const len = 110 * (p < 0.2 ? p / 0.2 : 1);
      const fade = p > 0.7 ? (1 - p) / 0.3 : 1;
      const tx0 = hx - sh.dx * len;
      const ty0 = hy - sh.dy * len;
      line(g, tx0, ty0, hx, hy, grad(g, tx0, ty0, hx, hy, [[0, "rgba(255,255,255,0)"], [1, `rgba(255,255,255,${0.85 * fade})`]]), 1.6);
      disc(g, hx, hy, 4, "#fff", 0.25 * fade);
      disc(g, hx, hy, 1.4, "#fff", fade);
    }

    if (lensOn) {
      const R = ein * 3.2 + 1;
      disc(g, fx, fy, R, radial(g, fx, fy, R, [[0, rgba(BLUE, 0.22 * sw)], [0.45, rgba(PINK, 0.08 * sw)], [1, rgba(BLUE, 0)]]));
      g.save();
      g.translate(fx, fy);
      g.rotate(((t * 40) % 360) * (PI / 180));
      ring(g, 0, 0, ein * 1.25, conic(g, 0, 0, [rgba(ORANGE, 0), rgba(ORANGE, 0.55 * sw), rgba(PINK, 0.35 * sw), rgba(BLUE, 0), rgba(ORANGE, 0)]), 3);
      g.restore();
      ring(g, fx, fy, ein, `rgba(255,255,255,${0.35 * sw})`, 1);
      const C = ein * 0.62 + 0.5;
      disc(g, fx, fy, C, radial(g, fx, fy, C, [[0, `rgba(0,0,0,${0.95 * sw})`], [0.7, `rgba(0,0,0,${0.8 * sw})`], [1, "rgba(0,0,0,0)"]]));
    }

    for (const b of s.bursts) {
      if (b.age > 1.4) continue;
      const p = b.age / 1.4;
      const e = 1 - (1 - p) ** 3;
      const fade = 1 - p;
      const maxR = 95;
      if (p < 0.35) {
        const f = 1 - p / 0.35;
        disc(g, b.x, b.y, 26, radial(g, b.x, b.y, 26, [[0, `rgba(255,255,255,${f})`], [0.5, rgba(ORANGE, 0.5 * f)], [1, rgba(ORANGE, 0)]]));
      }
      ring(g, b.x, b.y, e * maxR, BLUE, 3.5 * fade + 0.5, 0.7 * fade);
      ring(g, b.x, b.y, e * maxR * 0.82, PINK, 1.5 * fade + 0.3, 0.35 * fade);
      b.shards.forEach((sd, k) => {
        const dx = Math.cos(sd.ang);
        const dy = Math.sin(sd.ang);
        const d = e * maxR * 1.1 * sd.spd;
        const l = 7 * fade + 1;
        line(g, b.x + dx * d, b.y + dy * d, b.x + dx * (d + l), b.y + dy * (d + l), [BLUE, PINK, ORANGE][k % 3], 1.8, fade);
      });
    }
  };
  return s;
}

// ---------------------------------------------------------------------
// En-tête : la moyenne est l'astre central, les UE gravitent autour
// ---------------------------------------------------------------------

const ORBIT_TILT = [-10, 7, -16, 12, -4, 18, -20, 3];
const ORBIT_FLAT = [0.3, 0.26, 0.34, 0.24, 0.32, 0.28, 0.3, 0.26];
const ORBIT_TURNS = [9, 7, 5, 4, 3, 3, 2, 2];

function headerSim(r) {
  const ues = (r && r.ues) || [];
  const colors = ues.map((u) => noteColor(numVal(u.moyenne)));
  const codes = ues.map((u) => String(u.code || ""));
  const phases = ues.map((_, i) => (i * 0.37 + 0.11) % 1);
  const s = { w: 0, h: 0, t: 0 };
  s.resize = (w, h) => Object.assign(s, { w, h });
  s.step = (dt) => {
    s.t += dt;
  };

  function uePlanet(g, i, x, y, depth, star, coronaR) {
    const col = colors[i];
    const scale = 0.72 + 0.28 * depth;
    let a = 0.4 + 0.6 * (depth * 0.5 + 0.5);
    if (depth < 0) {
      const d = Math.hypot(x - star[0], y - star[1]);
      if (d < coronaR * 0.55) a *= 0.35 + 0.65 * (d / (coronaR * 0.55));
    }
    const pr = 5.5 * scale;
    disc(g, x, y, pr * 2.3, col, 0.22 * a);
    disc(g, x, y, pr, radial(g, x - pr * 0.45, y - pr * 0.45, pr * 2.1, [[0, `rgba(255,255,255,${a})`], [0.5, rgba(col, a)], [1, `rgba(0,0,0,${a})`]]));
    if (i % 3 === 1) {
      g.globalAlpha = 0.45 * a;
      g.strokeStyle = "#fff";
      g.lineWidth = 0.8;
      g.beginPath();
      g.ellipse(x, y, pr * 1.8, pr * 0.5, 0, 0, TAU);
      g.stroke();
    }
    const la = clamp((a - 0.55) / 0.45, 0, 1);
    if (la > 0.05) {
      g.globalAlpha = la * 0.9;
      g.fillStyle = "#DDE3FF";
      g.font = "600 8px system-ui, sans-serif";
      g.textBaseline = "middle";
      g.fillText(codes[i], x + pr + 3, y);
    }
  }

  s.draw = (g) => {
    const { w, h } = s;
    if (w <= 0 || h <= 0) return;
    const tc = (s.t / 120) % 1;
    const n = colors.length;
    const cx = 78;
    const cy = s.ay ?? h * 0.4;
    const minRx = 104;
    const maxRx = Math.max(minRx, w * 0.66);
    const step = n > 1 ? Math.min(30, (maxRx - minRx) / (n - 1)) : 0;
    const coronaR = 92;
    const pts = [];
    for (let i = 0; i < n; i++) {
      const k = i % ORBIT_TILT.length;
      const rx = minRx + i * step;
      const ry = rx * ORBIT_FLAT[k];
      const th = TAU * (ORBIT_TURNS[k] * tc + phases[i]);
      const ex = rx * Math.cos(th);
      const ey = ry * Math.sin(th);
      const phi = (ORBIT_TILT[k] * PI) / 180;
      pts.push([cx + ex * Math.cos(phi) - ey * Math.sin(phi), cy + ex * Math.sin(phi) + ey * Math.cos(phi), Math.sin(th), rx, ry, phi]);
    }
    // Orbites en pointillés
    g.setLineDash && g.setLineDash([3, 5]);
    for (const [, , , rx, ry, phi] of pts) {
      g.globalAlpha = 0.22;
      g.strokeStyle = BLUE;
      g.lineWidth = 0.8;
      g.beginPath();
      g.ellipse(cx, cy, rx, ry, phi, 0, TAU);
      g.stroke();
    }
    g.setLineDash && g.setLineDash([]);
    pts.forEach(([x, y, d], i) => d < 0 && uePlanet(g, i, x, y, d, [cx, cy], coronaR));
    // L'astre : couronne qui respire + éclat horizontal
    const cr = coronaR * (1 + 0.05 * Math.sin(tc * TAU * 30));
    disc(g, cx, cy, cr, radial(g, cx, cy, cr, [[0, rgba(WARM, 0.3)], [0.35, rgba(ORANGE, 0.14)], [0.7, rgba(PINK, 0.05)], [1, rgba(PINK, 0)]]));
    const flare = 170;
    line(g, cx - flare, cy, cx + flare, cy, grad(g, cx - flare, 0, cx + flare, 0, [[0, rgba(BLUE, 0)], [0.25, rgba(BLUE, 0.35)], [0.5, "rgba(255,255,255,0.45)"], [0.75, rgba(BLUE, 0.35)], [1, rgba(BLUE, 0)]]), 1, 1);
    pts.forEach(([x, y, d], i) => d >= 0 && uePlanet(g, i, x, y, d, [cx, cy], coronaR));
  };
  return s;
}

const background = simCanvas(cosmosSim);

export const cosmos = {
  mount: (container, env) => background.mount(container, env),
  headerBackdrop: (container, env, r, anchor) => simCanvas(() => Object.assign(headerSim(r), { ay: anchor && anchor.y }), { local: true }).mount(container, env),
};
