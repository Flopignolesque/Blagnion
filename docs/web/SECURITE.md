# Blagnion (site web) — sécurité

## Chemin du mot de passe
1. Navigateur : `{identifiant, mot de passe, horodatage, nonce, remplissage}` chiffré par ECDH P-256 (clé éphémère) → HKDF-SHA256 → AES-256-GCM,
   avec la clé publique du Worker auth. AAD = version | kid | action | id public de session. Puis HTTPS.
   Le remplissage donne la même taille à toutes les enveloppes : elle ne dit rien de la longueur du mot de passe.
2. Worker web : vérifie session (cookie `__Host-sid`), Origin, Sec-Fetch-Site, X-CSRF, et relaie l'enveloppe telle quelle (il n'a pas la clé qui l'ouvre).
3. Worker auth (aucune adresse publique, joignable seulement par service binding) : déchiffre, refuse si horodatage hors ±2 min
   ou nonce déjà vu, se connecte au CAS (`authc.univ-toulouse.fr`) puis lit ScoDoc (`scodocetudiant.iut-blagnac.fr`) — liste blanche
   stricte, HTTPS, chaque redirection revérifiée, mot de passe posté seulement si page ET formulaire sont sur le CAS ; une redirection 307/308
   qui renverrait le formulaire vers un autre hôte est refusée, et un cookie n'est jamais partagé au-delà de l'hôte ou de son domaine (pas de `Domain=fr`).
4. Le mot de passe n'est écrit nulle part côté serveur. Si « Rester connecté » : le navigateur reçoit un blob scellé
   (AES-256-GCM, clé connue du seul Worker auth, lié à la session, expire en 30 j), re-chiffré localement par une clé non exportable (IndexedDB).
   Ce blob repart au Worker auth à chaque actualisation : le mot de passe resert donc à chaque fois, et ScoDoc est lu à nouveau.
   Le dernier relevé et l'historique des nouveautés suivent la même case : sans « Rester connecté », rien de tout ça n'est écrit sur l'appareil.
   Un autre identifiant qui se connecte ne retrouve ni les notes ni les nouveautés du précédent ; le groupe d'EDT, le thème et le verrou restent.
5. `GET /api/session` ne répond qu'aux pages du site (en-tête `X-SP`, ou `Sec-Fetch-Site: same-origin`) : un lien ou une image d'un autre site
   ne peut ni remplacer la session, ni en créer à la chaîne.

## Ce qui est stocké côté serveur
- `web_sessions` : empreinte SHA-256 du cookie, id public, jeton CSRF. Aucune donnée de la fac. Purgées par le cron après 30 jours sans visite
  (avec l'abonnement push de l'appareil et ses identifiants « site fermé »), comme les compteurs anti-abus expirés.
- Base auth : nonces (4 min), compteurs de tentatives indexés par HMAC de l'IP / de l'identifiant, nombre d'échecs par tranche de 10 min.
- `push_subs` (base `scodocprime` du site) : adresse du service de push de l'appareil (Apple/Google/Mozilla/Microsoft uniquement) + ses clés publiques,
  et les réglages des notifications : fréquence (15, 30 ou 60 min), heures calmes, décalage horaire de l'appareil, thème équipé
  (pour le titre). Valeurs vérifiées par liste blanche (`web/src/notifs.js`), sinon 400. Aucune note.
- Thèmes : 100 % locaux (IndexedDB chiffré). Seul le nom du thème équipé part au serveur avec les réglages des notifications (ci-dessus).

## Option « notifications site fermé » (désactivée par défaut)
- Activée : table `notify` de la base auth = identifiants chiffrés en enveloppe, HMAC de l'identifiant (pour compter les appareils d'un compte),
  date d'activation et date de la dernière vérification réussie. Une clé aléatoire par appareil (DEK, AES-256-GCM) chiffre
  `{identifiant, mot de passe}` (AAD = id public de l'appareil) ; la DEK est chiffrée par la clé maîtresse `AUTH_MASTER_KEY_V<n>` (secret Worker).
- Semestre surveillé : celui en cours, et le précédent pendant deux mois après sa fin (les notes arrivent parfois après les partiels).
- Notes déjà vues : seulement des HMAC (`AUTH_NOTES_KEY`), jamais une note. Une note déjà vue le reste même si ScoDoc la cache un moment,
  et le premier passage sur un semestre n'annonce rien. La notification dit « Nouvelle note · R3.01 »
  (ou le titre du thème, « Kyaaa~ nouvelle nowote en R3.01 ✨ »…), jamais la valeur : le serveur ne la connaît pas.
- Vérification par le cron (toutes les 5 min) seulement quand l'intervalle choisi est écoulé, et jamais pendant les heures calmes :
  une note tombée la nuit est annoncée à la première vérification après la fin des heures calmes.
- Effacement : bouton « Effacer mes identifiants du serveur », « Couper » les notifications, déconnexion,
  abonnement mort (icône supprimée, autorisation retirée : découvert seulement à la notification suivante), mot de passe changé
  (détecté au prochain essai), 14 jours sans vérification réussie, ou 30 jours sans ouvrir le site (une dernière notification prévient que l'option est coupée).
  Déconnexion sans réseau : l'appareil est vidé tout de suite, le site dit que le serveur n'a pas été prévenu et termine à la prochaine ouverture.
  Cloudflare garde quelques jours de retour en arrière sur D1 : une ligne effacée y reste, toujours chiffrée, récupérable par le propriétaire du compte.
- Trois appareils au plus par compte : en activer un quatrième efface celui dont la dernière vérification réussie est la plus ancienne.
- Rotation de la clé maîtresse : poser `AUTH_MASTER_KEY_V2` puis `AUTH_MASTER_KEY_VERSION=2` (secrets du Worker auth) ; le cron horaire
  rechiffre les DEK ; quand `SELECT COUNT(*) FROM notify WHERE kv = 1` vaut 0, supprimer `AUTH_MASTER_KEY_V1`.

## Emploi du temps et menu du Crous (relais public)
- Le navigateur ne peut pas lire flopEDT ni la page du Crous (autre origine, pas de CORS) : le Worker web les relaie
  (`GET /api/edt/…`, `GET /api/crous`), seulement pour une session ouverte (sinon 401).
- Limites : 600 requêtes par heure et par session, 6 000 par réseau (IP, ou /56 en IPv6).
- Liste blanche stricte (`web/src/upstream.js`) : les seuls chemins de flopEDT utilisés par l'appli, les seuls paramètres
  `dept`, `week`, `year`, `work_copy` (lettres, chiffres, `-`, `_`) ; tout le reste (admin, `..`, autre hôte) : 404.
  Hôtes fixes (`flopedt.iut-blagnac.fr`, `www.crous-toulouse.fr`), réponse jetée si une redirection mène ailleurs.
- Aucune donnée personnelle : pas de cookie ni d'identifiant envoyés, réponses publiques gardées 10 min (EDT) / 1 h (menu) dans le cache Cloudflare
  (peut-être sans effet sur une adresse `workers.dev`).
- Côté site : affichage 100 % `textContent` (test : un nom de module piégé reste du texte). Le groupe choisi, les réglages et
  une copie hors ligne des dernières semaines sont dans le coffre chiffré de l'appareil (IndexedDB), effacés par « Tout effacer ».
  Le mail des profs renvoyé par flopEDT n'est jamais gardé.

## Copie hors ligne du site
- Le service worker garde les fichiers du site (jamais une réponse de `/api`) et les sert sans interroger le serveur. Son numéro de version est
  l'empreinte de tous les fichiers, calculée à la construction : une nouvelle version se télécharge à l'ouverture
  qui suit sa mise en ligne, puis remplace l'ancienne en entier à l'ouverture d'après.

## Verrou de l'appli (Face ID, désactivé par défaut)
- WebAuthn avec l'authentificateur intégré de l'appareil (Face ID, Touch ID ou code), `userVerification: "required"` ;
  le déverrouillage exige le bit « personne vérifiée » de la réponse. Seul l'identifiant de la clé est gardé (coffre local) ; rien ne part au serveur.
- C'est un écran de confidentialité local (quelqu'un qui prend le téléphone déverrouillé ne voit pas tes notes), pas une
  protection contre quelqu'un qui contrôle déjà le navigateur. Redemandé après 0, 1 ou 5 min en arrière-plan, et à chaque réouverture.
- Verrou activé : l'écran est masqué dès que l'appli passe en arrière-plan. « Tout effacer et se reconnecter » vide l'écran avant toute chose,
  et l'appli ne démarre pas si le module du verrou n'a pas pu se charger.

## Limites de tentatives
- Les adresses IPv6 sont regroupées par /56 (le bloc qu'une box reçoit en général), sinon une seule connexion donnerait des milliards d'adresses.
- Chaque essai de connexion est compté comme un échec avant de parler au CAS, puis décompté s'il réussit ou si ScoDoc est en panne : lancer
  des centaines d'essais au même instant ne passe pas entre les compteurs. Si le CAS refuse sans montrer son formulaire, l'essai reste compté.
- Par réseau : 300 connexions et 50 échecs / 10 min, connexions en cours comprises (un amphi entier peut sortir par une seule adresse).
  Par session : 60 / h. 600 nouvelles sessions par heure et par réseau.
- Par identifiant : 10 essais et 5 échecs / 10 min depuis une même IP, 40 essais et 15 échecs / 10 min toutes IP confondues.
  Actualisations d'un étudiant déjà connecté : 20 / 10 min depuis une même IP, 40 en tout. Elles ont leurs propres compteurs :
  personne ne peut les couper en se trompant exprès.
- Quelqu'un qui tape 5 faux mots de passe sur ton identifiant ne te bloque pas depuis un autre réseau. S'il est sur le même Wi-Fi que toi,
  il peut retarder une nouvelle connexion de 10 min au plus (la 4G ou un appareil déjà connecté ne sont pas touchés).
- Disjoncteur : à partir de 100 échecs (tous comptes) dans la tranche de 10 min, les nouvelles connexions sont refusées jusqu'à la tranche suivante
  (les rafraîchissements avec un blob scellé continuent). Le site ne laisse donc pas passer plus de 100 mauvais mots de passe par tranche,
  200 au pire à cheval sur deux tranches.
- Plus de 20 échecs (tous comptes) en 10 min : notification « ⚠️ Alerte sécurité » (une par tranche de 10 min) aux appareils listés
  dans le secret `ADMIN_PUBS` du Worker web (ids d'appareil séparés par des virgules, visibles dans Réglages → Avancé).
  Tant que `ADMIN_PUBS` n'est pas posé, le compteur existe mais personne n'est prévenu.

## Secrets (jamais dans le dépôt ni dans le chat)
Générés par la CI au premier déploiement (`auth/scripts/ensure-secrets.mjs`), directement chez Cloudflare, jamais affichés :
`AUTH_ECDH_PRIV`, `AUTH_SEAL_KEY`, `AUTH_HMAC_KEY`, `AUTH_MASTER_KEY_V1`, `AUTH_NOTES_KEY` (Worker auth), `WEB_HMAC_KEY`, `WEB_VAPID_PRIV` (Worker web).
Rotation : supprimer le secret (`wrangler secret delete NOM -c auth/wrangler.toml`) puis relancer le workflow.
Changer `AUTH_SEAL_KEY` déconnecte tout le monde (les blobs scellés deviennent illisibles) ; changer `AUTH_ECDH_PRIV` ne se voit pas : une page déjà
ouverte relit la nouvelle clé et réessaie toute seule.

## Jeton Cloudflare de déploiement (à droits minimaux)
Tableau de bord Cloudflare → Mon profil → Jetons d'API → Créer un jeton personnalisé :
- Compte → **Workers Scripts : Modifier**
- Compte → **D1 : Modifier**
- Ressources du compte : seulement ton compte. Rien d'autre (pas de zone, pas de DNS).
Puis GitHub → Settings → Environments → **site** → Environment secrets → `CLOUDFLARE_API_TOKEN` (et rien au niveau du dépôt :
un secret du dépôt est lisible depuis n'importe quelle branche). Dans ce même environnement, cocher « Required reviewers » et limiter
le déploiement à `main`. Révoquer l'ancien jeton.

## Tests (`cd web && npm test`)
Faux CAS + faux ScoDoc locaux, mot de passe canari : absent de toutes les réponses, de tous les logs, de tous les fichiers D1 (SQLite + WAL),
d'IndexedDB ; rejeu, horodatage, AAD, CSRF (sans jeton, mauvais jeton, Origin étranger, cross-site, text/plain), liste blanche
(redirection piégée, HTTP, formulaire piégé), limites, XSS via le relevé dans Chromium, CSP sans violation, règles statiques,
relais EDT/Crous (liste blanche, 401 sans session), réglages des notifications (valeurs hors liste refusées, heures calmes),
notes tardives du semestre précédent, verrou Face ID (authentificateur WebAuthn virtuel : activation, réouverture, échec, succès),
ouverture hors ligne et remplacement d'une ancienne version du site.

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
- Disjoncteur : quelqu'un qui provoque 100 échecs en 10 min (il lui faut au moins deux réseaux) bloque les nouvelles connexions
  de tout le monde jusqu'à la tranche suivante. C'est voulu : mieux vaut 10 min sans connexion qu'un relais d'attaque contre le CAS.
