# Blagnion Web : la même appli pour les potes sur iPhone

## Pourquoi
Les potes du développeur sont sur iPhone et n'ont pas l'appli Android. Il veut qu'ils aient **la même appli** : même DA, même système de thèmes, mêmes écrans, et les notifs de notes quand le site est ajouté à l'écran d'accueil. Le site doit donc rattraper l'appli Android actuelle (v1.0.80, branche par défaut `ccr-ff913d09-a3fhhx`) et la suivre ensuite.

## Objectifs
- Une PWA installable sur iPhone (Safari, « Sur l'écran d'accueil »), visuellement et fonctionnellement alignée sur l'appli Android.
- Parité des écrans : barre du bas Accueil · Notes · EDT · Mails · Plus ; Plus = Absences, Iris, Nouveautés, Paramètres.
- Les 10 thèmes de l'appli (auto, kawaii, casino, noiror, aquarium, cosmos, arcenciel, neant, divin, bureau98), tous disponibles comme dans l'appli : couleurs, vocabulaire, textes d'écran, décors animés des thèmes légendaires.
- Notifs de nouvelles notes en web push, site fermé, avec les mêmes réglages que l'appli : fréquence 15/30/60 min, heures calmes.
- Le logo calendrier (fond Synthwave) comme icône d'écran d'accueil.

## Hors périmètre
- Mode en ligne, paris, casino en ligne, amis, boutique, gacha : retirés de l'appli, retirés du site.
- Aperçu PDF intégré : Safari affiche déjà les PDF nativement.
- Widget iPhone Scriptable (`ios/`) : inchangé.

## À ne surtout pas faire
- Faire passer Mails ou Iris par notre serveur pour les afficher dans le site : tous les mails des utilisateurs transiteraient chez nous.
- Stocker un mot de passe en clair, ou affaiblir quoi que ce soit dans `docs/web/SECURITE.md`.
- Des thèmes recopiés à la main qui divergent de l'appli : les données de thèmes sont **extraites du code Kotlin** par script.
- Casser l'appli Android ou sa CI en ramenant le site sur la branche.

## Contraintes
- Safari ne peut pas lire ScoDoc, le CAS, flopEDT ni le Crous (CORS, cookies) : tout passe par les Workers Cloudflare.
- Web push sur iPhone : iOS 16.4 minimum, et seulement une fois le site ajouté à l'écran d'accueil.
- Plan Cloudflare gratuit, même compte qu'avant ; on garde `scodocprime-web` et `scodocprime-auth` et la base D1 `scodocprime`. Le Worker `scodocprime-paris` (mode en ligne) n'est plus déployé. Les secrets des Workers sont déjà en place ; le secret GitHub `CLOUDFLARE_API_TOKEN` (+ `CLOUDFLARE_ACCOUNT_ID`) existe.
- Cette session ne joint ni Cloudflare, ni l'université : tests en local (faux CAS, `wrangler dev`, Playwright en émulation iPhone), déploiement par GitHub Actions, essai réel par le développeur.

## Approches envisagées
- **A. Mettre à niveau le site existant (choisie).** La branche `claude/beautiful-lovelace-m8q5sc` a déjà une PWA en HTML/CSS/JS sans dépendance, 3 Workers, la connexion chiffrée de bout en bout jusqu'au Worker auth, les notes, les absences, le web push. On la ramène sur la branche par défaut et on porte ce qui manque depuis le code Kotlin. Le plus rapide, et la sécurité déjà revue est conservée.
- B. Compiler l'appli Kotlin en web (Compose Multiplatform, wasm) : DA identique sans recopie, mais restructuration complète de l'appli Android, iOS 18.2 minimum, rendu canvas peu naturel sur iPhone (défilement, texte), plusieurs Mo à charger. Écartée.
- C. Réécriture de zéro : rien à gagner sur A. Écartée.

## Ce qui est décidé
1. **Une seule branche.** `web/`, `auth/`, `server/` et `docs/web/` sont ramenés sur la branche par défaut en fusionnant `claude/beautiful-lovelace-m8q5sc` (ses 9 commits ne touchent pas `app/`). Conflit attendu sur `.github/workflows/build.yml` : on garde le job APK actuel, et les jobs de déploiement.
2. **Déploiement par la CI**, avec les secrets GitHub existants : `auth` et `web` ; les migrations de la base passent de `server/` à `web/`. Un job sans secret ne fait rien, comme aujourd'hui.
3. **Thèmes générés depuis Kotlin.** `web/scripts/extract-themes.py` est mis à jour pour le `Themes.kt` actuel (10 thèmes, vocabulaire, `notifTitle`/`notifText`, textes d'écran de `Style2.kt`), et la CI vérifie que `themes-data.js` est à jour.
4. **Décors des thèmes légendaires** (`Legend*.kt`, `Kawaii.kt`, `Decorations.kt`) portés à la main en CSS/canvas, un par thème, en reprenant formes, couleurs et animations.
5. **Simulateur porté depuis `Simulation.kt`** (poids par UE, rattrapages, session 2, bonus, calage sur ScoDoc, tri R… puis SAÉ en ordre naturel), avec les mêmes cas de test que `SimulationTest.kt`.
6. **EDT** : le Worker relaie flopEDT et la page du Crous de Blagnac, en liste blanche d'adresses, avec un cache court. L'écran reprend `ui/edt/` : grille, recherche, choix du groupe, fiche de cours, menu du Crous.
7. **Mails et Iris** : boutons qui ouvrent les sites dans Safari.
8. **Notifs** : le cron du Worker existant vérifie les notes de chaque abonné selon sa fréquence (15/30/60 min) et respecte ses heures calmes ; textes des notifs = ceux du thème équipé, comme dans l'appli.
9. **Logo** : icônes `apple-touch-icon`, 192, 512 et maskable générées depuis le dessin du calendrier (`ic_launcher_foreground.xml` + fond Synthwave).

## Laissé au constructeur
- L'ordre des étapes, en livrant par morceaux qui marchent (base fusionnée et déployable, puis thèmes, écrans, EDT, notifs).
- Le détail du verrouillage : par défaut, déverrouillage Face ID via WebAuthn (authentificateur de la plateforme), désactivé par défaut comme dans l'appli. *Choix de l'assistant.*
- Le format de « Nouveautés » : flux des nouvelles notes, comme `emptyNews` dans l'appli.
- Les tests : JS en local (`npm test` du site), Playwright en émulation iPhone pour chaque écran et chaque thème, faux CAS pour la connexion.
- La mise à jour de `docs/web/SECURITE.md` et du README à la fin.

## Ce que le développeur fera
- Essayer le site sur un vrai iPhone après le déploiement (connexion, notes, notifs sur l'écran d'accueil).
- Si la CI ne peut pas déployer (secret manquant ou expiré), recréer le jeton Cloudflare et le remettre en secret GitHub.
