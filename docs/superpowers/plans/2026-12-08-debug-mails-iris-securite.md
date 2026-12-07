# Debug Mails/Iris + sécurité — Plan

**Goal:** Mails et Iris utilisables sur téléphone, et toutes les failles de sécurité relevées corrigées.

## Déjà fait (en attente de la CI)

| Commit | Quoi | Cause trouvée |
|---|---|---|
| 47b0363 | Mails : plus de page blanche / `ERR_CONNECTION_ABORTED` | `mail.univ-tlse2.fr` redirige vers `sp.partage.renater.fr` (vérifié avec curl). Une redirection garde le « geste » du toucher → l'appli la prenait pour un lien externe et annulait le chargement. Désormais seuls les liens vraiment touchés, sans redirection, dans la page principale, vers un site hors fac/Partage partent au navigateur (testé : `SiteRulesTest`). |
| 8bb2664 | Iris : plus de défilement de côté | Rendu propre dans un Chrome mobile émulé (aucun élément ne dépasse) → la cause est côté WebView : mode « vue d'ensemble » + zoom. Retirés. WebView sans accès aux fichiers locaux ni contenu mixte. |
| daf07cc | Sécurité (3 failles) | Capture des identifiants par canal à origine vérifiée par Android (fin du pont JavaScript ouvert à toutes les pages) ; téléchargements faits par l'appli, cookies envoyés seulement au site visité ; mot de passe refusé → plus aucun envoi auto (ScoDoc, Mails, Iris, arrière-plan) jusqu'à ce qu'il soit changé. |
| 37c02b4 | Sécurité : APK non débogable | L'APK publié était une version debug : avec le débogage USB, `adb run-as` donnait accès aux données de l'appli (et au mot de passe). La CI publie maintenant une version release, même clé → mise à jour sans perte. |

## Reste à faire

### 1. Vérifier les builds (moi)
- [ ] CI de `daf07cc` et `37c02b4` verte ; release publiée.
- [ ] Si la CI casse : corriger, une cause à la fois.

### 2. Test sur ton téléphone (toi, ~3 min)
- [ ] Installer la nouvelle version par-dessus.
- [ ] Mails : connexion CAS → boîte Partage affichée (pas de page blanche).
- [ ] Iris : pas de défilement de côté.
- [ ] Télécharger un PDF dans Iris → notif « Téléchargé dans Téléchargements ».
- Si Mails reste blanc : me dire l'adresse affichée en dernier (bandeau ou erreur) → j'ajoute l'hôte manquant à l'environnement et je suis la chaîne de redirections jusqu'au bout.

### 3. Clé de signature privée (moi, **casse l'installation actuelle**)
- Générer une vraie clé, la mettre dans les secrets GitHub (`SIGNING_KEYSTORE`, `SIGNING_PASSWORD`), la CI signe avec ; retirer `app/debug.keystore` du dépôt.
- **Conséquence :** Android refuse une mise à jour signée par une autre clé → il faudra **désinstaller puis réinstaller une fois** (connexion, réglages, groupe EDT et historique des notes perdus).
- Faire **après** l'étape 2, pour ne pas mélanger les problèmes.
- [ ] Ton accord explicite avant de lancer.

### 4. Petites améliorations de sécurité (moi)
- [ ] Paramètres : liste des CAS acceptés avec le bandeau, avec bouton « Retirer » (aujourd'hui, un accord est définitif et invisible).
- [ ] Paramètres : message clair « Mot de passe refusé : mets-le à jour » quand l'envoi auto est bloqué, avec le bouton pour le changer.

### 5. Plus tard (reporté par toi)
- Notifications et badge de mails.
