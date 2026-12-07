# Messagerie Partage dans Blagnion — Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Ajouter une rubrique « Messagerie » qui liste les mails de la boîte Partage (ENT UT2J) avec les non-lus, ouvre un mail dans le webmail, et notifie les nouveaux mails.

**Architecture:** Partage est un Zimbra (RENATER). Zimbra a une API REST (`/home/~/inbox?fmt=json`) authentifiée par le cookie `ZM_AUTH_TOKEN`, que le webmail pose après la connexion CAS. L'appli a déjà un client HTTP qui suit les redirections CAS multi-domaines et partage les cookies avec la WebView (`data/ScodocClient.kt`, `request()` + `login()`) : on l'extrait en `CasHttp` et on l'utilise pour un `PartageClient`. Pas de nouveau mot de passe, pas de bibliothèque IMAP. Ouvrir un mail = WebView sur le webmail (même cookies), pour éviter de parser du MIME.

**Tech Stack:** Kotlin, Jetpack Compose, `HttpURLConnection` + `CookieManager` (existants), `org.json`, WorkManager (existant).

**Spec:** demande en chat du 2026-12-07 (« connecter la messagerie Partage de l'ENT dans une rubrique de l'appli »).

## Faisabilité (résumé)

| Voie | Verdict | Pourquoi |
|---|---|---|
| **A. API REST Zimbra via la session CAS** | ✅ retenue si la tâche 1 confirme | Réutilise le CAS déjà géré par l'appli, marche en arrière-plan, JSON simple |
| B. IMAP (port 993) | Repli | Il faut l'hôte IMAP exact et que le mot de passe ENT y soit accepté ; ajoute ~700 Ko (Jakarta Mail) |
| C. Simple onglet WebView du webmail | Repli minimal | Trivial mais pas de liste native, ni compteur, ni notifs |

Inconnues bloquantes, levées par la tâche 1 : l'adresse exacte du webmail Partage de l'UT2J, et si l'accès CAS pose bien `ZM_AUTH_TOKEN`.

## Global Constraints

- HTTPS uniquement ; aucune donnée envoyée ailleurs que sur le CAS de l'université et le serveur Partage.
- Aucun nouveau stockage du mot de passe : on réutilise `CredentialStore` (AES-GCM, AndroidKeyStore).
- Les identifiants ne sont envoyés qu'au CAS mémorisé (`prefs.casHost`), comme aujourd'hui.
- Pas de nouvelle dépendance Gradle.
- Textes de l'UI en français ; libellé de la rubrique : « Messagerie ».

## Review Focus

1. Session Partage expirée en arrière-plan → reconnexion CAS silencieuse, sinon notif « reconnecte-toi » (pas de crash, pas de boucle de redirections).
2. Mail sans sujet ou sans expéditeur → afficher « (sans objet) » / l'adresse brute.
3. Boîte vide ou réponse `{}` sans clé `m` → liste vide, pas d'erreur.
4. Partage injoignable (hors ligne) → dernière liste en cache + bandeau hors ligne.
5. Premier lancement du worker : ne pas notifier tous les mails déjà présents, seulement ceux arrivés après.

---

### Task 1: Spike — adresse du webmail et jeton Zimbra (manuel, avec toi)

**Files:**
- Create: `docs/superpowers/plans/2026-12-07-messagerie-partage-spike.md` (résultats)

- [ ] **Step 1 (toi, sur le téléphone):** ouvre le webmail depuis l'ENT et note l'adresse complète affichée une fois connecté (ex. `https://partage.univ-tlse2.fr/…` ou `https://partage.renater.fr/…`).
- [ ] **Step 2 (toi):** dans ce même navigateur, ouvre `<adresse-du-webmail>/home/~/inbox?fmt=json&limit=5`. Attendu : du texte JSON commençant par `{"m":[`. Envoie-moi seulement « ça marche / ça marche pas » et l'adresse de base, pas le contenu.
- [ ] **Step 3:** consigner dans le fichier spike : `PARTAGE_BASE`, et le format d'URL pour ouvrir un mail dans le webmail (ouvrir un mail, copier l'adresse).
- [ ] **Step 4: Décision.** JSON OK → tâches 2 à 5 telles quelles. JSON KO → arrêter et revoir le plan (voie B ou C).

### Task 2: Extraire `CasHttp` de `ScodocClient`

**Files:**
- Create: `app/src/main/java/fr/scodocprime/app/data/CasHttp.kt`
- Modify: `app/src/main/java/fr/scodocprime/app/data/ScodocClient.kt:111-180` (déplacer `request`, `login`, `Resp`, `host`, `https`)

**Interfaces:**
- Produces: `class CasHttp(ctx: Context)` avec `fun get(url: String): CasHttp.Resp` (suit les redirections, fait la reconnexion CAS avec les identifiants enregistrés si un formulaire CAS apparaît) ; `data class Resp(val url: String, val code: Int, val body: String)` ; `class SessionExpired : Exception()` levée si aucun identifiant n'est enregistré et que le CAS demande une connexion.

- [ ] **Step 1:** déplacer le code sans changer son comportement ; `ScodocClient` délègue à `CasHttp`.
- [ ] **Step 2:** CI verte (`testDebugUnitTest assembleDebug`) ; test manuel : l'actualisation des notes marche toujours.
- [ ] **Step 3: Commit** `Extraction du client HTTP CAS (CasHttp)`.

### Task 3: `PartageClient` + parsing de la boîte de réception

**Files:**
- Create: `app/src/main/java/fr/scodocprime/app/mail/Mail.kt` (modèle + parsing, Kotlin pur)
- Create: `app/src/main/java/fr/scodocprime/app/mail/PartageClient.kt`
- Test: `app/src/test/java/fr/scodocprime/app/mail/MailTest.kt`, fixture `app/src/test/resources/mail/inbox.json` (anonymisée, faite à la main au format Zimbra)

**Interfaces:**
- Consumes: `CasHttp.get`, `CasHttp.Resp`, `SessionExpired` (tâche 2).
- Produces: `data class Mail(val id: String, val subject: String, val from: String, val fromAddr: String, val date: Long, val preview: String, val unread: Boolean)` ; `fun parseInbox(json: String): List<Mail>` ; `class PartageClient(http: CasHttp, base: String)` avec `suspend fun inbox(limit: Int = 50): List<Mail>` et `fun messageUrl(id: String): String` ; constante `PARTAGE_BASE` (valeur issue de la tâche 1).

Format Zimbra à parser : `{"m":[{"id":"257","f":"u","d":1765100000000,"su":"Sujet","fr":"Début du texte","e":[{"t":"f","a":"x@univ-tlse2.fr","p":"Nom"}]}]}`. `unread` = `f` contient `u` ; expéditeur = entrée de `e` avec `t == "f"`.

- [ ] **Step 1: Tests qui échouent** dans `MailTest` :
  - `parsesUnreadFlagSenderAndDate` : 2 mails, le 1er `unread == true`, `from == "Nom"`, `fromAddr == "x@univ-tlse2.fr"`, `date == 1765100000000`.
  - `missingSubjectAndSenderNameFallBack` : `subject == "(sans objet)"`, `from == fromAddr` quand `p` absent.
  - `emptyMailboxGivesEmptyList` : `parseInbox("{}")` → liste vide.
- [ ] **Step 2:** lancer, vérifier l'échec (« unresolved reference parseInbox »). Ajouter `mail/*.kt` au script `scripts/edt-test-local.sh` (copie des sources Kotlin pur) ou en créer l'équivalent `scripts/mail-test-local.sh`.
- [ ] **Step 3:** implémenter `parseInbox` puis `PartageClient.inbox` (`GET $base/home/~/inbox?fmt=json&limit=$limit`). Réponse non JSON (page de login) → `SessionExpired`.
- [ ] **Step 4:** tests verts.
- [ ] **Step 5: Commit** `Messagerie : client Partage (Zimbra REST) + tests`.

### Task 4: Rubrique « Messagerie »

**Files:**
- Create: `app/src/main/java/fr/scodocprime/app/ui/mail/MailScreen.kt`, `MailViewModel.kt`
- Modify: `ui/MainViewModel.kt:37-50` (ajouter `Route.Mail` et `Route.MailMessage(id: String)`), `ui/SettingsScreen.kt` (interrupteur « Messagerie Partage »), `ui/Tabs.kt` ou accueil (carte « ✉️ N non lus » qui ouvre `Route.Mail`), `data/Prefs.kt` (`mailEnabled: Boolean`, `mailCache: String?`, `mailLastSeenDate: Long`)

**Interfaces:**
- Consumes: `PartageClient.inbox`, `PartageClient.messageUrl`, `Mail`.
- Produces: `Route.Mail`, `Route.MailMessage(id)` ; `Prefs.mailLastSeenDate` utilisé par la tâche 5.

Choix : une carte sur l'accueil plutôt qu'un 6e onglet (la barre en a déjà 5).

- [ ] **Step 1:** liste (expéditeur, sujet, aperçu, date relative, point pour non lu), tirer pour actualiser, cache hors ligne avec bandeau, erreur `SessionExpired` → bouton « Se reconnecter ».
- [ ] **Step 2:** toucher un mail → `Route.MailMessage(id)` = WebView sur `messageUrl(id)` (cookies partagés, JS activé, **sans** `addJavascriptInterface`), lien « Ouvrir dans le navigateur ».
- [ ] **Step 3:** CI verte ; test manuel sur téléphone : liste, ouverture d'un mail, mode avion → cache.
- [ ] **Step 4: Commit** `Messagerie : rubrique liste + lecture dans le webmail`.

### Task 5: Notification des nouveaux mails

**Files:**
- Modify: `app/src/main/java/fr/scodocprime/app/work/NotesWorker.kt` (après les notes, si `prefs.mailEnabled`), `work/Notifier.kt` (canal « Mails », extra `EXTRA_OPEN_MAIL`), `MainActivity.kt` (ouvrir `Route.Mail` sur cet extra)

**Interfaces:**
- Consumes: `PartageClient.inbox(limit = 20)`, `Prefs.mailLastSeenDate`.

- [ ] **Step 1: Test qui échoue** `newMailsOnlyAfterLastSeen` dans `MailTest` : `fun newMails(list: List<Mail>, lastSeen: Long): List<Mail>` renvoie les non lus avec `date > lastSeen` ; avec `lastSeen == 0L` (premier passage) renvoie une liste vide.
- [ ] **Step 2:** implémenter `newMails` dans `mail/Mail.kt`, tests verts.
- [ ] **Step 3:** brancher dans le worker : une notif par mail (≤ 3, sinon une notif groupée « N nouveaux mails »), puis `mailLastSeenDate = max(date)`. Erreur réseau ou `SessionExpired` → pas de notif mail, le worker ne doit pas échouer à cause du mail.
- [ ] **Step 4:** CI verte ; test manuel : s'envoyer un mail, lancer « Vérifier maintenant » dans Paramètres.
- [ ] **Step 5: Commit** `Messagerie : notification des nouveaux mails`.
