# Prisme pour macOS

Un seul paquet installe une seule application, `Prisme.app`, qui contient tout : le serveur Jellyfin 12.4 (binaires officiels non modifiés), FFmpeg, l’interface Prisme, le plugin Prisme Métadonnées et le lanceur de la barre des menus. `Jellyfin.app` n’est pas nécessaire. macOS 12 ou ultérieur, Apple Silicon.

## Utiliser

Ouvrir Prisme suffit : le serveur démarre, et la création du premier compte s’affiche dans le navigateur la première fois. Le menu **Prisme** donne l’adresse à saisir dans l’appli TV (cliquer pour la copier), ouvre l’interface, démarre, redémarre ou arrête le serveur, et permet d’ouvrir Prisme à la connexion.

**Arrêter le serveur** interrompt les lectures en cours. **Quitter le lanceur** ferme uniquement l’icône ; le serveur continue.

## Avec un Jellyfin existant

- Si une bibliothèque Jellyfin est déjà configurée sur ce compte (`~/Library/Application Support/jellyfin`), Prisme l’utilise sur place : mêmes comptes, médias et progression, sans copie. Sinon, les données sont créées dans `~/Library/Application Support/Prisme`.
- Si Jellyfin fonctionne déjà, Prisme propose de prendre sa place. Les deux ne doivent pas tourner en même temps sur la même bibliothèque.
- Le serveur reste un serveur Jellyfin : toutes les applications Jellyfin peuvent s’y connecter.

Le plugin est copié dans les données s’il est absent ou plus ancien. S’il est désinstallé depuis le tableau de bord, il n’est pas remis. Journal des démarrages : `log/prisme-launcher.log` dans le dossier des données.

Sur une installation neuve, saisir les clés Gemini, TMDb et OMDb dans Tableau de bord > Extensions > Prisme Métadonnées. La clé Gemini sert aussi aux recommandations de l’appli TV (0.8.0 ou ultérieure), qui n’en contient aucune.

## Compiler

Prérequis : Xcode, `Jellyfin.app` 12.4 officiel (source des binaires du serveur, sur la machine de compilation seulement) et l’interface compilée avec `JELLYFIN_VERSION=12.4.0 npm run build:production`.

```sh
PRISME_PLUGIN=/chemin/vers/Jellyfin.Plugin.PrismeMetadata.dll ./macos-launcher/package.sh /dossier/de/sortie
```

Sans `Jellyfin.app`, `PRISME_FROM=/Applications/Prisme.app` reprend le serveur officiel d'un Prisme déjà installé
(signature de l'équipe Jellyfin vérifiée).


`build.sh` produit seulement `Prisme.app`. `JELLYFIN_APP` et `PRISME_WEB` changent l’emplacement des sources. La variable d’environnement `PRISME_DATA` fait travailler le lanceur sur un autre dossier de données, pour les essais.

L’application a une signature locale ad hoc. Une distribution notarialisée demande un certificat Developer ID et une soumission Apple séparée. Les licences des composants sont dans `Contents/Resources/Licences`.
