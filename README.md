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

## Sécurité

- **Pas de serveur intermédiaire** : l'appli parle directement aux services de l'université (CAS, ScoDoc, Iris, messagerie). Tes identifiants et tes notes ne partent nulle part ailleurs.
- **Mot de passe chiffré** : stocké en AES-GCM avec une clé du Keystore Android. La clé reste dans le matériel du téléphone et ne peut pas en être extraite.
- **Pas de sauvegarde cloud** : la sauvegarde Android est désactivée, rien ne part chez Google.
- **HTTPS obligatoire** : le trafic non chiffré et le contenu mixte sont refusés.
- **Pages web cloisonnées** : les vues Iris et Mails n'ont pas accès aux fichiers du téléphone. Lors d'un téléchargement, les cookies ne sont envoyés qu'aux domaines de l'université.
- **Verrouillage biométrique** en option, avec masquage de l'appli dans les apps récentes.
- **Code ouvert** : tout est lisible ici. Aucune clé ni aucun mot de passe n'est dans le dépôt : la clé de signature de l'APK est un secret GitHub Actions.

Blagnion n'est pas une appli officielle de l'IUT ou de l'université.
