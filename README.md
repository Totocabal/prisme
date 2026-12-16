# Prisme

Prisme réunit deux clients Jellyfin pour Android, l’interface Prisme Web, un lanceur macOS avec serveur intégré et un plugin de métadonnées.

[Installation et téléchargements](https://cabalgames.fr/prisme/) · [Wiki d’utilisation](https://cabalgames.fr/prisme/wiki.html) · [Versions et sommes de contrôle](https://github.com/Totocabal/prisme/releases)

| Dossier | Contenu |
| --- | --- |
| [android](android) | Applications Kotlin/Compose pour Android TV et Android mobile |
| [web](web) | Interface dérivée de Jellyfin Web et [lanceur macOS](web/macos-launcher) |
| [plugin](plugin) | Plugin Prisme Métadonnées pour Jellyfin |
| [site](site) | Mini-site statique Cabal Games |

## Compiler

**Android.** Installez le SDK Android 35 et utilisez JDK 17 ou 21. Configurez `ANDROID_HOME` ou créez `android/local.properties` avec `sdk.dir`.

```sh
cd android
./gradlew :app:assembleRelease :mobile:assembleRelease :app:testDebugUnitTest
```

**Web et macOS.** Dans `web/`, installez les dépendances décrites par le fichier de verrouillage avec `npm ci`, puis compilez l’interface avec `JELLYFIN_VERSION=12.4.0 npm run build:production`. Sur un Mac Apple Silicon, le [guide macOS](web/macos-launcher/README.md) décrit les sources et la construction du PKG.

**Plugin.** Depuis la racine du dépôt, avec le SDK .NET 10 :

```sh
dotnet publish plugin/Jellyfin.Plugin.PrismeMetadata/Jellyfin.Plugin.PrismeMetadata.csproj -c Release
```

Le mini-site ne nécessite aucune compilation. Il peut être prévisualisé avec `python3 -m http.server --directory site 8080`.

Le [Markdown du wiki](wiki/Prisme-source-du-wiki.md) sert de référence aux pages statiques. Installe `markdown-it-py==4.0.0` dans un environnement Python, puis lance `python3 wiki/generer.py` pour les régénérer.

## Distribution et licences

Les APK de cette version utilisent la signature Android de développement configurée par le projet. Le paquet macOS est destiné aux Mac Apple Silicon et utilise une signature ad hoc.

Les licences et notices existantes accompagnent les composants concernés. Prisme Web est dérivé de Jellyfin Web sous [GPL v2](web/LICENSE). Le paquet Mac indique les [sources de Jellyfin et FFmpeg](web/macos-launcher/SOURCES.txt).
