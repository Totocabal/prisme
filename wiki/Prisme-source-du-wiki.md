# Prisme — source de référence pour le wiki

## Consignes pour la rédaction du wiki

- Ce document est la **seule source** : ne rien inventer, ne rien supposer. Si une information manque, écrire
  « à compléter » plutôt que deviner.
- Langue : français, tutoiement, phrases courtes. Les noms d'écrans, de boutons et de menus sont écrits
  **exactement** comme ici, entre guillemets « » ou en gras.
- Structure attendue : une page par grande partie (Présentation, Installation, Administration, Plugin, Applis,
  Dépannage), et **une sous-page par entrée du menu d'administration**. Chaque sous-page suit le même plan :
  *À quoi ça sert*, *Où la trouver*, *Ce qu'on voit à l'écran*, *Chaque réglage ou bouton* (tableau),
  *Effet dans les applis*, *Bon à savoir*.
- Les parties marquées « (Jellyfin) » sont des écrans standard de Jellyfin, simplement renommés ou rangés par
  Prisme : les décrire brièvement et renvoyer à la documentation officielle de Jellyfin pour le détail.
- Versions décrites : Prisme 2.4.0 (serveur macOS, interface web et plugin), Prisme TV 0.12.1, Prisme Mobile 0.6.1.
  Les fonctions marquées *(2.4.0)* n'existent pas dans les versions précédentes.

---

## 1. Présentation

Prisme est un ensemble construit autour d'un serveur **Jellyfin** (logiciel libre de médiathèque) :

| Élément | Rôle |
| --- | --- |
| **Prisme pour macOS** (`Prisme.app`) | Une seule application qui contient tout : le serveur Jellyfin 12.4 officiel (non modifié), FFmpeg, l'interface Prisme Web, le plugin Prisme Métadonnées et un lanceur dans la barre des menus. |
| **Prisme Web** | L'interface web du serveur (lecture et administration), adaptée de celle de Jellyfin. Ouverte depuis le navigateur. |
| **Prisme Métadonnées** | Le plugin du serveur : complète les fiches, identifie les fichiers, cherche les images, calcule les recommandations, sert les catégories aux applis. |
| **Prisme TV** | L'appli Android TV, pensée pour la télécommande. |
| **Prisme Mobile** | L'appli Android pour téléphone. |

Points communs importants :

- Le serveur reste un serveur Jellyfin : **toutes les applis Jellyfin** peuvent aussi s'y connecter.
- Les **clés de services** (TMDb, OMDb, Gemini) restent sur le serveur. Les applis n'en contiennent aucune et n'en
  reçoivent jamais.
- Prisme fonctionne **sans aucune clé** : chaque clé ajoute des fonctions, aucune n'est obligatoire.

---

## 2. Installer et démarrer (macOS)

- Configuration : macOS 12 ou ultérieur, Mac Apple Silicon.
- Un seul paquet `Prisme-<version>.pkg` installe `Prisme.app`. Il n'est pas nécessaire d'installer Jellyfin.
  L'installation demande le mot de passe administrateur du Mac et remplace la version précédente.
- **Premier lancement** : le serveur démarre et l'assistant de création du premier compte s'ouvre dans le navigateur.
  L'assistant contient une étape Prisme **« Services facultatifs »** : on peut y saisir et tester les clés, ou
  choisir **« Plus tard »** (elles se règlent ensuite dans Administration > Prisme > Clés de services).
- **Menu Prisme** (icône de la barre des menus) :
  - affiche l'**adresse du serveur** à saisir dans l'appli TV (un clic la copie) ;
  - ouvre l'interface ;
  - démarre, redémarre ou arrête le serveur ;
  - option pour ouvrir Prisme à la connexion au Mac.
- **Arrêter le serveur** interrompt les lectures en cours. **Quitter le lanceur** ferme seulement l'icône : le serveur continue.
- **Avec un Jellyfin existant** : si une bibliothèque Jellyfin existe déjà sur le compte macOS
  (`~/Library/Application Support/jellyfin`), Prisme l'utilise sur place (mêmes comptes, médias, progression, sans copie).
  Sinon, les données sont créées dans `~/Library/Application Support/Prisme`. Si Jellyfin tourne déjà, Prisme propose
  de prendre sa place : les deux ne doivent pas tourner en même temps sur la même bibliothèque.
- Le plugin est copié dans les données du serveur s'il est absent ou plus ancien. S'il a été désinstallé depuis
  l'administration, il n'est pas remis.
- Journal du lanceur : `log/prisme-launcher.log` dans le dossier des données.

---

## 3. L'administration : vue d'ensemble

Accès : menu du compte > **Administration** (compte administrateur uniquement). Le menu latéral est organisé ainsi :

| Section | Entrées |
| --- | --- |
| *(en haut)* | État du serveur |
| **Médiathèque** | Médiathèques · À corriger · Identification *(2.4.0)* · Éditeur de métadonnées · Langue des métadonnées · Présentation |
| **Prisme** | Clés de services · Catégories des applis · Recommandations · Sagas et ajouts récents · Métadonnées automatiques |
| **Lecture** | Transcodage · Reprise · Streaming · Vignettes de navigation · Appareils |
| *(comptes)* | Utilisateurs |
| **Système** | Général · Réseau · Tâches planifiées · Activité · Journaux · Sauvegardes |
| **Avancé** | Extensions (et la page de chaque extension) · Clés API · Personnalisation · Compatibilité Kodi · TV en direct · Enregistrements |

Quand le plugin Prisme Métadonnées ne répond pas, les pages Prisme affichent : « Le plugin Prisme Métadonnées ne
répond pas. Vérifie qu'il est installé et activé dans Avancé > Extensions. »

---

## 4. État du serveur

Page d'accueil de l'administration. En haut, des **cartes Prisme**, chacune cliquable vers la page concernée :

| Carte | Contenu | Actions | Lien |
| --- | --- | --- | --- |
| **Médiathèque** | État de l'**Analyse** (scan des médiathèques) et de la **Complétion** (tâche Prisme « Compléter les métadonnées ») : « en cours… », date du dernier passage, ou « jamais lancée ». | **Analyser** (lance le scan de toutes les médiathèques) · **Compléter** (lance la complétion Prisme) | Médiathèques |
| **Lectures en cours** | Qui regarde quoi, avec « en pause » le cas échéant ; sinon « Rien en lecture. » | — | Appareils |
| **À corriger** | Nombre de « fiches avec une image manquante », ou « toutes les images sont là ». | — | À corriger |
| **Clés de services** | Une pastille par service : TMDb, Gemini, OMDb · « Configurée » / « Non configurée ». Mention « Les recommandations sont désactivées. » si c'est le cas. | — | Clés de services |
| **Disque** | Espace libre sur le disque le plus plein (« X libres sur Y ») et lequel : « bibliothèque … » ou « données du serveur ». | — | Général |

En dessous, les blocs standard de Jellyfin : informations du serveur, nombre d'éléments, tâches en cours, appareils,
activité récente, alertes, chemins du serveur. Boutons **Redémarrer** et **Arrêter** (avec confirmation).

---

## 5. Section Médiathèque

### 5.1 Médiathèques (Jellyfin)
Ajout, suppression et réglages des médiathèques (dossiers, type de contenu, langue, fournisseurs de métadonnées et
d'images). Bouton de scan de toutes les médiathèques.

### 5.2 À corriger
**À quoi ça sert** : repérer les films, séries et sagas auxquels il manque une image utilisée par les applis Prisme.

**Écran** : texte d'aide, puis trois onglets, chacun avec son explication :

| Onglet | Effet dans les applis quand l'image manque |
| --- | --- |
| **Sans logo** | La TV affiche le titre en texte à la place du logo. Les sagas reprennent le logo de leur premier film. |
| **Sans affiche** | La carte reste vide dans les rangées et les grilles. |
| **Sans fond** | Pas de fond dans le carrousel de l'accueil ni derrière la fiche. |

Chaque ligne montre une vignette, le titre et deux boutons :

- **Chercher** : demande au serveur **seulement les images manquantes** de cette fiche (« Recherche… » pendant l'opération).
- **Images** : ouvre l'éditeur d'images de la fiche, avec la **recherche par titre** Prisme (voir 5.4).

La liste s'affiche par paquets de 60 : **Afficher plus (N restants)**. Quand tout est complet :
« Rien à corriger : toutes les images sont là. »

### 5.3 Identification *(2.4.0)*
**À quoi ça sert** : vérifier que chaque film ou série correspond bien à son fichier, et trancher quand Prisme hésite.

**Principe** :
- Prisme lit le **nom du fichier** (ou du dossier pour une série), en retire ce qui n'est pas le titre (qualité, langue,
  codec, groupe de diffusion…) et garde l'**année**. Exemple : `Le.Diner.de.Cons.1998.FRENCH.1080p.BluRay.x264-GRP.mkv`
  → « Le Diner de Cons », 1998.
- Il cherche sur TMDb et donne à chaque candidat une **note sur 100** :

  | Indice | Points |
  | --- | --- |
  | Titre (français ou original, accents et ponctuation ignorés) | jusqu'à 55 |
  | Année | +20 si identique, +12 à un an près, −25 si très différente |
  | Durée du film, ou durée type d'un épisode | +25 à 3 min près, jusqu'à −25 si très différente |
  | Nombre d'épisodes d'une série | −15 si le dossier en contient plus que TMDb |

- **Sûr** (note ≥ 75 et 12 points d'avance sur le suivant) : Prisme identifie seul ; Jellyfin reprend la fiche et
  les images TMDb (affiche, logo, fond).
- **Doute** : le titre apparaît sur cette page avec jusqu'à 5 propositions.
- Un titre déjà identifié par Jellyfin est aussi vérifié : si la durée ne colle pas (homonyme, par exemple un film
  de 3 minutes identifié comme un long métrage), il est **signalé**, jamais changé sans l'administrateur.
- Un choix fait par un administrateur (ici ou dans la fenêtre « Identifier » de Jellyfin) n'est **plus jamais remis en cause**.
- Il faut une **clé TMDb**. Sinon la page affiche : « Il faut une clé TMDb : Administration > Prisme > Clés de services. »

**Écran** :
- Texte d'aide, puis bouton **Vérifier toute la bibliothèque** (lance la tâche « Vérifier l'identification des
  films et séries » ; « Vérification en cours… » pendant qu'elle tourne).
- Pour chaque titre douteux :
  - le nom actuel (lien vers la fiche), le **nom du fichier**, le type (Film/Série), l'année et la durée
    (pour une série : « N épisodes de X min ») ;
  - la **raison** : « Aucun titre TMDb ne correspond au nom du fichier. », « Plusieurs titres sont possibles. » ou
    « L'identification actuelle ne correspond pas à la durée ou au nom du fichier. » ;
  - les **propositions** : affiche, titre (lien vers TMDb), titre original, année, durée, explication
    (par ex. « même titre, année 2019 (fichier 2020), durée 1 h 44 (fichier 1 h 30) ») et note colorée
    (vert ≥ 75, orange ≥ 50, gris en dessous) ;
  - bouton **Choisir** sur chaque proposition (la fiche actuelle est marquée « Fiche actuelle ») ;
  - bouton **Garder la fiche actuelle** (ou **Ignorer** si le titre n'a pas de fiche) : le titre n'est plus signalé ;
  - champ **« Autre titre à chercher (avec l'année si besoin) »** + **Chercher** : remplace les propositions par
    celles du nom tapé.
- Quand il n'y a rien : « Aucun doute : tous les titres vérifiés correspondent à leur fichier. »
- Si l'identification automatique est coupée dans le plugin : « L'identification automatique est désactivée… seuls
  les doutes déjà relevés sont listés. »

**Après « Choisir »** : la fiche est entièrement réactualisée depuis TMDb (textes et images), en quelques secondes.

**Bon à savoir** :
- Les propositions Prisme apparaissent aussi dans la fenêtre **« Identifier »** de Jellyfin (menu ⋮ d'une fiche),
  avec la mention « Prisme : correspondance N % ». Elles y sont classées **sans la durée** (Jellyfin ne transmet pas
  le fichier) : cette page est plus précise.
- Les séries sont vérifiées dès que la durée de leurs épisodes est connue ; la tâche repasse chaque nuit à 4 h.

### 5.4 Éditeur de métadonnées (Jellyfin, enrichi)
Modification des fiches (titre, résumé, genres, étiquettes, classification, identifiants…) et verrouillage des champs.
Ajout Prisme dans l'**éditeur d'images** : champ « Rechercher un film, une série ou une saga » qui cherche **par titre**
sur TMDb et propose les images du titre choisi, ou celles de « Cette fiche ».

### 5.5 Langue des métadonnées (Jellyfin)
Langue et pays préférés pour les métadonnées téléchargées.

### 5.6 Présentation (Jellyfin)
Réglages d'affichage des médiathèques.

---

## 6. Section Prisme

### 6.1 Clés de services
**Texte d'aide** : « Facultatives : Prisme fonctionne sans elles, ces services ne font qu'ajouter. Les clés restent sur
le serveur et ne sont plus jamais affichées. »

Une carte par service :

| Service | Ce qu'il apporte | Où obtenir la clé |
| --- | --- | --- |
| **TMDb** | Affiches, logos, sagas et informations manquantes ; recherche par titre dans l'éditeur d'images ; identification par nom de fichier *(2.4.0)*. | themoviedb.org > Paramètres > API (clé v3) |
| **Gemini** | Recommandations « Pour toi » et « Dans le même esprit » ; traductions en français des résumés et des tags ; rédaction de ce qui manque. | aistudio.google.com > Get API key |
| **OMDb** | Notes IMDb et Rotten Tomatoes sur les fiches. | omdbapi.com > API Key (offre gratuite : 1 000 requêtes par jour) |

Sur chaque carte :
- pastille **Configurée** / **Non configurée** et lien **Obtenir une clé** ;
- champ **Clé API** (ou **Nouvelle clé** si une clé existe : « Laisser vide pour garder la clé actuelle. ») ;
- pour Gemini seulement, champ **Modèle** (« Le modèle Gemini utilisé pour les recommandations et les traductions. »,
  par défaut `gemini-flash-lite-latest`) ;
- **Tester** : essaie la clé (tapée ou enregistrée) et affiche le résultat ; **Enregistrer** ; **Retirer la clé**.

**Confidentialité** : avec une clé Gemini, des titres de la bibliothèque et l'historique du compte sont envoyés à
Gemini pour calculer les recommandations.

### 6.2 Catégories des applis
**À quoi ça sert** : composer le menu des applis Prisme (barre latérale de la TV, rubriques du Mobile, barre latérale
du Web).

**Écran** :
- Liste des catégories, dans l'ordre du menu. Chaque ligne : poignée de déplacement (glisser-déposer, ou flèches
  « Monter » / « Descendre »), picto, nom, type de contenu, nombre de médiathèques, pastilles **TV / Mobile / Web**
  (supports où elle s'affiche) et bouton **Modifier**.
- Message « Dans aucune catégorie : … » qui liste les médiathèques non rangées.
- Boutons **Ajouter une catégorie**, **Enregistrer**, **Annuler**, **Revenir aux catégories de départ**
  (confirmation : « Films, Séries et Jeunesse remplaceront tes catégories et suivront de nouveau tes médiathèques. »).
- Après enregistrement : « Catégories enregistrées. Les applis les prennent à leur prochaine ouverture. »

**Fenêtre d'une catégorie** :

| Champ | Choix |
| --- | --- |
| **Nom** | Texte libre (obligatoire). |
| **Picto** | films, shows, youth, sagas, mixed, trailers, music, music-videos, photos, books, live-tv, playlists, favorites, recommendations, home, folder. |
| **Montre dans ces médiathèques** | Films · Séries · Films et séries. |
| **Médiathèques** | Cases à cocher, une par médiathèque. |
| **Affichée sur** | TV · Mobile · Web. |
| *(bouton)* | **Supprimer** (catégorie existante). |

**Catégories de départ** (tant que rien n'est enregistré, elles suivent les médiathèques) : **Films**, **Séries**,
**Jeunesse**. Jeunesse regroupe les médiathèques nommées « Jeunesse », « Enfants », « Kids » ou « Children ».

**Effet dans les applis** :
- TV : barre latérale = catégories cochées « TV » et non vides, puis Favoris, Recherche et Réglages.
- Mobile : boutons de l'onglet « Bibliothèque » = catégories cochées « Mobile », puis Favoris.
- Les applis gardent la dernière liste reçue : le menu s'affiche sans attendre le réseau, puis se met à jour.
- Sans le plugin, les applis reviennent à Films / Séries / Jeunesse.

### 6.3 Recommandations
**Texte d'aide** : « Calculées par le serveur à partir de l'historique de chaque compte. Les applis ne reçoivent que
des titres de la médiathèque. »

- Sans clé Gemini : « Les recommandations ont besoin d'une clé Gemini : » + lien vers Clés de services.
- Interrupteur **Proposer des recommandations aux applis**. Désactivé, la TV n'affiche pas la rangée « Pour toi »
  et la fiche film reprend les films similaires de Jellyfin.
- Bloc **Cache** : « N résultats gardés. Ils sont recalculés après quelques heures, ou quand l'historique change. »
  Bouton **Vider le cache** (« les prochaines demandes interrogeront de nouveau Gemini »).

**Effet dans les applis** : rangée « Pour toi » sur l'accueil TV ; rangée « Dans le même esprit » sur la fiche d'un
film. Chaque utilisateur peut aussi couper les recommandations dans les Réglages de son appli.

### 6.4 Sagas et ajouts récents
**Texte d'aide** : « Comment les collections et les nouveautés apparaissent sur les accueils et dans les applis Prisme. »

| Réglage | Effet |
| --- | --- |
| **Grouper les films en collections** | Les films d'une même collection sont regroupés en un seul élément (une « saga »). |
| **Grouper les séries dans les collections** | Idem pour les séries. |
| **Ajouts récents** > **Choix de la date d'ajout pour le nouveau contenu** | « Utiliser la date d'ajout dans la médiathèque » ou « Utiliser la date de création du fichier ». Une date présente dans les métadonnées passe toujours avant. |

Les applis regroupent aussi, si l'utilisateur le laisse activé (réglage « Regrouper les sagas »), les films d'une même
collection TMDb même quand Jellyfin ne les a pas réunis.

### 6.5 Métadonnées automatiques
Ouvre la **page du plugin Prisme Métadonnées** (voir partie 7).

---

## 7. Plugin Prisme Métadonnées : page de réglages

Accès : Administration > Prisme > **Métadonnées automatiques** (ou Avancé > Extensions > Prisme Métadonnées).

### 7.0 Comprendre le traitement d'une fiche (à mettre en avant dans le wiki)

Quand un fichier arrive, **Jellyfin passe d'abord**, puis Prisme, en trois étapes. La page de réglages suit cet ordre.

| Ordre | Qui | Ce qui se passe |
| --- | --- | --- |
| 1 | Jellyfin | Repère le fichier et crée une fiche presque vide. |
| 2 | Jellyfin (son TMDb intégré, sans clé) | Devine le titre d'après le nom du fichier ; récupère fiche, acteurs, genres et images. |
| 3 | Jellyfin | Lit le fichier : durée, pistes audio, sous-titres. |
| 4 | **Prisme — 1. Identifier** (TMDb, clé Prisme) | Vérifie avec le nom du fichier, l'année et **la durée** que c'est le bon titre ; corrige les épisodes mal reconnus. Dans le doute : rien ne change, le titre va dans la page Identification. **Gemini n'intervient pas.** |
| 5 | **Prisme — 2. Compléter** (TMDb, OMDb, Wikipédia, Gemini) | Remplit les champs vides ou restés en anglais : titre traduit, résumé, slogan, classification, notes, genres manquants, tags d'ambiance. **Seul endroit où Gemini rédige ou traduit.** |
| 6 | **Prisme — 3. Uniformiser** (aucun service) | Remplace les genres des films par la liste Prisme et pose l'étiquette de public. |

À retenir : **identifier** = « quel film est-ce ? » ; **compléter** = « la fiche est-elle complète et en français ? ».
Gemini sert à deux choses sans lien : compléter les fiches, et calculer les recommandations. Il y a **deux TMDb** :
celui de Jellyfin (étape 2, rien à régler) et celui de Prisme avec ta clé (étapes 4 et 5, recherche d'images).

### 7.1 En-tête de la page
- Texte qui résume les trois étapes. « Un champ verrouillé n'est jamais modifié. »
- **Pastilles des clés** : TMDb, OMDb, Gemini, avec ✓ (configurée) ou – (absente). La valeur des clés n'est jamais
  affichée. Bouton **Régler les clés** (descend à la section Clés).
- Sous chaque réglage, en petit, le **service utilisé** (TMDb, OMDb, Gemini, « sans clé »). Sans la clé, le réglage
  n'a simplement pas d'effet.

### 7.2 Étape « 1. Identifier »
| Réglage | Service | Défaut | Rôle |
| --- | --- | --- | --- |
| Retrouver le film ou la série d'après le nom du fichier et la durée *(2.4.0)* | TMDb | activé | Voir 5.3. Dans le doute, rien ne change : les propositions attendent dans Médiathèque > Identification. |
| Retrouver numéro, titre et résumé des épisodes mal identifiés | TMDb | activé | Corrige les épisodes reconnus de travers. |
| … en reconnaissant l'épisode par le titre dans le nom du fichier | — | activé | Quand le fichier contient le titre de l'épisode. |
| … et en dernier recours par la durée (si un seul épisode de la saison correspond) | — | activé | Méthode la moins sûre. |

### 7.3 Étape « 2. Compléter »
Seuls les champs vides, ou restés en anglais, sont remplis.

| Réglage | Service | Défaut |
| --- | --- | --- |
| Langue des fiches (code) | — | `fr` |
| Pays de la classification d'âge (code) — FR donne « FR-12 », US donne « PG-13 » | — | `FR` |
| Traduire aussi ce qui est déjà rempli en anglais (résumés, genres, tags, titres d'épisodes) | Gemini | activé |
| **Textes** : Titre traduit | TMDb | activé |
| Résumé manquant ou en anglais | TMDb, Wikipédia, puis Gemini | activé |
| Slogan | TMDb, traduit par Gemini | activé |
| Consulter Wikipédia | sans clé | activé |
| **Classification et notes** : Classification d'âge du pays, si absente | TMDb | activé |
| Note IMDb comme note du public | OMDb | activé |
| Rotten Tomatoes comme note critique | OMDb | activé |
| **Genres et tags** : Genres, quand la fiche n'en a aucun | TMDb | activé |
| Tags d'ambiance et de thème (ex. « voyage dans le temps », « huis clos ») — à ne pas confondre avec l'étiquette de public | Gemini | activé |
| Nombre maximal de tags ajoutés par fiche | — | 5 |

La note Rotten Tomatoes s'affiche sur les fiches TV et Mobile : tomate rouge si « frais » (60 % et plus),
éclaboussure verte sinon.

### 7.4 Étape « 3. Uniformiser (films) » *(2.4.0)*
**Remplacer les genres par la liste Prisme et indiquer le public** (activé par défaut, aucun service appelé).

- Les genres de chaque **film** sont remplacés par une liste fixe, toujours écrite pareil, quelle que soit la source
  (TMDb en français ou en anglais, IMDb, fichier NFO) :
  Action, Aventure, Animation, Biopic, Comédie, Comédie musicale, Documentaire, Drame, Fantastique, Guerre,
  Historique, Horreur, Musique, Policier, Romance, Science-fiction, Sport, Thriller, Western.
- Exemples : « Sci-Fi », « Science Fiction » → Science-fiction ; « Sci-Fi & Fantasy » → Science-fiction **et**
  Fantastique ; « Crime » → Policier ; « Mystère » → Thriller ; « Biography » → Biopic.
- Retirés : « Familial » et « Enfants » (c'est le public), « Téléfilm » (c'est un format).
- Certains mots-clés TMDb ajoutent un genre absent chez TMDb : biography → Biopic, musical → Comédie musicale,
  sports → Sport ; un film de concert → Documentaire et Musique.
- **Documentaires** : « Musique » est gardé (un documentaire sur Oasis → Documentaire, Musique) et « Biopic » n'est
  jamais ajouté. Sur une fiction, « Musique » est retiré (Bohemian Rhapsody → Biopic, Drame).
- **Public** : une étiquette (tag) par film :

  | Étiquette | Règle |
  | --- | --- |
  | **Adultes** | Classification 16 ans et plus (FR-16, FR-18, R, NC-17, TV-MA…). |
  | **Adolescents** | Classification 12 à 15 ans (FR-12, PG-13, TV-14…). |
  | **Enfants** | Film familial, ou film d'animation sans limite d'âge. |
  | **Tous publics** | Autre film sans limite d'âge. |
  | *(aucune)* | Ni classification ni indice. |

- Seule l'étiquette posée par Prisme change ; les étiquettes saisies à la main restent. Un champ **verrouillé**
  (genres ou étiquettes) n'est jamais modifié. Les séries ne sont pas concernées.
- Films déjà présents : tâche « Uniformiser les genres et le public des films ».

### 7.5 « Quand Prisme intervient »
| Réglage | Défaut | Rôle |
| --- | --- | --- |
| Compléter à chaque actualisation des métadonnées | activé | Décoché, la complétion (étape 2) et la correction des épisodes attendent la tâche de la nuit. La vérification de l'identification et l'uniformisation ont toujours lieu. |
| Recompléter une fiche quand je l'actualise à la main (menu ⋮ > Actualiser les métadonnées), même déjà complétée | activé | Force la complétion d'une fiche précise. |
| Pause entre deux fiches pendant les tâches (ms) | 1 500 | Ménage les services gratuits (OMDb : 1 000 requêtes par jour). |

Rappel des tâches de nuit en bas de section (voir partie 8).

### 7.6 « Clés »
Champs **en écriture seule** : Nouvelle clé TMDb (v3), Nouvelle clé OMDb, Nouvelle clé Gemini, Modèle Gemini.
Toujours vides à l'ouverture : taper une nouvelle clé la remplace, laisser vide garde l'actuelle. Avec Prisme Web,
préférer Administration > Prisme > Clés de services (qui permet aussi de **tester** chaque clé). Cette section sert
surtout sur un serveur Jellyfin sans Prisme Web.

Bouton **Enregistrer** en bas de page ; les pastilles de l'en-tête se mettent à jour.

---

## 8. Tâches planifiées Prisme

Administration > Système > **Tâches planifiées**, catégorie **Prisme** :

| Tâche | Déclenchement par défaut | Rôle |
| --- | --- | --- |
| **Compléter les métadonnées** | Chaque jour à 3 h | Complète résumés, tags, classification, titre, slogan et notes des films et séries, et corrige les épisodes mal identifiés. Ne repasse pas sur ce qui est déjà complété. |
| **Recompléter toutes les métadonnées** | Manuel | Retraite tous les films et séries, même déjà complétés. Les champs verrouillés restent intacts. |
| **Vérifier l'identification des films et séries** *(2.4.0)* | Chaque jour à 4 h | Compare nom de fichier et durée aux fiches TMDb ; identifie les titres inconnus ; liste les doutes (page Identification). |
| **Uniformiser les genres et le public des films** *(2.4.0)* | Manuel | Applique la liste de genres et l'étiquette de public aux films déjà présents. À lancer une fois après la mise à jour. |

La carte « Médiathèque » de l'État du serveur lance aussi la complétion (bouton **Compléter**).

---

## 9. Autres sections de l'administration (Jellyfin)

Décrire brièvement et renvoyer à la documentation Jellyfin :

- **Lecture** : Transcodage (accélération matérielle, qualité) · Reprise (seuils de « Continuer à regarder ») ·
  Streaming (débits) · **Vignettes de navigation** (« Images affichées sur la barre de progression quand on avance
  dans une vidéo. » ; chapitres créés à intervalle régulier quand une vidéo n'en a pas) · Appareils.
- **Utilisateurs** : comptes, mots de passe, accès aux médiathèques, contrôle parental.
- **Système** : Général (nom du serveur, langue, chemins) · Réseau (ports, accès distant) · Tâches planifiées ·
  Activité · Journaux · Sauvegardes.
- **Avancé** : Extensions · Clés API · **Personnalisation** (textes et styles de la page de connexion) ·
  **Compatibilité Kodi** (fichiers NFO) · TV en direct · Enregistrements.

---

## 10. Les applis

### 10.1 Prisme TV (Android TV)
- **Connexion** : l'appli trouve le serveur sur le réseau local ; sinon saisir l'adresse affichée par le menu Prisme du Mac.
- **Barre latérale** : catégories (réglées dans Catégories des applis), **Favoris**, **Recherche**, **Réglages**.
- **Accueil** : carrousel « À la une » (le film du jour, qui ne change qu'à minuit, puis les ajouts récents, 8 pages
  au plus), « Continuer à regarder », « À suivre », « Favoris », « Pour toi » (recommandations), ajouts récents.
- **Fiche film** : Lire / Reprendre, note Rotten Tomatoes, distribution, « Dans le même esprit » (ou films similaires).
- **Fiche série** : saisons (changement au focus), épisodes, enchaînement automatique des épisodes.
- **Appui long** sur une affiche : actions secondaires, dont **Ajouter aux favoris / Retirer des favoris**.
- **Sagas** : les films d'une même collection sont regroupés en une carte.
- **Réglages** (notamment) : regroupement des sagas, recommandations, enchaînement des épisodes, version de l'appli, déconnexion.

### 10.2 Prisme Mobile (Android)
- Onglets : **Accueil**, **Bibliothèque**, **Recherche**, **Réglages**.
- **Bibliothèque** : un bouton par catégorie cochée « Mobile », puis **Favoris** ; grille d'affiches avec un
  **index alphabétique** à droite dès 40 titres.
- **Fiche** : Lire / Reprendre / Au début, cœur des favoris, synopsis, **Distribution** (portraits, nom et rôle),
  saisons et épisodes, « Dans le même esprit » ou « Films similaires ».
- **Réglages** : Regrouper les sagas, Recommandations Prisme, Enchaîner les épisodes, Se déconnecter.

### 10.3 Favoris
Les favoris sont ceux du compte Jellyfin : partagés entre Prisme TV, Prisme Mobile et Prisme Web. Films et séries
seulement (pas les sagas regroupées par Prisme).

---

## 11. Dépannage

| Symptôme | Cause probable | Solution |
| --- | --- | --- |
| « Le plugin Prisme Métadonnées ne répond pas » | Plugin désactivé ou désinstallé. | Avancé > Extensions : le réactiver, puis redémarrer le serveur. Réinstaller Prisme s'il a été désinstallé. |
| Pas de rangée « Pour toi » sur la TV | Pas de clé Gemini, recommandations désactivées (serveur ou appli), ou historique vide. | Clés de services, puis Recommandations ; vérifier le réglage de l'appli. |
| Titre affiché en texte au lieu du logo | Logo manquant. | À corriger > Sans logo > Chercher ou Images. |
| Mauvais film reconnu | Homonyme ou nom de fichier ambigu. | Identification : choisir la bonne proposition, ou chercher un autre nom. |
| La page Identification demande une clé | Pas de clé TMDb. | Clés de services > TMDb. |
| Une catégorie n'apparaît pas sur la TV | Support « TV » décoché, ou catégorie vide. | Catégories des applis > Modifier. |
| Les applis ne voient pas les nouvelles catégories | Elles se mettent à jour à l'ouverture. | Fermer et rouvrir l'appli. |
| Genres anciens toujours visibles | Films ajoutés avant la 2.4.0. | Lancer « Uniformiser les genres et le public des films ». |

---

## 12. Glossaire

- **Fiche** : la page d'un film ou d'une série (métadonnées et images).
- **Saga** : collection de films (par ex. tous les « Toy Story ») affichée comme une seule carte.
- **Actualiser les métadonnées** : relire les informations d'une fiche depuis les sources (menu ⋮ d'une fiche).
- **Champ verrouillé** : champ qu'aucun outil automatique ne modifie (cadenas dans l'éditeur de métadonnées).
- **TMDb / OMDb / Gemini** : base de films et séries / notes IMDb et Rotten Tomatoes / IA de Google.
- **Classification** : âge conseillé (par ex. FR-12, PG-13).
