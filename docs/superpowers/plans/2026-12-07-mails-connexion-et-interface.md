# Mails : connexion auto + interface native propre — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Dans l'onglet Mails, les identifiants se remplissent tout seuls, l'appli reconnaît le webmail de façon fiable et bascule sur sa propre liste de mails, avec une page neutre (sans thème) et soignée.

**Architecture:** L'écran de liaison (`MailSetup`) gagne le remplissage du formulaire CAS (même script que la connexion ScoDoc), avec un hôte CAS « Partage » appris seulement après ton accord s'il diffère de celui de ScoDoc. La détection du webmail réessaie au lieu d'abandonner après le premier chargement, et dit pourquoi elle échoue. Les écrans Mails sont enveloppés dans `MailSurface`, un thème Material neutre (clair/sombre selon le réglage de l'appli), sans couleurs ni effets du thème équipé.

**Tech Stack:** Kotlin, Jetpack Compose (Material 3), WebView, `CasHttp` (existant).

**Spec:** demande en chat du 2026-12-07 : « les identifiants se remplissent pas tout seul », « c'est l'interface de base, y a pas moyen de custom comme pour ScoDoc avec les notes ? », « je veux pas que le thème joue dans les mails par contre la page doit rester clean ».

## Diagnostic

1. **Pas de remplissage** : `ui/mail/MailScreens.kt` (`MailSetup`) charge l'ENT dans une WebView nue. Le remplissage n'existe que dans `ui/LoginScreen.kt` (écran ScoDoc). De plus, l'ENT peut passer par un CAS différent de celui de ScoDoc (`prefs.casHost`), auquel l'appli refuse d'envoyer le mot de passe.
2. **Webmail brut au lieu de la liste** : `MailSetup.check()` ne teste chaque site qu'**une fois** (`tried`). Le premier chargement du webmail arrive souvent avant que la session Zimbra soit posée (retour du CAS), le test échoue, et le site n'est plus jamais retesté. L'utilisateur reste dans l'interface du webmail.

## Global Constraints

- Le mot de passe n'est envoyé qu'en HTTPS, à un formulaire du même hôte que la page, et seulement à `prefs.casHost` ou à `prefs.partageCasHost` (appris avec ton accord explicite).
- Pas de pont JavaScript (`addJavascriptInterface`) dans les WebView des mails.
- Les écrans Mails n'utilisent ni les couleurs, ni la typo, ni les effets (`EdtTouchFx`, décors) du thème équipé. Barres du haut et du bas : inchangées.
- Clair/sombre des mails = réglage Système/Clair/Sombre de l'appli (`prefs.theme`).
- Pas de nouvelle dépendance.

## Review Focus

1. CAS de l'ENT ≠ CAS de ScoDoc → bandeau « Remplir avec tes identifiants ? », jamais d'envoi silencieux.
2. Session Zimbra posée quelques secondes après l'affichage du webmail → la détection doit finir par réussir sans bouton.
3. Identifiants refusés par le CAS (mot de passe changé) → pas de boucle d'envois automatiques : un seul envoi auto par écran.
4. Mode sombre système avec un thème clair équipé → mails en sombre, lisibles.
5. Détection impossible (API fermée) → message clair avec la raison, pas un écran figé.

---

### Task 1: Hôte CAS de confiance pour Partage (Kotlin pur + prefs)

**Files:**
- Create: `app/src/main/java/fr/scodocprime/app/data/CasTrust.kt`
- Modify: `app/src/main/java/fr/scodocprime/app/data/CasHttp.kt` (`login` : utiliser `CasTrust`), `data/Prefs.kt` (`partageCasHost: String?`), `mail/PartageClient.kt` (accepter `prefs.partageCasHost`)
- Test: `app/src/test/java/fr/scodocprime/app/data/CasTrustTest.kt` ; ajouter `data/CasTrust.kt` et ce test au script `scripts/edt-test-local.sh`

**Interfaces:**
- Produces: `object CasTrust { fun canSendPassword(pageUrl: String, formAction: String, serviceBase: String, trustedCasHosts: Set<String>, allowLearn: Boolean): Boolean }` ; `CasHttp.login(page, base, allowLearnCas, extraTrusted: Set<String> = emptySet())`.

- [ ] **Step 1: Tests qui échouent** (`CasTrustTest`) :
  - `sendsToKnownCasOverHttps` : page et action sur `https://cas.univ-tlse2.fr/...`, `trusted = {"cas.univ-tlse2.fr"}` → `true`.
  - `refusesHttpOrOtherFormHost` : action en `http://` → `false` ; action sur `https://evil.fr/` → `false`.
  - `refusesUnknownHostUnlessLearning` : hôte hors liste, `allowLearn = false` → `false` ; `allowLearn = true` → `true`.
  - `serviceHostItselfIsTrusted` : page = hôte de `serviceBase` → `true`.
- [ ] **Step 2:** lancer `bash scripts/edt-test-local.sh` → échec (référence inconnue).
- [ ] **Step 3:** implémenter `CasTrust` (règles actuelles de `CasHttp.login` déplacées ici) ; `CasHttp.login` l'appelle avec `setOfNotNull(prefs.casHost) + extraTrusted` ; `PartageClient` passe `setOfNotNull(prefs.partageCasHost)`.
- [ ] **Step 4:** tests verts.
- [ ] **Step 5: Commit** `CAS : règles de confiance testées, hôte CAS Partage`.

### Task 2: Remplissage auto + détection fiable dans `MailSetup`

**Files:**
- Modify: `app/src/main/java/fr/scodocprime/app/ui/mail/MailScreens.kt` (`MailSetup`), `mail/PartageClient.kt` (`probe`)
- Test: `app/src/test/java/fr/scodocprime/app/mail/MailTest.kt`

**Interfaces:**
- Consumes: `MainViewModel.fillScript(submit: Boolean): String?` (existant), `Prefs.casHost`, `Prefs.partageCasHost` (tâche 1).
- Produces: `data class Probe(val ok: Boolean, val code: Int, val finalUrl: String)` ; `suspend fun PartageClient.Companion.probe(context, origin): Probe` ; `fun probeHint(p: Probe): String` (Kotlin pur, dans `mail/Mail.kt`).

- [ ] **Step 1: Test qui échoue** `probeHintExplainsFailure` : `probeHint(Probe(false, 401, "https://x/home/~/inbox"))` contient `"pas encore connecté"` ; code 404 → contient `"pas un webmail Partage"` ; `finalUrl` sur un autre hôte → contient `"redirigé"`.
- [ ] **Step 2:** échec constaté, puis implémenter `Probe`, `probeHint`, et `probe` qui renvoie `Probe`. Tests verts.
- [ ] **Step 3: Remplissage.** Dans `onPageFinished` : si l'URL est en HTTPS et que la page a un champ mot de passe (`HAS_PASSWORD_JS` de `LoginScreen.kt`, à rendre `internal`) :
  - hôte = `casHost` ou `partageCasHost` → `evaluateJavascript(vm.fillScript(submit = !autoSubmitted))`, `autoSubmitted = true` (un seul envoi auto) ;
  - autre hôte → bandeau « Remplir avec tes identifiants Blagnion sur <hôte> ? » [Remplir] [Non] ; « Remplir » enregistre `prefs.partageCasHost = hôte` puis remplit et envoie.
- [ ] **Step 4: Détection.** Supprimer le `tried` définitif : tester l'origine à chaque `onPageFinished` hors CAS, au plus une fois toutes les 2 s, et en plus toutes les 3 s tant que la WebView est sur un même hôte non-CAS (jusqu'à 30 s). Le bouton « C'est ma boîte mail » affiche `probeHint` en cas d'échec.
- [ ] **Step 5:** CI verte ; test manuel : délier la boîte (Paramètres), rouvrir Mails → identifiants remplis, bascule seule sur la liste.
- [ ] **Step 6: Commit** `Mails : identifiants remplis à la liaison, détection du webmail fiable`.

### Task 3: Page Mails neutre et soignée

**Files:**
- Create: `app/src/main/java/fr/scodocprime/app/ui/mail/MailStyle.kt`
- Modify: `ui/mail/MailScreens.kt` (liste, lecture, liaison), `mail/Mail.kt`
- Test: `MailTest.kt`

**Interfaces:**
- Produces: `@Composable fun MailSurface(content: @Composable () -> Unit)` ; `fun daySection(ms: Long, now: Long): String` (Kotlin pur) ; `fun initials(name: String): String` (Kotlin pur).

Choix de design : `lightColorScheme()` / `darkColorScheme()` de Material 3 par défaut (aucune couleur du thème), `Typography()` par défaut, fond `surface`, accent = `primary` par défaut uniquement pour le point « non lu ». Pas d'effets au toucher.

- [ ] **Step 1: Tests qui échouent** :
  - `daySectionsAreFrench` : même jour → `"Aujourd'hui"`, veille → `"Hier"`, même semaine → nom du jour (`"lundi"`), plus vieux → `"3 décembre"`, autre année → `"3 décembre 2025"`.
  - `initialsFromNameOrAddress` : `"Nom Prof"` → `"NP"`, `"scol@univ-tlse2.fr"` → `"S"`, `""` → `"?"`.
- [ ] **Step 2:** échec, implémenter, tests verts.
- [ ] **Step 3:** `MailSurface` (clair/sombre via `prefs.theme`, sinon `isSystemInDarkTheme()`) autour de `MailTab` et `MailMessageScreen` (remplace `EdtScaffold` par un `Scaffold` simple avec retour).
- [ ] **Step 4: Liste** : en-têtes de jour collants, pastille ronde avec initiales, expéditeur en gras si non lu, heure à droite, sujet, aperçu sur 2 lignes, 📎. Barre de recherche locale (filtre expéditeur/sujet/aperçu sur la liste chargée).
- [ ] **Step 5: Lecture** : en-tête carte (initiales, expéditeur, adresse, date complète), puces des pièces jointes, corps HTML en WebView sans JS ni chargement distant avec un CSS injecté (`body{font-family:sans-serif;margin:16px;word-wrap:break-word} img{max-width:100%}` + couleurs claires/sombres), bouton « Répondre » (`mailto:` vers l'expéditeur) et « Ouvrir le webmail ».
- [ ] **Step 6:** CI verte ; captures ou test manuel clair + sombre avec 2 thèmes différents équipés : la page Mails doit être identique.
- [ ] **Step 7: Commit** `Mails : page neutre et soignée (sections par jour, recherche, lecture propre)`.
