# Prisme : pictos des menus (cahier des charges)

À transmettre tel quel à l'illustrateur (humain ou IA), avec trois fichiers de référence :
`src/assets/prisme/icons/films.svg`, `search.svg` et `settings.svg`.

## État

Livrés le 15/12/2026 (44 fichiers conformes) et branchés : composant `components/prisme/PrismeIcon.tsx`,
styles en fin de `styles/_prisme-icons.scss`. Pour un nouveau picto : déposer le SVG, ajouter son nom
dans `PRISME_ICONS` et dans `$prisme-icon-names` (un test vérifie que les deux et le fichier concordent).

## Contexte

Prisme est un lecteur multimédia personnel (films, séries, sagas) avec une interface sombre.
Ces pictos servent dans la barre latérale du site et dans le menu d'administration du serveur.
Ils s'affichent à côté d'un libellé, **en 24 px environ**, souvent à 30 px sur un téléviseur
vu à trois mètres. Ils doivent se lire d'un coup d'œil : un seul objet par picto, pas de scène.

Le jeu existant de Prisme (films, séries, recherche, réglages, lecture…) fixe le style.
Les nouveaux pictos doivent lui ressembler au point qu'on ne voie pas la différence.

## Style (identique au jeu existant)

- **Trait** et non aplat : contours de **1,65** d'épaisseur, extrémités et angles **arrondis**
  (`stroke-linecap="round"`, `stroke-linejoin="round"`).
- **Deux tons, pas plus** :
  - forme principale en `#f0f3ff` (presque blanc, légèrement bleuté) ;
  - un détail d'accent en `#b7bdf8` (lavande), en trait ou en petit aplat. C'est la « touche Prisme » :
    l'élément qui donne le sens (le triangle de lecture, le manche de la loupe, les curseurs).
- Angles légèrement adoucis (rayon 1 à 1,8 sur les rectangles), lignes simples, pas de dégradé,
  pas d'ombre, pas de texte ni de lettre dans le dessin.
- Silhouette équilibrée : marge de **2 à 3 unités** sur chaque bord de la grille de 24, dessin centré
  optiquement. Tous les pictos doivent avoir à peu près le même « poids » visuel.
- Pas de détail plus petit que 1,5 unité : il disparaîtrait en 24 px.

## Lisibilité à vérifier

- Sur fond sombre `#11141c` et `#1e2638` (état normal).
- Sur le dégradé `#384569 → #20283d` (ligne sélectionnée).
- Au survol, la ligne devient claire (`#f0f3ff`) et le picto est **assombri** (filtre
  `brightness(0.25)`) : les deux tons deviennent gris foncé et doivent rester distincts.
  Un picto qui repose entièrement sur la couleur d'accent pour être compris ne passe pas.

## Format de livraison

- Un fichier **SVG** par picto, `viewBox="0 0 24 24"`, sans `width`/`height`.
- Uniquement des `<path>` (pas de `<text>`, `<image>`, `<style>`, `<filter>`, ni d'identifiant ou de classe).
- Couleurs écrites en dur sur chaque tracé (`stroke="#f0f3ff"`, `fill="none"`…), comme dans les fichiers de référence.
- Nom de fichier : celui de la colonne « Fichier » ci-dessous, en minuscules.
- Une planche d'aperçu (PNG) de tous les pictos côte à côte, sur fond `#11141c`, en 24 px et en 96 px.

## Liste

### Menu principal

| Fichier | Libellé | Idée | Remplace |
|---|---|---|---|
| `home.svg` | Accueil | une maison simple | Home |
| `sagas.svg` | Sagas | deux ou trois affiches de film empilées en décalé | VideoLibrary |
| `music.svg` | Musique | une note de musique | MusicNote |
| `photos.svg` | Photos et vidéos perso | un cadre avec une montagne | Photo |
| `live-tv.svg` | TV en direct | un téléviseur avec un point « en direct » en accent | LiveTv |
| `trailers.svg` | Bandes-annonces | un ticket de cinéma | Theaters |
| `music-videos.svg` | Clips | une note dans un cadre d'écran | MusicVideo |
| `books.svg` | Livres | un livre ouvert | Book |
| `playlists.svg` | Playlists | une liste à trois lignes avec un petit triangle de lecture | Queue |
| `folder.svg` | Autre médiathèque | un dossier | Folder |
| `mixed.svg` | Médiathèque mixte | un écran avec un triangle de lecture | OndemandVideo |
| `favorites.svg` | Favoris | un cœur | Favorite |
| `dashboard.svg` | Tableau de bord | quatre tuiles, dont une en accent | Dashboard |

Déjà dessinés, **à ne pas refaire** : Films (`films.svg`), Séries (`shows.svg`),
Rechercher (`search.svg`), Paramètres (`settings.svg`).

### Administration : état et médiathèque

| Fichier | Libellé | Idée | Remplace |
|---|---|---|---|
| `server-status.svg` | État du serveur | un écran avec une courbe de pouls | Monitor |
| `libraries.svg` | Médiathèques | des livres ou boîtiers alignés sur une étagère | LibraryBooks |
| `review.svg` | À corriger | une affiche avec un point d'exclamation ou une loupe | ImageSearch |
| `metadata-editor.svg` | Éditeur de métadonnées | une fiche avec un crayon | EditNote |
| `metadata-language.svg` | Langue des métadonnées | une bulle avec un globe ou deux lettres stylisées (sans vraie lettre) | Language |
| `presentation.svg` | Présentation | une grille d'affiches de tailles différentes | ViewQuilt |

### Administration : Prisme

| Fichier | Libellé | Idée | Remplace |
|---|---|---|---|
| `service-keys.svg` | Clés de services | une clé | Key |
| `recommendations.svg` | Recommandations | des étincelles | AutoAwesome |
| `sagas-recent.svg` | Sagas et ajouts récents | affiches empilées avec un petit « + » en accent | Collections |
| `auto-metadata.svg` | Métadonnées automatiques | une fiche avec une étincelle (≠ éditeur) | EditNote |

### Administration : lecture

| Fichier | Libellé | Idée | Remplace |
|---|---|---|---|
| `transcoding.svg` | Transcodage | deux flèches qui se croisent entre deux formats | Tune |
| `resume.svg` | Reprendre | une barre de progression avec une flèche de reprise | Replay |
| `streaming.svg` | Diffusion | des ondes qui partent d'un point | Stream |
| `previews.svg` | Vignettes de navigation | une barre de lecture surmontée d'une vignette | PhotoLibrary |
| `devices.svg` | Appareils | un téléviseur et un téléphone | Devices |

### Administration : utilisateurs et système

| Fichier | Libellé | Idée | Remplace |
|---|---|---|---|
| `users.svg` | Utilisateurs | deux silhouettes | People |
| `general.svg` | Général | une roue dentée (≠ Paramètres, qui sont des curseurs) | Settings |
| `network.svg` | Réseau | trois nœuds reliés | Lan |
| `tasks.svg` | Tâches planifiées | une horloge | Schedule |
| `activity.svg` | Activité | une flèche circulaire autour d'aiguilles | History |
| `logs.svg` | Journaux | une page avec des lignes | Article |
| `backups.svg` | Sauvegardes | un nuage ou un disque avec une flèche vers le haut | Backup |

### Administration : avancé

| Fichier | Libellé | Idée | Remplace |
|---|---|---|---|
| `plugins.svg` | Extensions | une pièce de puzzle | Extension |
| `plugin-page.svg` | Autres pages d'extensions | une pièce de puzzle avec une petite page | AccountTree |
| `api-keys.svg` | Clés API | une clé avec des chevrons de code `< >` | VpnKey |
| `branding.svg` | Personnalisation | une palette de peintre | Palette |
| `kodi.svg` | Compatibilité Kodi | un document avec un triangle de lecture (aucun logo Kodi) | PlayCircle |
| `admin-live-tv.svg` | TV en direct (admin) | une antenne | LiveTv |
| `dvr.svg` | DVR | un point d'enregistrement dans un cadre | Dvr |

### Dans les pages

| Fichier | Usage | Idée | Remplace |
|---|---|---|---|
| `image-missing.svg` | vignette vide d'« À corriger » | une affiche barrée | ImageNotSupported |
| `expand.svg` | ouvrir le groupe « Avancé » | un chevron vers le bas (le même, retourné, sert à fermer) | ExpandMore / ExpandLess |

## Paires à bien distinguer

- Éditeur de métadonnées (crayon) / Métadonnées automatiques (étincelle).
- Paramètres (curseurs, déjà fait) / Général (roue dentée).
- TV en direct dans le menu (téléviseur) / dans l'admin (antenne).
- Clés de services (clé simple) / Clés API (clé et chevrons).
- Sagas (affiches empilées) / Sagas et ajouts récents (affiches empilées et « + »).

## Contraintes

- Aucun logo ni marque (Kodi, TMDb, Gemini…) : seulement des objets génériques.
- Pas de pictos copiés d'un jeu existant (Material, SF Symbols…) : dessin original.
