# Blagnion

Ton compagnon de l'IUT de Blagnac. Une appli Android (Kotlin, Jetpack Compose) qui regroupe tout ce dont tu as besoin pendant ton BUT : notes, emploi du temps, mails et Iris, au même endroit.

## Ce qu'elle fait

- **Notes** : moyennes générale et par UE, rang, détail de chaque évaluation, directement depuis ScoDoc.
- **Notifs** : une notification dès qu'une nouvelle note tombe (vérification toutes les 15, 30 ou 60 min, heures calmes la nuit).
- **Simulateur** : tu entres des notes pour les évals restantes et tu vois ta moyenne bouger, calée sur le calcul de ScoDoc.
- **Emploi du temps** : ton EDT flopEDT.
- **Mails et Iris** : la messagerie de l'université et le Moodle de l'IUT, connectés automatiquement, avec l'aperçu des PDF avant de les télécharger.
- **Absences**.
- **Thèmes** : une dizaine de thèmes, de sobre à complètement débile.
- **Verrouillage** : empreinte ou code au lancement, si tu veux.

Il y a aussi un widget iPhone pour l'appli Scriptable, dans [`ios/`](ios/README.md).

## Installer

1. Ouvre la dernière [release](../../releases/latest) sur ton téléphone.
2. Télécharge `Blagnion.apk` et ouvre-le (autorise l'installation depuis des sources inconnues).
3. Connecte-toi avec ton identifiant et ton mot de passe de l'ENT.

Chaque push recompile l'APK avec GitHub Actions. Les nouvelles versions s'installent par-dessus l'ancienne, sans perdre tes données.

### Sur iPhone (ou n'importe quel navigateur) : le site

Blagnion existe aussi en site installable, avec la même DA, les mêmes thèmes, les notes, le simulateur, l'emploi du temps et les notifications :
<https://scodocprime-web.florian-taesch-wolffer-gaming.workers.dev>

Il n'a pas tout : pas d'onglet Examens, et les mails et Iris s'ouvrent dans le navigateur, où il faut se connecter soi-même.

1. Ouvre le lien dans **Safari**.
2. Bouton **Partager** → **Sur l'écran d'accueil** → **Ajouter**.
3. Ouvre Blagnion depuis l'icône et connecte-toi avec tes identifiants de l'ENT.
4. Pour les notifications : Plus → Paramètres → Notifications → **Activer** (iOS 16.4 minimum, seulement depuis l'icône de l'écran d'accueil).

Contrairement à l'appli Android, le site passe par notre serveur (des Workers Cloudflare) pour parler à l'université : le détail,
ce qui est stocké et les risques restants sont dans [`docs/web/SECURITE.md`](docs/web/SECURITE.md).

## Sécurité

- **Pas de serveur intermédiaire (appli Android)** : l'appli parle directement aux services de l'université (CAS, ScoDoc, Iris, messagerie). Tes identifiants et tes notes ne partent nulle part ailleurs.
- **Mot de passe chiffré** : stocké en AES-GCM avec une clé du Keystore Android. La clé reste dans le coffre-fort du téléphone (matériel sur presque tous les modèles) : l'appli s'en sert sans jamais pouvoir la lire. Un mot de passe refusé n'est pas renvoyé en boucle.
- **Pas de sauvegarde cloud** : la sauvegarde Android et le transfert vers un nouveau téléphone sont désactivés, rien ne part chez Google.
- **HTTPS obligatoire** : le trafic non chiffré et le contenu mixte sont refusés, sur toutes les versions d'Android. Un formulaire de connexion n'est jamais renvoyé vers un autre site par une redirection.
- **Pages web cloisonnées** : les pages Iris et Mails n'ont pas accès aux fichiers du téléphone. Lors d'un téléchargement, les cookies ne sont envoyés qu'aux domaines de l'université. Un lien ou une redirection qui sort des domaines de l'université s'ouvre dans ton navigateur ; si une page envoie malgré tout un formulaire vers un autre site, un bandeau le signale et propose de revenir. Tes identifiants ne sont remplis que sur les pages de connexion de l'université.
- **Verrouillage biométrique** en option, avec masquage de l'appli dans les apps récentes. Changer l'adresse ScoDoc demande aussi l'empreinte et efface les identifiants enregistrés.
- **Code ouvert** : tout est lisible ici. Aucune clé ni aucun mot de passe n'est posté.

Blagnion n'est pas une appli officielle de l'IUT ou de l'université. Elle décline toute responsabilité en cas de perte ou de vol de données par des tiers.
