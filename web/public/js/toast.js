import { el } from "./dom.js";

let timer = null;
export function toast(text, bad = false) {
  let t = document.getElementById("toast");
  if (!t) {
    t = el("div", { id: "toast", class: "toast", role: "status", "aria-live": "polite" });
    document.body.appendChild(t);
  }
  t.textContent = text;
  t.className = "toast show" + (bad ? " bad" : "");
  clearTimeout(timer);
  timer = setTimeout(() => (t.className = "toast"), 3200);
}
