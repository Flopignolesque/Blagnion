# Mails et Iris en sites intégrés + barre 3×2 — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Les onglets Mails (webmail Partage) et Iris (Moodle de l'IUT) affichent les vrais sites, avec connexion automatique. Les notifs de mails restent. La barre du bas passe à 6 onglets en 3×2.

**Architecture:** Un composant `SiteTab` réutilisable : une WebView par site, gardée en vie quand on change d'onglet, avec remplissage auto du CAS (même règles de confiance que ScoDoc). Mails = `https://mail.univ-tlse2.fr/mail`, Iris = `https://iris.univ-tlse2.fr/course/index.php?categoryid=560`. L'interface custom des mails (liste, lecture, liaison, MIME) est supprimée. Les notifs et le badge gardent l'API REST Zimbra, sur l'adresse fixe.

**Tech Stack:** Kotlin, Jetpack Compose, WebView, `CasHttp`, WorkManager.

**Spec:** demandes en chat du 2026-12-07/08 : interface Partage d'origine, notifs gardées, Iris intégré (interface du site, connexion auto), barre du bas en 3×2.

## Global Constraints

- `MAIL_URL = "https://mail.univ-tlse2.fr/mail"`, `MAIL_BASE = "https://mail.univ-tlse2.fr"`, `IRIS_URL = "https://iris.univ-tlse2.fr/course/index.php?categoryid=560"`.
- Mot de passe envoyé seulement en HTTPS, au formulaire du même hôte, et seulement à `prefs.casHost` ou à un hôte CAS accepté par toi (bandeau, une seule fois, stocké dans `prefs.extraCasHosts`).
- Un seul envoi auto du formulaire par chargement d'onglet (pas de boucle si le mot de passe est refusé).
- Pas de `addJavascriptInterface` dans ces WebView.
- Liens vers un autre site que celui de l'onglet ou le CAS → navigateur externe.
- Le thème ne s'applique pas au contenu de ces onglets (c'est le site tel quel).
- Onglets : Accueil, Notes, Absences, EDT, Mails, Iris. Nouveautés reste accessible par la cloche en haut.

## Review Focus

1. Mot de passe refusé par le CAS → le formulaire reste affiché, pas de renvoi en boucle.
2. Retour du téléphone dans un onglet site → page précédente du site, puis Accueil.
3. Pièce jointe Moodle ou mail → téléchargement visible dans Téléchargements ; joindre un fichier ouvre le sélecteur.
4. API Zimbra indisponible → pas de notif, pas de badge, et Paramètres affiche « Notifications de mails indisponibles » au lieu d'un faux « 0 ».
5. Ancienne adresse de boîte enregistrée (ENT) → remplacée par `MAIL_BASE` au démarrage.

---

### Task 1: `SiteTab` + onglets Mails et Iris, suppression de l'interface custom

**Files:**
- Create: `app/src/main/java/fr/scodocprime/app/ui/site/SiteTab.kt`
- Create: `app/src/main/java/fr/scodocprime/app/data/CasTrust.kt` ; Test: `app/src/test/java/fr/scodocprime/app/data/CasTrustTest.kt` (ajouté au script `scripts/edt-test-local.sh`)
- Modify: `ui/MainViewModel.kt` (`Tab.Iris`, retrait de `Route.MailMessage`, ticks d'actualisation), `ui/MainScreen.kt`, `ui/LoginScreen.kt` (`HAS_PASSWORD_JS` en `internal`), `data/CasHttp.kt` (utilise `CasTrust`), `data/Prefs.kt` (`extraCasHosts: Set<String>`, migration `partageBase`), `ui/SettingsScreen.kt` (section Messagerie simplifiée)
- Delete: `ui/mail/MailScreens.kt`, `ui/mail/MailViewModel.kt`, `mail/Mime.kt` et ses tests

**Interfaces:**
- Produces: `object CasTrust { fun canSendPassword(pageUrl: String, formAction: String, serviceBase: String, trusted: Set<String>): Boolean }` ; `@Composable fun SiteTab(key: String, startUrl: String, vm: MainViewModel, refreshTick: Int)` ; `class SiteWebViews` (holder des WebView, gardé dans `Tabs` avec `remember`).

- [ ] **Step 1: Tests qui échouent** (`CasTrustTest`) : `sendsToKnownCasOverHttps` (vrai), `refusesHttpForm` (faux), `refusesFormOnOtherHost` (faux), `refusesUnknownHost` (faux), `serviceHostItselfIsTrusted` (vrai).
- [ ] **Step 2:** échec constaté, implémenter `CasTrust`, brancher dans `CasHttp.login`, tests verts.
- [ ] **Step 3:** `SiteTab` : JS + DOM storage + cookies tiers ; `onPageFinished` → si champ mot de passe sur un hôte de confiance : `vm.fillScript(submit = vm.autoLogin && !autoSubmitted)` ; sur un autre hôte HTTPS avec mot de passe : bandeau « Remplir avec tes identifiants Blagnion sur <hôte> ? » [Remplir] [Non] → [Remplir] ajoute l'hôte à `extraCasHosts`. `BackHandler` → `goBack()` si possible. `DownloadListener` → `DownloadManager` (cookies de la page transmis). `onShowFileChooser` → sélecteur de fichiers. Liens hors site/CAS → navigateur. Barre de progression fine en haut.
- [ ] **Step 4:** brancher Mails et Iris dans `MainScreen` ; bouton Actualiser → `reload()` ; supprimer les fichiers de l'interface custom.
- [ ] **Step 5:** CI verte ; test manuel : Mails et Iris s'ouvrent connectés, retour, téléchargement d'un PDF Moodle.
- [ ] **Step 6: Commit** `Mails et Iris : sites intégrés avec connexion automatique`.

### Task 2: Notifs et badge de mails sur l'adresse fixe

**Files:**
- Modify: `mail/PartageClient.kt` (base = `MAIL_BASE`, `probe` exige la clé `m` ou un objet vide venant de `mail.univ-tlse2.fr`), `work/NotesWorker.kt`, `data/Prefs.kt` (`mailApiOk: Boolean?`), `ui/SettingsScreen.kt`
- Test: `app/src/test/java/fr/scodocprime/app/mail/MailTest.kt`

**Interfaces:**
- Consumes: `parseInbox`, `newMails` (existants), `CasTrust` (tâche 1).
- Produces: `fun isZimbraInbox(json: String): Boolean` (Kotlin pur, `mail/Mail.kt`).

- [ ] **Step 1: Test qui échoue** `zimbraInboxRecognized` : `{"m":[…]}` → vrai ; `{}` → vrai ; `{"error":"x"}` → faux ; `{"Code":{"Value":"soap:Sender"}}` → faux ; `"<html>"` → faux.
- [ ] **Step 2:** échec, implémenter, tests verts.
- [ ] **Step 3:** `PartageClient` n'accepte que `isZimbraInbox` ; le worker note `mailApiOk` ; badge Mails = non-lus de l'API si `mailApiOk == true`, sinon pas de badge ; Paramètres : « Notifications de mails » + état (« OK », « indisponibles : ouvre l'onglet Mails pour te connecter »).
- [ ] **Step 4:** CI verte ; test manuel : « Vérifier maintenant » avec un mail non lu reçu après la dernière vérif → notif.
- [ ] **Step 5: Commit** `Mails : notifs et badge sur mail.univ-tlse2.fr`.

### Task 3: Barre du bas 3×2

**Files:**
- Create: `app/src/main/java/fr/scodocprime/app/ui/BottomTabs.kt`
- Modify: `ui/MainScreen.kt` (remplace le `NavigationBar`)

**Interfaces:**
- Produces: `@Composable fun BottomTabs(vm: MainViewModel)`.

Disposition choisie : **glisser vers le haut**. Repos : une rangée de 3 (celle qui contient l'onglet actif) + une poignée. Tirer la barre vers le haut (ou toucher la poignée) déplie la 2e rangée au-dessus ; choisir un onglet ou glisser vers le bas la replie. Rangée 1 : Accueil, Notes, Absences ; rangée 2 : EDT, Mails, Iris. Badges conservés (Mails, et un point sur la poignée si un badge est caché) ; libellés du thème pour Accueil/Notes/Absences/EDT.

- [ ] **Step 1:** implémenter (`AnimatedVisibility` pour la rangée dépliée, `draggable` vertical : seuil 24 dp) ; l'onglet actif est mis en évidence comme aujourd'hui ; retour du téléphone replie la barre si elle est dépliée.
- [ ] **Step 2:** CI verte ; test manuel sur petit écran : les 6 onglets sont atteignables, rien n'est coupé.
- [ ] **Step 3: Commit** `Barre du bas : 6 onglets en 3×2`.
