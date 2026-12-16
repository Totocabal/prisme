# Prisme Métadonnées — plugin Jellyfin 12

Complète les fiches des films et séries en français :

| Champ | Source | Rôle de Gemini |
|---|---|---|
| Résumé (vide ou en anglais) | TMDb (fr) → sinon Wikipédia fr + OMDb | Rédige / traduit à partir des sources |
| Tags d'ambiance | Mots-clés TMDb, résumés | Choisit 3 à 5 tags en français |
| Genres (si aucun) | TMDb | — |
| Classification d'âge (`FR-12`…) | TMDb (sortie française) | — |
| Titre français | TMDb (fr) | — |
| Slogan | TMDb (fr) | Traduit un slogan resté en anglais |
| Note du public / critique | OMDb : IMDb, Rotten Tomatoes | — |

**Épisodes mal identifiés** : quand un épisode n'a pas de numéro, pas de résumé ou garde le nom brut du
fichier, le plugin cherche l'épisode TMDb correspondant, dans cet ordre :
1. le titre présent dans le nom du fichier (« Serie.S01E05.Le.Retour.1080p » → « Le Retour »), comparé aux titres français et anglais ;
2. le numéro déjà connu ;
3. la durée, seulement si un seul épisode de la saison a cette durée (à une minute près).
Il remet alors numéro, titre, résumé (traduit par Gemini s'il n'existe qu'en anglais) et date de diffusion.

Règles : seuls les champs vides ou en anglais sont modifiés, jamais un champ verrouillé
(cadenas dans « Modifier les métadonnées ») ni un élément entièrement verrouillé.
Un élément traité reçoit l'identifiant interne `PrismeMeta` : il n'est plus rappelé aux API ensuite.

## Recommandations pour l'appli TV

Le plugin calcule « Pour toi » et « Dans le même esprit » avec la même clé Gemini. L'appli ne reçoit que des
identifiants et une raison courte, jamais la clé.

| Route | Réponse |
|---|---|
| `GET /Prisme/Recommendations` | `Available` : une clé Gemini est-elle réglée ? |
| `GET /Prisme/Recommendations/ForYou?libraryIds=…&types=Movie,Series` | Titres non vus, selon l'historique du compte |
| `GET /Prisme/Recommendations/Similar/{film}?libraryIds=…` | Films dans le même esprit |

- Le compte vient du jeton de connexion. Seuls les titres qu'il a le droit de voir sont proposés.
- Cache sur le serveur (`cache/prisme/recommandations.json`) : 12 h pour « Pour toi », recalculé si l'historique
  change ; 30 jours par film, partagé entre les comptes. Après un échec de Gemini, nouvel essai au bout de 10 minutes.
- Essais sans vraie clé : la variable d'environnement `PRISME_GEMINI_URL` remplace l'adresse de Gemini.

## Identification par nom de fichier et durée

Quand Jellyfin ne trouve pas un film ou une série, ou choisit un homonyme, Prisme reprend le **nom du fichier**
(ou du dossier d'une série) : « Le.Diner.de.Cons.1998.FRENCH.1080p.BluRay.x264-GRP.mkv » → « Le Diner de Cons », 1998.
Il cherche sur TMDb et note chaque candidat sur 100 :

| Indice | Points |
| --- | --- |
| Titre (français ou original, accents et ponctuation ignorés) | jusqu'à 55 |
| Année | 20 si identique, 12 à un an près, −25 si très différente |
| Durée du film, ou durée type d'un épisode | 25 à 3 min près, jusqu'à −25 si très différente |
| Nombre d'épisodes d'une série | −15 si le dossier en contient plus que TMDb |

- **Sûr** (note ≥ 75 et 12 points d'avance) : Prisme pose l'identifiant TMDb et Jellyfin reprend fiche et images.
- **Doute** : jusqu'à cinq propositions dans Administration > Prisme > Identification (Prisme Web), avec affiche,
  année, durée et note. « Choisir » applique le titre ; « Garder la fiche actuelle » ne signale plus le titre.
  On peut aussi chercher un autre nom. Les mêmes propositions apparaissent dans « Identifier » (sans la durée :
  Jellyfin n'y transmet pas le fichier).
- Une identification déjà posée par Jellyfin est vérifiée : si la durée ne correspond pas (homonyme), le titre est
  signalé, jamais changé sans l'administrateur.
- Un choix fait par un administrateur (Prisme ou « Identifier ») n'est plus jamais remis en cause.
- Prisme passe après la lecture du fichier par Jellyfin (durée connue). Les séries sont vérifiées dès que leurs
  épisodes ont été lus, et la tâche « Vérifier l'identification des films et séries » repasse chaque nuit à 4 h.
- Identifiant interne `PrismeIdent` : `123` vérifié, `!123` choisi par un administrateur, `skip` laissé tel quel.
  Doutes gardés dans `cache/prisme/identification.json`.

| Route (administrateurs) | Rôle |
| --- | --- |
| `GET /Prisme/Admin/Identification` | `Available`, `Enabled`, titres douteux et propositions |
| `POST /Prisme/Admin/Identification/{item}/Apply` `{ "TmdbId": 123 }` | Applique un titre |
| `POST /Prisme/Admin/Identification/{item}/Dismiss` | Garde la fiche actuelle |
| `GET /Prisme/Admin/Identification/{item}/Proposals?query=…` | Cherche un autre nom |

Réglage : « Retrouver le film ou la série d'après le nom du fichier et la durée » (activé par défaut).

## Recherche d'images

Dans Prisme Web, « Modifier les images » > loupe permet de chercher un film, une série ou une saga par son nom
et d'en reprendre les visuels. Réservé aux administrateurs ; la clé TMDb reste sur le serveur.

| Route | Rôle |
| --- | --- |
| `GET /Prisme/Images` | `Available` : une clé TMDb est-elle réglée ? |
| `GET /Prisme/Images/Titles?query=…&preferredKind=movie\|tv\|collection` | Titres trouvés |
| `GET /Prisme/Images/Titles/{genre}/{id}?type=Primary&includeAllLanguages=false` | Images du titre |

Essais sans vraie clé : `PRISME_TMDB_URL` et `PRISME_TMDB_IMAGES_URL` remplacent les adresses de TMDb.

## Compiler

Prérequis : SDK .NET 10 (`brew install dotnet` sur Mac).

```
cd "Jellyfin.Plugin.PrismeMetadata"
dotnet publish -c Release -o ../publish
```

Le fichier utile est `publish/Jellyfin.Plugin.PrismeMetadata.dll`.

## Installer sur le serveur

1. Arrêter Jellyfin.
2. Créer un dossier `Prisme Métadonnées_1.0.0.0` dans le dossier `plugins` de Jellyfin.
   Son emplacement exact est indiqué dans Tableau de bord > Général > Chemins (« Données »). En général :
   - Windows (service) : `C:\ProgramData\Jellyfin\Server\plugins\`
   - Windows (lancé depuis la barre des tâches) : `%LOCALAPPDATA%\jellyfin\plugins\`
   - Mac : `~/Library/Application Support/jellyfin/plugins/`
3. Y copier `Jellyfin.Plugin.PrismeMetadata.dll`.
4. Redémarrer Jellyfin, puis Tableau de bord > Extensions > Prisme Métadonnées : saisir les clés.

## Utiliser

- Un seul élément : sur la fiche d'un film, d'une série ou d'un épisode (interface web), bouton ✨
  « Rechercher les métadonnées avec Prisme » à côté des boutons Lire / Favori… (administrateurs uniquement).
  Pour une série, seule la fiche de la série est traitée, pas ses épisodes.

- Automatique : chaque nouvel élément est complété à la fin de son actualisation de métadonnées.
- Toute la bibliothèque : Tableau de bord > Tâches planifiées > Prisme > « Compléter les métadonnées »
  (tous les jours à 3 h par défaut).
- Après un changement de réglages : « Recompléter toutes les métadonnées ».

Les journaux du serveur indiquent « Prisme : … » pour chaque élément traité.
