# Blagnion (site web) — sécurité

## Chemin du mot de passe
1. Navigateur : `{identifiant, mot de passe, horodatage, nonce}` chiffré par ECDH P-256 (clé éphémère) → HKDF-SHA256 → AES-256-GCM,
   avec la clé publique du Worker auth. AAD = version | kid | action | id public de session. Puis HTTPS.
2. Worker web : vérifie session (cookie `__Host-sid`), Origin, Sec-Fetch-Site, X-CSRF, et relaie l'enveloppe telle quelle (il ne peut pas la lire).
3. Worker auth (aucune adresse publique, joignable seulement par service binding) : déchiffre, refuse si horodatage hors ±2 min
   ou nonce déjà vu, se connecte au CAS (`authc.univ-toulouse.fr`) puis lit ScoDoc (`scodocetudiant.iut-blagnac.fr`) — liste blanche
   stricte, HTTPS, chaque redirection revérifiée, mot de passe posté seulement si page ET formulaire sont sur le CAS ; une redirection 307/308
   qui renverrait le formulaire vers un autre hôte est refusée, et un cookie n'est jamais partagé au-delà de l'hôte ou de son domaine (pas de `Domain=fr`).
4. Le mot de passe n'est écrit nulle part côté serveur. Si « Rester connecté » : le navigateur reçoit un blob scellé
   (AES-256-GCM, clé connue du seul Worker auth, lié à la session, expire en 30 j), re-chiffré localement par une clé non exportable (IndexedDB).

## Ce qui est stocké côté serveur
- `web_sessions` : empreinte SHA-256 du cookie, id public, jeton CSRF. Aucune donnée de la fac. Purgées par le cron après 30 jours sans visite
  (avec l'abonnement push de l'appareil et ses identifiants « site fermé »), comme les compteurs anti-abus expirés.
- Base auth : nonces (4 min), compteurs de tentatives indexés par HMAC de l'IP / de l'identifiant, nombre d'échecs par tranche de 10 min.
- `push_subs` (base `scodocprime` du site) : adresse du service de push de l'appareil (Apple/Google/Mozilla/Microsoft uniquement) + ses clés publiques,
  et les réglages des notifications : fréquence (15, 30 ou 60 min), heures calmes, décalage horaire de l'appareil, thème équipé
  (pour le titre). Valeurs vérifiées par liste blanche (`web/src/notifs.js`), sinon 400. Aucune note.
- Le site n'a plus de mode en ligne (ni paris, ni boutique) : aucune route du jeu n'est joignable depuis le site, et le Worker web n'a plus de liaison vers le serveur des paris.
- Thèmes : 100 % locaux (IndexedDB chiffré), rien n'est envoyé au serveur. Pas de thèmes de la boutique ni de thèmes 18+ sur le site.

## Option « notifications site fermé » (désactivée par défaut)
- Activée : table `notify` de la base auth = identifiants chiffrés en enveloppe. Une clé aléatoire par appareil (DEK, AES-256-GCM) chiffre
  `{identifiant, mot de passe}` (AAD = id public de l'appareil) ; la DEK est chiffrée par la clé maîtresse `AUTH_MASTER_KEY_V<n>` (secret Worker).
- Notes déjà vues : seulement des HMAC (`AUTH_NOTES_KEY`), jamais une note. La notification dit « Nouvelle note · R3.01 »
  (ou le titre du thème, « Kyaaa~ nouvelle nowote en R3.01 ✨ »…), jamais la valeur : le serveur ne la connaît pas.
- Vérification par le cron (toutes les 5 min) seulement quand l'intervalle choisi est écoulé, et jamais pendant les heures calmes :
  une note tombée la nuit est annoncée à la première vérification après la fin des heures calmes.
- Effacement : bouton « Effacer mes identifiants du serveur », « Couper » les notifications, déconnexion,
  mot de passe changé (détecté au prochain essai), 14 jours sans vérification réussie, ou 30 jours sans ouvrir le site
  (session expirée : une dernière notification prévient que l'option est coupée).
- Trois appareils au plus par compte : en activer un quatrième efface le plus ancien.
- Rotation de la clé maîtresse : poser `AUTH_MASTER_KEY_V2` puis `AUTH_MASTER_KEY_VERSION=2` (secrets du Worker auth) ; le cron horaire
  rechiffre les DEK ; quand `SELECT COUNT(*) FROM notify WHERE kv = 1` vaut 0, supprimer `AUTH_MASTER_KEY_V1`.

## Emploi du temps et menu du Crous (relais public)
- Le navigateur ne peut pas lire flopEDT ni la page du Crous (autre origine, pas de CORS) : le Worker web les relaie
  (`GET /api/edt/…`, `GET /api/crous`), seulement pour une session ouverte (sinon 401).
- Limites : 600 requêtes par heure et par session, 2 000 par réseau (IP, ou /64 en IPv6).
- Liste blanche stricte (`web/src/upstream.js`) : les seuls chemins de flopEDT utilisés par l'appli, les seuls paramètres
  `dept`, `week`, `year`, `work_copy` (lettres, chiffres, `-`, `_`) ; tout le reste (admin, `..`, autre hôte) : 404.
  Hôtes fixes (`flopedt.iut-blagnac.fr`, `www.crous-toulouse.fr`), redirection suivie seulement sur le même hôte.
- Aucune donnée personnelle : pas de cookie ni d'identifiant envoyés, réponses publiques gardées 10 min (EDT) / 1 h (menu) dans le cache Cloudflare.
- Côté site : affichage 100 % `textContent` (test : un nom de module piégé reste du texte). Le groupe choisi, les réglages et
  une copie hors ligne des dernières semaines sont dans le coffre chiffré de l'appareil (IndexedDB), effacés par « Tout effacer ».
  Le mail des profs renvoyé par flopEDT n'est jamais gardé.

## Verrou de l'appli (Face ID, désactivé par défaut)
- WebAuthn avec l'authentificateur intégré de l'appareil (Face ID, Touch ID ou code), `userVerification: "required"` ;
  le déverrouillage exige le bit « personne vérifiée » de la réponse. Seul l'identifiant de la clé est gardé (coffre local) ; rien ne part au serveur.
- C'est un écran de confidentialité local (quelqu'un qui prend le téléphone déverrouillé ne voit pas tes notes), pas une
  protection contre quelqu'un qui contrôle déjà le navigateur. Redemandé après 0, 1 ou 5 min en arrière-plan, et à chaque réouverture.

## Limites de tentatives
- Les adresses IPv6 sont regroupées par /64 (une box = un seul compteur), sinon une seule connexion donnerait des milliards d'adresses.
- Par IP : 30 essais / 10 min, bloquée après 5 échecs / 10 min. Par session : 30 / h.
- Par identifiant : 10 essais et 5 échecs / 10 min depuis une même IP, 30 essais et 15 échecs / 10 min toutes IP confondues.
  Quelqu'un qui tape 5 faux mots de passe sur ton identifiant ne te bloque donc pas depuis ton propre réseau.
- Disjoncteur : à partir de 50 échecs (tous comptes) dans la tranche de 10 min, les nouvelles connexions sont refusées jusqu'à la tranche suivante
  (les rafraîchissements avec un blob scellé continuent). Le site ne peut donc pas servir à essayer des mots de passe en masse sur le CAS.
- Plus de 20 échecs (tous comptes) en 10 min : notification « ⚠️ Alerte sécurité » (une par tranche de 10 min) aux appareils listés
  dans le secret `ADMIN_PUBS` du Worker web (ids d'appareil séparés par des virgules, visibles dans Réglages → Avancé).
  Tant que `ADMIN_PUBS` n'est pas posé, le compteur existe mais personne n'est prévenu.

## Secrets (jamais dans le dépôt ni dans le chat)
Générés par la CI au premier déploiement (`auth/scripts/ensure-secrets.mjs`), directement chez Cloudflare, jamais affichés :
`AUTH_ECDH_PRIV`, `AUTH_SEAL_KEY`, `AUTH_HMAC_KEY`, `AUTH_MASTER_KEY_V1`, `AUTH_NOTES_KEY` (Worker auth), `WEB_HMAC_KEY`, `WEB_VAPID_PRIV` (Worker web).
Rotation : supprimer le secret (`wrangler secret delete NOM -c auth/wrangler.toml`) puis relancer le workflow.
Changer `AUTH_SEAL_KEY` déconnecte tout le monde (les blobs scellés deviennent illisibles) ; changer `AUTH_ECDH_PRIV` est transparent.

## Jeton Cloudflare de déploiement (à droits minimaux)
Tableau de bord Cloudflare → Mon profil → Jetons d'API → Créer un jeton personnalisé :
- Compte → **Workers Scripts : Modifier**
- Compte → **D1 : Modifier**
- Ressources du compte : seulement ton compte. Rien d'autre (pas de zone, pas de DNS).
Puis GitHub → Settings → Secrets → Actions → remplacer `CLOUDFLARE_API_TOKEN`. Révoquer l'ancien jeton.

## Tests (`cd web && npm test`)
Faux CAS + faux ScoDoc locaux, mot de passe canari : absent de toutes les réponses, de tous les logs, de tous les fichiers D1 (SQLite + WAL),
d'IndexedDB ; rejeu, horodatage, AAD, CSRF (sans jeton, mauvais jeton, Origin étranger, cross-site, text/plain), liste blanche
(redirection piégée, HTTP, formulaire piégé), limites, XSS via le relevé dans Chromium, CSP sans violation, règles statiques,
relais EDT/Crous (liste blanche, 401 sans session), réglages des notifications (valeurs hors liste refusées, heures calmes),
verrou Face ID (authentificateur WebAuthn virtuel : activation, réouverture, échec, succès).

## Risques restants (honnêtes)
- Le site est servi par nous : un compte Cloudflare ou GitHub compromis pourrait servir un JavaScript qui lit le mot de passe à la saisie.
  Le chiffrement protège le transport, les intermédiaires et les logs, pas contre ça. Protège ces deux comptes (2FA, jeton minimal).
- Le Worker auth voit le mot de passe en clair pendant la connexion au CAS (il doit le lui envoyer). Cloudflare exécute ce code.
- JavaScript ne garantit pas l'effacement des chaînes en mémoire : on supprime les références et on remplit de zéros les tampons, sans plus.
- Un script injecté dans la page (XSS) pourrait utiliser la clé non exportable pour déchiffrer le blob scellé local — mais pas l'emporter,
  et le blob ne sert qu'avec le cookie HttpOnly de la même session. D'où la CSP stricte et l'affichage 100 % textContent.
- Toutes les connexions au CAS partent des IP Cloudflare : l'université pourrait les limiter ou les bloquer.
- `wrangler tail` (si quelqu'un avec accès au compte le lance) montre les URL et en-têtes des requêtes, jamais les corps : aucun secret n'y passe.
- Option « site fermé » activée : la clé maîtresse et les identifiants chiffrés sont dans le même compte Cloudflare.
  Quelqu'un qui contrôle ce compte peut déployer un code qui les déchiffre. C'est pour ça qu'elle est désactivée par défaut.
- Les services de push (Apple…) voient quand un appareil reçoit une notification, pas son contenu (chiffré pour l'appareil).
- `.github/workflows/build.yml` : actions tierces figées par SHA de commit. Les tests (qui installent Playwright hors lockfile) tournent dans un job
  sans aucun secret ; le déploiement Cloudflare et la release GitHub sont des jobs à part, lancés seulement depuis la branche par défaut,
  avec `npm ci` sur le lockfile et `contents: write` réservé au job de release.
- Disjoncteur : quelqu'un qui provoque 50 échecs en 10 min (avec beaucoup de réseaux différents) bloque les nouvelles connexions
  de tout le monde jusqu'à la tranche suivante. C'est voulu : mieux vaut 10 min sans connexion qu'un relais d'attaque contre le CAS.
