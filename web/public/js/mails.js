// Onglet Mails : la messagerie de l'université s'ouvre dans un nouvel onglet, avec la connexion ENT du navigateur.
// Blagnion ne passe jamais par ses serveurs pour lire tes mails.
import { el } from "./dom.js";
import { icon } from "./tabs.js";

export const MAIL_URL = "https://mail.univ-tlse2.fr";

export function mailsScreen() {
  return el(
    "main",
    { class: "screen" },
    el("h1", { class: "page-title", text: "Mails" }),
    el(
      "section",
      { class: "card mail-card" },
      el("span", { class: "mail-ic" }, icon("mail")),
      el("h2", { text: "Ta messagerie de l'université" }),
      el("p", { class: "meta", text: "Elle s'ouvre dans un nouvel onglet, avec tes identifiants ENT. Tes mails ne passent jamais par Blagnion." }),
      el("a", { class: "btn primary mail-open", href: MAIL_URL }, "Ouvrir la messagerie"),
      el("p", { class: "meta", text: "Astuce : sur iPhone, ajoute aussi la messagerie à l'écran d'accueil depuis Safari (Partager › Sur l'écran d'accueil)." }),
    ),
  );
}
