# Administration Prisme : arborescence

Arborescence validée le 15 décembre 2026. Les adresses existantes ne changent pas : seul le menu les range autrement.
Toutes les pages de l'arborescence existent.

```text
PRISME · Administration
│
├── État du serveur                 /dashboard           cartes : médiathèque (analyse, complétion), lectures, à corriger, clés, disque
│
├── Médiathèque
│   ├── Bibliothèques               /dashboard/libraries
│   ├── À corriger                  /dashboard/prisme/review         sans logo · sans affiche · sans fond (saga : pas de logo exigé)
│   ├── Éditeur de métadonnées      /metadata
│   ├── Langue des métadonnées      /dashboard/libraries/metadata   (langue et pays uniquement)
│   └── Présentation                /dashboard/libraries/display    (épisodes spéciaux, vue par dossiers, contenu externe)
│
├── Prisme
│   ├── Clés de services            /dashboard/prisme                TMDb · Gemini · OMDb, « Tester », état seulement
│   ├── Catégories des applis       /dashboard/prisme/categories     menu TV · Mobile · Web : picto, médiathèques, ordre
│   ├── Recommandations             /dashboard/prisme/recommendations  activer · vider le cache
│   ├── Sagas et ajouts récents     /dashboard/prisme/sagas          regroupements en collections, date d'ajout
│   └── Métadonnées automatiques    page du plugin (complétion des fiches, épisodes)
│
├── Lecture
│   ├── Transcodage                 /dashboard/playback/transcoding
│   ├── Reprise                     /dashboard/playback/resume
│   ├── Diffusion                   /dashboard/playback/streaming
│   ├── Vignettes de navigation     /dashboard/playback/trickplay   (Trickplay + images de chapitres)
│   └── Appareils                   /dashboard/devices
│
├── Utilisateurs                    /dashboard/users
│
├── Système
│   ├── Général                     /dashboard/settings
│   ├── Réseau                      /dashboard/networking
│   ├── Tâches planifiées           /dashboard/tasks
│   ├── Activité                    /dashboard/activity
│   ├── Journaux                    /dashboard/logs
│   └── Sauvegardes                 /dashboard/backups
│
└── Avancé (replié sauf si la page ouverte s'y trouve)
    ├── Extensions                  /dashboard/plugins (+ dépôts, pages des autres extensions)
    ├── Clés API                    /dashboard/keys
    ├── Personnalisation            /dashboard/branding
    ├── Compatibilité Kodi          /dashboard/libraries/nfo
    └── TV en direct · Enregistrements   /dashboard/livetv · /dashboard/livetv/recordings

Assistant de premier démarrage
  Langue → Compte → Bibliothèques → Langue des métadonnées → Services facultatifs → Accès distant → Terminé
                                                             TMDb · Gemini · OMDb, « Tester », « Plus tard »
                                                             (apps/wizard/controllers/services, sautée sans le plugin)
```

## Règles

- L'ancienne page « Métadonnées » est coupée en deux : chaque page n'écrit que ses propres champs de la configuration
  du serveur, pour qu'enregistrer l'une n'efface jamais l'autre.
- Les clés de services restent sur le serveur, dans la configuration du plugin. Routes du plugin `Prisme/Admin/*`
  (administrateurs seulement) : l'interface envoie une clé pour l'essayer ou l'enregistrer, et ne reçoit que leur état.
  La page générique du plugin lit encore toute sa configuration, clés comprises : réservée aux administrateurs.
- Les routes `Prisme/Admin/*` suivent la règle des routes /Startup de Jellyfin : ouvertes tant que l'assistant
  n'est pas terminé, réservées aux administrateurs ensuite.
- « Présentation » et « Sagas et ajouts récents » se partagent l'ancienne page « Affichage » selon la même règle.
- L'éditeur de métadonnées s'affiche sans le menu (il a déjà son arbre de la médiathèque à gauche) ; la flèche ramène à l'admin.
- « État du serveur » : cinq cartes Prisme (`components/widgets/PrismeStatusWidget.tsx`) au-dessus des widgets
  Jellyfin. Le disque affiché est le plus plein (données du serveur ou dossier d'une bibliothèque) ; rouge sous 10 %.
- « À corriger » relit la médiathèque à chaque visite. « Chercher » demande au serveur les images manquantes
  seulement ; « Images » ouvre l'éditeur. Tri dans `features/prisme/review.ts` (testé).
- Menu : `apps/dashboard/components/drawer/AppDrawer.tsx`, style `.prismeNav` dans `styles/prisme.scss`.
- « Catégories des applis » : une seule liste ordonnée (glisser-déposer ou flèches) pour les trois applis, chaque
  catégorie masquable par support. Route du plugin `Prisme/Categories` : lecture pour tout compte connecté, écriture
  et retour au départ (`DELETE`) pour les administrateurs. Tant que rien n'est enregistré, le plugin calcule
  Films / Séries / Jeunesse avec les mêmes règles que l'appli TV (`DefaultCategories`). Pictos : `CATEGORY_ICONS`
  dans `lib/prisme/categories.ts`, repris en Kotlin dans `ui/theme/PrismeCategoryIcons.kt` (appli TV).
- Barre latérale du Web : les catégories remplacent la liste brute des médiathèques. Une catégorie d'une seule
  médiathèque du bon type ouvre la page Jellyfin habituelle, sinon `prisme-category?id=` (grille commune).
  Une médiathèque absente de toutes les catégories (musique, photos…) n'apparaît plus ; sans plugin, liste d'origine.
