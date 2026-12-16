<h1>Prisme Web</h1>

Interface web de Jellyfin aux couleurs de l’application Android TV Prisme. Cette version est basée sur [Jellyfin Web v12.4](https://github.com/jellyfin/jellyfin-web/tree/v12.4) et cible Jellyfin Server 12.4.

- Accueil avec une mise en avant qui propose une reprise de lecture ou un ajout récent.
- Identité Prisme dans la navigation, la connexion, la recherche, les bibliothèques, les fiches et le lecteur.
- Logo, police Manrope et 18 pictogrammes provenant de l’application TV.
- Logos des titres avec texte de secours, sagas regroupées et chargement continu des bibliothèques.

### Compiler Prisme Web

Utiliser Node.js 24 et npm. Depuis le répertoire du dépôt :

```sh
npm ci
npm run build:check
npm test -- src/apps/modern/features/libraries/components/ItemsView.test.tsx \
  src/components/homesections/sections/prismeSpotlight.test.ts \
  src/utils/prismeSagas.test.ts src/utils/jellyfin-apiclient/prismeTitleLogo.test.ts src/utils/image.test.ts
JELLYFIN_VERSION=12.4.0 npm run build:production
```

### Installer sur macOS

Un paquet unique installe [Prisme.app](./macos-launcher/), autonome : serveur, interface, plugin et lanceur de la barre des menus. Aucune installation de Jellyfin n’est nécessaire, et une bibliothèque Jellyfin existante est reprise telle quelle.

Le code reprend la [licence de Jellyfin Web](./LICENSE). La police Manrope est fournie sous [SIL Open Font License](./src/assets/prisme/fonts/OFL-Manrope.txt).

---

<h2 align="center">Jellyfin Web</h2>
<h3 align="center">Part of the <a href="https://jellyfin.org">Jellyfin Project</a></h3>

---

<p align="center">
<img alt="Logo Banner" src="https://raw.githubusercontent.com/jellyfin/jellyfin-ux/master/branding/SVG/banner-logo-solid.svg?sanitize=true"/>
<br/>
<br/>
<a href="https://github.com/jellyfin/jellyfin-web">
<img alt="GPL 2.0 License" src="https://img.shields.io/github/license/jellyfin/jellyfin-web.svg"/>
</a>
<a href="https://github.com/jellyfin/jellyfin-web/releases">
<img alt="Current Release" src="https://img.shields.io/github/release/jellyfin/jellyfin-web.svg"/>
</a>
<a href="https://translate.jellyfin.org/projects/jellyfin/jellyfin-web/?utm_source=widget">
<img src="https://translate.jellyfin.org/widgets/jellyfin/-/jellyfin-web/svg-badge.svg" alt="Translation Status"/>
</a>
<br/>
<a href="https://opencollective.com/jellyfin">
<img alt="Donate" src="https://img.shields.io/opencollective/all/jellyfin.svg?label=backers"/>
</a>
<a href="https://features.jellyfin.org">
<img alt="Feature Requests" src="https://img.shields.io/badge/fider-vote%20on%20features-success.svg"/>
</a>
<a href="https://matrix.to/#/+jellyfin:matrix.org">
<img alt="Chat on Matrix" src="https://img.shields.io/matrix/jellyfin:matrix.org.svg?logo=matrix"/>
</a>
<a href="https://www.reddit.com/r/jellyfin">
<img alt="Join our Subreddit" src="https://img.shields.io/badge/reddit-r%2Fjellyfin-%23FF5700.svg"/>
</a>
</p>

Jellyfin Web is the frontend used for most of the clients available for end users, such as desktop browsers, Android, and iOS. We welcome all contributions and pull requests! If you have a larger feature in mind please open an issue so we can discuss the implementation before you start. Translations can be improved very easily from our <a href="https://translate.jellyfin.org/projects/jellyfin/jellyfin-web">Weblate</a> instance. Look through the following graphic to see if your native language could use some work!

<a href="https://translate.jellyfin.org/engage/jellyfin/?utm_source=widget">
<img src="https://translate.jellyfin.org/widgets/jellyfin/-/jellyfin-web/multi-auto.svg" alt="Detailed Translation Status"/>
</a>

## Build Process

### Dependencies

- [Node.js](https://nodejs.org/en/download)
- npm (included in Node.js)

### Getting Started

1. Clone or download this repository.

   ```sh
   git clone https://github.com/jellyfin/jellyfin-web.git
   cd jellyfin-web
   ```

2. Install build dependencies in the project directory.

   ```sh
   npm install
   ```

3. Run the web client with webpack for local development.

   ```sh
   npm start
   ```

4. Build the client with sourcemaps available.

   ```sh
   npm run build:development
   ```

Review the [Contributing Guide](./CONTRIBUTING.md) for more information on our process and tech stack.
