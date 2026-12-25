import { el } from "./dom.js";
import { state } from "./state.js";

const ICONS = {
  home: "M10 20v-6h4v6h5v-8h3L12 3 2 12h3v8z",
  list: "M3 13h2v-2H3v2zm0 4h2v-2H3v2zm0-8h2V7H3v2zm4 4h14v-2H7v2zm0 4h14v-2H7v2zM7 7v2h14V7H7z",
  date: "M9 11H7v2h2v-2zm4 0h-2v2h2v-2zm4 0h-2v2h2v-2zm2-7h-1V2h-2v2H8V2H6v2H5c-1.11 0-1.99.9-1.99 2L3 20c0 1.1.89 2 2 2h14c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 16H5V9h14v11z",
  mail: "M20 4H4c-1.1 0-1.99.9-1.99 2L2 18c0 1.1.9 2 2 2h16c1.1 0 2-.9 2-2V6c0-1.1-.9-2-2-2zm0 4-8 5-8-5V6l8 5 8-5v2z",
  menu: "M3 18h18v-2H3v2zm0-5h18v-2H3v2zm0-7v2h18V6H3z",
  warning: "M1 21h22L12 2 1 21zm12-3h-2v-2h2v2zm0-4h-2v-4h2v4z",
  school: "M5 13.18v4L12 21l7-3.82v-4L12 17l-7-3.82zM12 3 1 9l11 6 9-4.91V17h2V9L12 3z",
  bell: "M12 22c1.1 0 2-.9 2-2h-4c0 1.1.89 2 2 2zm6-6v-5c0-3.07-1.64-5.64-4.5-6.32V4c0-.83-.67-1.5-1.5-1.5s-1.5.67-1.5 1.5v.68C7.63 5.36 6 7.92 6 11v5l-2 2v1h16v-1l-2-2z",
  settings: "M19.14 12.94c.04-.3.06-.61.06-.94 0-.32-.02-.64-.07-.94l2.03-1.58a.49.49 0 0 0 .12-.61l-1.92-3.32a.49.49 0 0 0-.59-.22l-2.39.96a7 7 0 0 0-1.62-.94l-.36-2.54a.48.48 0 0 0-.48-.41h-3.84a.47.47 0 0 0-.47.41l-.36 2.54a7.4 7.4 0 0 0-1.62.94l-2.39-.96a.48.48 0 0 0-.59.22L2.74 8.87a.47.47 0 0 0 .12.61l2.03 1.58c-.05.3-.09.63-.09.94s.02.64.07.94l-2.03 1.58a.49.49 0 0 0-.12.61l1.92 3.32c.12.22.37.29.59.22l2.39-.96c.5.38 1.03.7 1.62.94l.36 2.54c.05.24.24.41.48.41h3.84c.24 0 .44-.17.47-.41l.36-2.54a7 7 0 0 0 1.62-.94l2.39.96c.22.08.47 0 .59-.22l1.92-3.32a.48.48 0 0 0-.12-.61l-2.01-1.58zM12 15.6a3.6 3.6 0 1 1 0-7.2 3.6 3.6 0 0 1 0 7.2z",
  chevron: "M10 6 8.59 7.41 13.17 12l-4.58 4.59L10 18l6-6z",
  search: "M15.5 14h-.79l-.28-.27a6.5 6.5 0 1 0-.7.7l.27.28v.79l5 4.99L20.49 19l-4.99-5zm-6 0a4.5 4.5 0 1 1 0-9 4.5 4.5 0 0 1 0 9z",
  external: "M19 19H5V5h7V3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14c1.1 0 2-.9 2-2v-7h-2v7zM14 3v2h3.59l-9.83 9.83 1.41 1.41L19 6.41V10h2V3h-7z",
};

export const icon = (name, cls = "ic") =>
  el("svg", { class: cls, viewBox: "0 0 24 24", "aria-hidden": "true", focusable: "false" }, el("path", { d: ICONS[name] || "", fill: "currentColor" }));

const TABS = [];
const PLUS = [];

export function registerTab(t) {
  const i = TABS.findIndex((x) => x.id === t.id);
  if (i >= 0) TABS[i] = { ...TABS[i], ...t };
  else TABS.push(t);
}

export function registerPlusEntry(e) {
  const i = PLUS.findIndex((x) => x.id === e.id);
  if (i >= 0) PLUS[i] = { ...PLUS[i], ...e };
  else PLUS.push(e);
}

export const tabs = () => TABS;

export function tabBar(setTab) {
  return el(
    "nav",
    { class: "tabs", "aria-label": "Sections" },
    TABS.map((t) => {
      const badge = t.badge ? t.badge() : 0;
      return el(
        "button",
        { type: "button", class: "tab", "data-tab": t.id, "aria-current": state.tab === t.id ? "page" : null, on: { click: () => setTab(t.id) } },
        el("span", { class: "tab-ic" }, icon(t.icon), badge ? el("span", { class: "badge", text: badge > 99 ? "99+" : String(badge) }) : null),
        el("span", { class: "tab-label", text: t.label }),
      );
    }),
  );
}

export function plusScreen() {
  return el(
    "main",
    { class: "screen" },
    el("h1", { class: "page-title", text: "Plus" }),
    el(
      "ul",
      { class: "plus" },
      PLUS.map((e) => {
        const badge = e.badge ? e.badge() : 0;
        const inner = [
          el("span", { class: "plus-ic" }, icon(e.icon), badge ? el("span", { class: "badge", text: badge > 99 ? "99+" : String(badge) }) : null),
          el("span", { class: "row-title", text: e.label }),
          icon(e.href ? "external" : "chevron", "ic chev"),
        ];
        return el(
          "li",
          {},
          e.href
            ? el("a", { class: "card plus-entry", "data-k": e.id, href: e.href }, inner)
            : el("button", { class: "card plus-entry", type: "button", "data-k": e.id, on: { click: () => e.open() } }, inner),
        );
      }),
    ),
  );
}

registerTab({ id: "plus", label: "Plus", icon: "menu", screen: plusScreen });
for (const [id, label, ic] of [["accueil", "Accueil", "home"], ["notes", "Notes", "list"], ["edt", "EDT", "date"], ["mails", "Mails", "mail"]].reverse()) {
  TABS.unshift({ id, label, icon: ic, screen: () => el("main", { class: "screen" }) });
}
