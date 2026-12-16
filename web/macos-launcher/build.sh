#!/bin/zsh
# Construit Prisme.app, autonome : serveur Jellyfin, interface Prisme, plugin et lanceur.
set -euo pipefail

root=$(cd -- "$(dirname -- "$0")" && pwd)
if [[ $# -ne 1 ]]; then
    print -u2 "Usage : ./macos-launcher/build.sh DOSSIER_DE_SORTIE"
    print -u2 "Variables : JELLYFIN_APP ou PRISME_FROM, PRISME_WEB, PRISME_PLUGIN"
    exit 2
fi
jellyfin=${JELLYFIN_APP:-/Applications/Jellyfin.app}
web=${PRISME_WEB:-$root/../dist}
plugin=${PRISME_PLUGIN:?Indiquer le chemin de Jellyfin.Plugin.PrismeMetadata.dll}
expected=12.4

# Le serveur embarqué doit être la version officielle, intacte, celle que l'interface attend.
# PRISME_FROM : un Prisme.app déjà construit fournit le même serveur quand Jellyfin.app n'est plus installé.
if [[ -n ${PRISME_FROM:-} ]]; then
    server="$PRISME_FROM/Contents/Resources/Server"
    ffmpeg_licence="$PRISME_FROM/Contents/Resources/Licences/ffmpeg.txt"
    /usr/bin/codesign --verify --strict "$server/jellyfin"
    # Équipe de signature de Jellyfin : le binaire doit venir du serveur officiel.
    # Sortie lue en entier : avec pipefail, « grep -q » coupe le tube et fait échouer la vérification au hasard.
    signature=$(/usr/bin/codesign -dv "$server/jellyfin" 2>&1)
    [[ $'\n'$signature$'\n' == *$'\n'TeamIdentifier=6YC6EAV7ES$'\n'* ]] \
        || { print -u2 "Le serveur de $PRISME_FROM n'est pas signé par Jellyfin."; exit 1; }
else
    /usr/bin/codesign --verify --strict --deep "$jellyfin"
    version=$(/usr/bin/defaults read "$jellyfin/Contents/Info" CFBundleShortVersionString)
    [[ $version == $expected ]] || { print -u2 "Jellyfin $expected attendu, $version trouvé."; exit 1; }
    server="$jellyfin/Contents/MacOS"
    ffmpeg_licence="$jellyfin/Contents/Resources/ffmpeg LICENSE.txt"
fi
grep -q 'assets/prisme/logo.svg' "$web/index.html" || { print -u2 "Compiler d'abord l'interface Prisme."; exit 1; }
[[ -r $plugin ]] || { print -u2 "Plugin introuvable : $plugin"; exit 1; }

mkdir -p -- "$1"
out=$(cd -- "$1" && pwd)
temp=$(mktemp -d "$out/.prisme-build.XXXXXX")
trap 'rm -rf -- "$temp"' EXIT
app="$temp/Prisme.app"
resources="$app/Contents/Resources"
mkdir -p -- "$resources/Licences" "$resources/Plugin" "$app/Contents/MacOS" "$temp/cache"
cp -- "$root/Info.plist" "$app/Contents/Info.plist"

# Les binaires gardent la signature de Jellyfin ; seul son propre lanceur est écarté.
/usr/bin/ditto --noextattr --noqtn "$server" "$resources/Server"
rm -f -- "$resources/Server/Jellyfin Server"
/usr/bin/ditto --noextattr --noqtn "$web" "$resources/Web"
cp -p -- "$plugin" "$resources/Plugin/"
cp -- "$root/../LICENSE" "$resources/Licences/Jellyfin-GPL.txt"
cp -- "$ffmpeg_licence" "$resources/Licences/ffmpeg.txt"
cp -- "$root/SOURCES.txt" "$resources/Licences/"
# Installée par root, l'application doit rester lisible et exécutable par chaque compte.
chmod -R a+rX "$resources"
chmod a+x "$resources/Server/jellyfin" "$resources/Server/ffmpeg" "$resources/Server/ffprobe"

# Le serveur officiel embarqué n'existe ici que pour Apple Silicon.
xcrun swiftc -O -swift-version 5 -target arm64-apple-macos12.0 \
    -module-cache-path "$temp/cache" "$root/Sources/Server.swift" "$root/Sources/Launcher.swift" \
    -o "$app/Contents/MacOS/Prisme"
xcrun swift -module-cache-path "$temp/cache" "$root/MakeIcons.swift" \
    "$root/../src/assets/prisme/logo.svg" "$resources" "$temp/Prisme.iconset" "$root/MenuMark.svg"
xcrun iconutil --convert icns --output "$resources/Prisme.icns" "$temp/Prisme.iconset"
/usr/bin/codesign --force --sign - "$app"
/usr/bin/codesign --verify --strict "$app"
/usr/bin/codesign --verify --strict "$resources/Server/jellyfin"
rm -rf -- "$out/Prisme.app"
/usr/bin/ditto "$app" "$out/Prisme.app"
