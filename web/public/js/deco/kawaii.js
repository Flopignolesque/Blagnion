// Kawaii, portage de ui/Kawaii.kt : fond rose (voile du thème) avec cœurs et étincelles qui montent,
// et la mascotte originale (res/drawable/kawaii_mascot.xml) en SVG dans l'en-tête.
import { el } from "../dom.js";
import { canvasDeco } from "./canvas.js";

const TAU = Math.PI * 2;

function heart(g, x, y, r) {
  g.beginPath();
  g.moveTo(x, y + r * 0.9);
  g.bezierCurveTo(x - r * 1.6, y - r * 0.2, x - r * 0.6, y - r * 1.3, x, y - r * 0.4);
  g.bezierCurveTo(x + r * 0.6, y - r * 1.3, x + r * 1.6, y - r * 0.2, x, y + r * 0.9);
  g.fill();
}

function star(g, x, y, r) {
  g.beginPath();
  g.moveTo(x, y - r * 1.6);
  g.lineTo(x + r * 0.4, y - r * 0.4);
  g.lineTo(x + r * 1.6, y);
  g.lineTo(x + r * 0.4, y + r * 0.4);
  g.lineTo(x, y + r * 1.6);
  g.lineTo(x - r * 0.4, y + r * 0.4);
  g.lineTo(x - r * 1.6, y);
  g.lineTo(x - r * 0.4, y - r * 0.4);
  g.closePath();
  g.fill();
}

export const kawaii = canvasDeco({
  init: () => ({ seeds: Array.from({ length: 22 }, () => [Math.random(), Math.random(), Math.random()]) }),
  paint(g, w, h, t, st, env) {
    const p = (t / 4) % 1;
    const dark = !!(env.document && env.document.documentElement && env.document.documentElement.classList.contains("mode-dark"));
    const gr = g.createLinearGradient(0, 0, w, h);
    gr.addColorStop(0, dark ? "rgba(155,93,229,0.18)" : "rgba(255,46,147,0.10)");
    gr.addColorStop(1, dark ? "rgba(255,140,198,0.16)" : "rgba(0,183,240,0.10)");
    g.fillStyle = gr;
    g.fillRect(0, 0, w, h);
    for (const [x, y0, s] of st.seeds) {
      const y = ((((y0 - p * (0.15 + s * 0.2)) % 1) + 1) % 1) * h;
      const r = 3 + s * 6;
      const a = 0.25 + 0.45 * Math.abs(Math.sin((p + s) * TAU));
      g.globalAlpha = a;
      if (s > 0.5) {
        g.fillStyle = "#FFF59D";
        star(g, x * w, y, r * 0.7);
      } else {
        g.fillStyle = dark ? "#FF8CC6" : "#FF5FAF";
        heart(g, x * w, y, r);
      }
    }
    g.globalAlpha = 1;
  },
});

// Mascotte : chemins du vecteur Android, mêmes couleurs.
const MASCOT = [
  ["#FF7BC0", "M40,78 L52,16 L88,52 Z"],
  ["#FF7BC0", "M160,78 L148,16 L112,52 Z"],
  ["#FFC2E0", "M50,64 L57,32 L76,52 Z"],
  ["#FFC2E0", "M150,64 L143,32 L124,52 Z"],
  ["#FF7BC0", "M100,36 C150,36 176,76 172,126 C170,160 160,184 150,190 L50,190 C40,184 30,160 28,126 C24,76 50,36 100,36 Z"],
  ["#FF5FAF", "M30,120 C10,140 12,175 30,192 C36,170 40,150 44,130 Z"],
  ["#FF5FAF", "M170,120 C190,140 188,175 170,192 C164,170 160,150 156,130 Z"],
  ["#FFEBDD", "M100,62 C138,62 150,96 150,122 C150,156 128,176 100,176 C72,176 50,156 50,122 C50,96 62,62 100,62 Z"],
  ["#FF7BC0", "M48,112 C50,70 74,48 100,48 C126,48 150,70 152,112 C142,98 132,88 124,76 C120,92 110,98 100,100 C103,88 99,80 92,74 C85,92 70,102 48,112 Z"],
  ["#3A1B4F", "M67,122 a13,17 0 1,0 26,0 a13,17 0 1,0 -26,0 Z"],
  ["#3A1B4F", "M107,122 a13,17 0 1,0 26,0 a13,17 0 1,0 -26,0 Z"],
  ["#B46CFF", "M70,128 a10,10 0 1,0 20,0 a10,10 0 1,0 -20,0 Z"],
  ["#B46CFF", "M110,128 a10,10 0 1,0 20,0 a10,10 0 1,0 -20,0 Z"],
  ["#FFFFFF", "M71,113 a5,5 0 1,0 10,0 a5,5 0 1,0 -10,0 Z"],
  ["#FFFFFF", "M111,113 a5,5 0 1,0 10,0 a5,5 0 1,0 -10,0 Z"],
  ["#FFFFFF", "M84,131 a2.5,2.5 0 1,0 5,0 a2.5,2.5 0 1,0 -5,0 Z"],
  ["#FFFFFF", "M124,131 a2.5,2.5 0 1,0 5,0 a2.5,2.5 0 1,0 -5,0 Z"],
  ["#FF5C9E88", "M56,148 a11,6 0 1,0 22,0 a11,6 0 1,0 -22,0 Z"],
  ["#FF5C9E88", "M122,148 a11,6 0 1,0 22,0 a11,6 0 1,0 -22,0 Z"],
  ["#FFE14D", "M128,52 L146,42 L146,62 Z M164,52 L146,42 L146,62 Z"],
  ["#FFB800", "M141,52 a5,5 0 1,0 10,0 a5,5 0 1,0 -10,0 Z"],
  ["#FFE14D", "M30,30 L34,40 L44,44 L34,48 L30,58 L26,48 L16,44 L26,40 Z"],
];

/** Mascotte du thème Kawaii (en haut à droite de l'accueil). */
export function kawaiiMascot() {
  return el(
    "svg",
    { class: "kawaii-mascot", viewBox: "0 0 200 200", "aria-hidden": "true", focusable: "false" },
    MASCOT.map(([fill, d]) => el("path", { fill, d })),
    el("path", { d: "M89,150 Q94.5,158 100,150 Q105.5,158 111,150", fill: "none", stroke: "#3A1B4F", "stroke-width": 3, "stroke-linecap": "round" }),
  );
}
