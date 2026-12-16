# AGENTS.md — Jellyfin TV

Instructions pour les agents de code (Claude Code, Codex, Copilot…) qui travaillent sur ce dépôt.
Langue du projet : **français** (commentaires, textes de l'interface, messages de commit).

## Le projet

Client Android TV pour un serveur Jellyfin existant. On ne touche jamais au serveur.
Deux priorités guident chaque décision, dans cet ordre :

1. **Navigation à la télécommande** : le moins d'appuis possible, un focus toujours visible et prévisible.
2. **Fluidité** : aucune saccade au défilement, des écrans qui s'affichent tout de suite.

Avant d'ajouter une fonctionnalité, vérifier qu'elle ne dégrade aucun de ces deux points.

## Stack

- Kotlin 2.1, Jetpack Compose (BOM 2024.12), **Compose for TV** (`androidx.tv:tv-material`)
- Navigation Compose, ViewModel (sans framework d'injection : services via l'objet `Graph` dans `App.kt`)
- OkHttp + kotlinx.serialization : appels REST directs à Jellyfin (**serveur 10.9+**), pas de SDK
- Coil 2 pour les images, Media3/ExoPlayer pour la lecture
- minSdk 23, target/compileSdk 35, JDK 17, AGP 8.7, Gradle 8.11

## Commandes

```bash
./gradlew assembleDebug          # build debug
./gradlew assembleRelease        # build release (R8, signé avec la clé debug)
./gradlew installRelease         # installe sur la TV connectée (adb connect <ip>)
./gradlew lint                   # vérifications Android
```

Le projet doit compiler sans erreur avant toute livraison. Ne pas monter les versions
des dépendances sans raison, et le faire dans un changement séparé.

## Structure

```
app/src/main/java/fr/thomas/jellyfintv/
  App.kt                  Graph (services) + ImageLoader Coil
  data/JellyfinClient.kt  TOUS les appels réseau et la construction des URLs (sauf la découverte UDP)
  data/Models.kt          DTO Jellyfin (@Serializable, @Immutable)
  data/SessionStore.kt    serveur, jeton, userId, deviceId
  ui/AppNavigation.kt     routes + Navigator (play, openSeries, logout, open)
  ui/main/                NavigationDrawer + sections
  ui/home/ library/ series/ search/ settings/ login/ player/
  ui/components/          PosterCard, PivotScroll, TvTextField, ItemActionsHost
```

## Règles de navigation (à respecter dans tout nouvel écran)

- **Focus initial explicite** : chaque écran place lui-même le focus à l'ouverture
  (via `requestFocus` de `PosterCard` ou un `FocusRequester`). Jamais d'écran sans focus.
- **Mémoire du focus** : stocker la dernière position focalisée dans le ViewModel et la
  restaurer au retour. Ajouter `Modifier.focusRestorer()` sur chaque `LazyRow`, `LazyColumn`
  ou grille.
- **Un clic = l'action la plus probable** : passer par `Navigator.open(item)`. Les actions
  secondaires vont dans le menu d'appui long (`ItemActionsHost`), pas dans des écrans intermédiaires.
- **Retour prévisible** : `BackHandler` remonte d'abord dans l'écran (haut de liste,
  section Accueil) avant de quitter. Le retour ne doit jamais faire perdre de position.
- **Changer sur le focus quand c'est sans risque** (saisons, lettres) plutôt que d'exiger un clic.
- **Un bouton ne change jamais de taille au focus** : `scale = FixedButtonScale`, le focus se voit par la couleur
  (fond clair) ou un contour. Sur un menu flouté, les boutons ont une couleur pleine.
- Tester chaque écran **uniquement à la télécommande** : haut/bas/gauche/droite, OK, appui long, Retour.

## Règles de fluidité

- Listes : toujours des `Lazy*` avec `key = { it.id }`. Les modèles d'UI sont immuables
  (`@Immutable`, `List`, pas de `MutableList` exposée).
- Défilement : entourer les listes de `PivotScroll(fraction)` pour garder le focus à position fixe.
- Images : toujours via `JellyfinClient.posterUrl/landscapeUrl/backdropUrl` avec la taille
  **en pixels** de l'affichage. Jamais d'image pleine résolution dans une liste.
- Données : afficher l'existant immédiatement, rafraîchir en arrière-plan. Ne pas vider
  l'écran pendant un chargement si des données sont déjà là.
- Réseau : uniquement dans `JellyfinClient`, sur `Dispatchers.IO`. Demander le minimum de
  `fields`. Paralléliser avec `async` quand les appels sont indépendants.
- Animations : courtes (≈150 ms), pas de flou ni d'ombres lourdes (boîtiers TV peu puissants).
- Juger la fluidité sur un **build release**, jamais sur un build debug.

## API Jellyfin

- En-tête d'authentification construit par `JellyfinClient.authHeader()`. Ne jamais mettre
  le jeton dans une URL (`api_key`).
- Utiliser les routes 10.9+ : `/UserItems/Resume`, `/UserViews`, `/Items/Latest`,
  `/Items/{id}?userId=`, `/UserPlayedItems/{id}`.
- Les positions Jellyfin sont en ticks (1 ms = 10 000 ticks) : convertir dans le modèle.
- Toujours signaler la lecture (`reportStart`, `reportProgress`, `reportStopped`) pour que
  « Continuer à regarder » reste juste.

## Conventions de code

- Un écran = un fichier `XxxScreen.kt` + son ViewModel (même fichier si petit).
- État Compose dans le ViewModel (`mutableStateOf` avec `private set`), pas de logique métier
  dans les composables.
- Pas de nouvelle dépendance sans justification (poids de l'APK, performances).
- Textes de l'interface en français, directement dans le code pour l'instant.
- Commentaires courts, en français, qui expliquent le **pourquoi** côté navigation/fluidité.

## À ne pas faire

- Ne pas utiliser les composants Material (mobile) `androidx.compose.material3` pour l'UI :
  utiliser `androidx.tv.material3` (focus, échelle et couleurs pensés pour la TV).
- Ne pas ajouter de transitions longues ni d'écrans de confirmation superflus.
- Ne pas stocker de mot de passe : seul le jeton est conservé.
- Ne pas modifier `gradle/wrapper/` à la main.

## Pistes en cours (voir README)

Transcodage de secours, BlurHash, recherche vocale,
pistes audio/sous-titres mémorisées par série, Baseline Profile propre à l'appli.

## Découverte du serveur

- `data/ServerDiscovery.kt` : question UDP diffusée sur chaque sous-réseau (port 7359), puis vérification de l'adresse par
  `JellyfinClient.leadsTo`. L'adresse annoncée peut être fausse (VPN, conteneur) : celle de l'expéditeur sert de repli.
- Recherche active uniquement quand l'écran de connexion est visible. Après la première touche, une réponse tardive
  ne déplace plus le focus.

## Enchaînement des épisodes

- `data/NextEpisode.kt` choisit la suite et le moment d'affichage ; `PlayerViewModel.playNext` enchaîne dans le même
  lecteur (un seul décodeur vidéo). Réglage : `SessionStore.autoPlayNext`.
- `focusRestorer` fait planter l'appli si les éléments de la liste sont remplacés après sa sortie :
  envelopper la liste dans `key(...)` quand son contenu change entièrement (voir `SeriesScreen`).

## Sagas (collections)

- Réglage par compte/serveur : `SessionStore.groupCollections` (activé par défaut).
- Demander les collections Jellyfin via `collapseBoxSetItems`. Pour les films renvoyés séparément,
  `groupUncollectedMovies` utilise uniquement l'identifiant de collection TMDb fourni par Jellyfin.
  Les deux types de cartes sont représentés par `BoxSet` (`Item.isCollection`).
- `Navigator.open` envoie un `BoxSet` vers `collection/{id}` (`ui/collection/CollectionScreen.kt`).

## Recommandations Gemini

- Calculées par le plugin Prisme Métadonnées du serveur (`/Prisme/Recommendations`, dépôt voisin « Prisme Metadonnees ») :
  historique, catalogue, appel à Gemini, validation et cache y sont. **L'appli ne contient aucune clé** et ne doit
  jamais en recevoir une du serveur.
- `data/Recommendations.kt` : `RecommendationEngine` demande « Pour toi » (accueil) et « Dans le même esprit » (fiche film),
  puis charge les fiches. `supported()` vérifie que le serveur a le plugin et une clé. Jamais d'attente bloquant l'affichage.
- Sans plugin, sans clé, désactivé dans Réglages ou en cas d'erreur : pas de rangée « Pour toi », et la fiche film
  revient aux « Films similaires » de Jellyfin.

## Carrousel de l'accueil

- `data/DailySpotlight.kt` (même règle que Prisme Mobile) : le film du jour, gardé par rubrique dans `SessionStore.dailyPick`,
  ne change qu'à minuit ; les autres ajouts récents suivent, huit pages au plus.
- Gauche/Droite changent de page sur « Voir la fiche » ; sur la première page, Gauche rejoint le menu. Haut mène à
  « Tout voir », Bas à la première rangée. La clé de focus `hero` est restaurée au retour d'une fiche.

## Note Rotten Tomatoes

- Source : `CriticRating` de Jellyfin, écrit par le plugin Prisme Métadonnées depuis OMDb (clé OMDb, réglage
  « Rotten Tomatoes »). `Item.tomatometer` l'arrondit et l'écarte hors de 0 à 100 ; « frais » à partir de 60 %.
- Affichée sur les fiches film et série (TV : `ui/components/CriticScore.kt` ; Mobile : `FilmMetadata` de la fiche),
  jamais focalisable. Pictos `PrismeIcons.Tomato` / `Splat`, repris en SVG par Prisme Web.

## Catégories du menu

- Réglées dans Administration > Prisme > Catégories des applis, servies par le plugin (`/Prisme/Categories`).
  `data/Catalog.kt` : une catégorie = nom, picto, contenu (`Movies`/`Shows`/`Both`), médiathèques, supports.
  `data/Categories.kt` (`Graph.categories`) garde la dernière liste par serveur et par compte : le menu s'affiche
  sans attendre le réseau, puis se met à jour sans déplacer la sélection.
- TV : barre latérale = catégories cochées « TV » et non vides, puis Recherche et Réglages ; Retour ramène à la
  première. Mobile : boutons de « Bibliothèque » = catégories cochées « Mobile ».
- Sans plugin (404) : Films / Séries / Jeunesse avec les règles locales (`libraryIds == null`), et le choix
  « Bibliothèques Jeunesse » reste dans Réglages. Les identifiants `Movies`/`Shows`/`Youth` gardent le film du jour.
- Pictos : `ui/theme/PrismeCategoryIcons.kt`, généré depuis les SVG de Prisme Web (mêmes noms que `CATEGORY_ICONS`).


## Favoris

- Favoris Jellyfin du compte (`UserData.isFavorite`), partagés avec Prisme Web : `JellyfinClient.setFavorite` et
  `favorites`. Films et séries seulement : les sagas regroupées par Prisme n'existent pas sur le serveur.
- TV : « Ajouter aux favoris » / « Retirer des favoris » dans le menu d'appui long ; rangée « Favoris » de l'accueil,
  par rubrique, après « À suivre ». Quand une rangée apparaît au-dessus de la carte focalisée, l'accueil la garde à l'écran.
- TV : entrée « Favoris » de la barre latérale (`Section.Favorites`, avant Recherche) = grille `LibraryScreen` avec
  `Catalog.Favorites` (films et séries, sans regroupement), relue à chaque affichage ; si la carte focalisée disparaît,
  sa voisine prend le focus.
- Mobile : cœur à côté de « Lire » sur la fiche (bouton titré sur une série) ; rangée « Favoris » de l'accueil.

## Index alphabétique (mobile)

- `AlphabetScroller` à droite de la grille Bibliothèque dès 40 titres ; tri commun TV/mobile dans `data/Alphabet.kt`.
