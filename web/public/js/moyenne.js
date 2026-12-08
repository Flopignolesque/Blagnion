// Moyenne générale animée à l'affichage (ui/Style2.kt : AnimatedMoyenne) :
// défilement de 0 à la valeur, ou rouleaux de machine à sous (Casino) qui se calent un par un.
// Une seule fois par valeur et par thème ; rien si mouvement réduit.
import { fmt, num } from "./state.js";

let done = "";

export function animateMoyenne(span, value, kind, themeId) {
  const target = num(value);
  const key = `${themeId}|${value}`;
  if (target == null || done === key) return;
  done = key;
  if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) return;
  const final = fmt(target);
  const t0 = performance.now();
  if (kind === "Slot") {
    const steps = 14;
    let i = 0;
    const tick = () => {
      if (!span.isConnected) return;
      if (i >= steps) {
        span.textContent = final;
        return;
      }
      const locked = Math.floor((final.length * i) / steps);
      span.textContent = final.slice(0, locked) + [...final.slice(locked)].map((c) => (/\d/.test(c) ? String(Math.floor(Math.random() * 10)) : c)).join("");
      i++;
      setTimeout(tick, 70);
    };
    tick();
    return;
  }
  const ease = (x) => 1 - Math.pow(1 - x, 3);
  const frame = (now) => {
    if (!span.isConnected) return;
    const x = Math.min(1, (now - t0) / 900);
    span.textContent = x >= 1 ? final : fmt(target * ease(x));
    if (x < 1) requestAnimationFrame(frame);
  };
  span.textContent = fmt(0);
  requestAnimationFrame(frame);
}
