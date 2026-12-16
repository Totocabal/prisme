#!/bin/zsh
# Produit l'unique paquet Prisme : une seule application, sans script d'installation.
set -euo pipefail

root=$(cd -- "$(dirname -- "$0")" && pwd)
if [[ $# -ne 1 ]]; then
    print -u2 "Usage : PRISME_PLUGIN=… ./macos-launcher/package.sh DOSSIER_DE_SORTIE"
    exit 2
fi
mkdir -p -- "$1"
out=$(cd -- "$1" && pwd)
temp=$(mktemp -d "${TMPDIR:-/tmp}/prisme-pkg.XXXXXX")
trap 'rm -rf -- "$temp"' EXIT
version=$(/usr/bin/defaults read "$root/Info" CFBundleShortVersionString)
package="$out/Prisme-$version.pkg"

mkdir "$temp/racine"
"$root/build.sh" "$temp/racine"
pkgbuild --analyze --root "$temp/racine" "$temp/composants.plist" >/dev/null
# Sans cela, macOS mettrait à jour une ancienne copie trouvée ailleurs au lieu d'installer dans /Applications.
/usr/bin/plutil -replace 0.BundleIsRelocatable -bool NO "$temp/composants.plist"
pkgbuild --root "$temp/racine" --component-plist "$temp/composants.plist" \
    --identifier fr.thomas.prisme --version "$version" --install-location /Applications \
    --ownership recommended "$temp/application.pkg"

cat > "$temp/distribution.xml" <<XML
<?xml version="1.0" encoding="utf-8"?>
<installer-gui-script minSpecVersion="2">
    <title>Prisme</title>
    <options customize="never" require-scripts="false" hostArchitectures="arm64"/>
    <volume-check><allowed-os-versions><os-version min="12.0"/></allowed-os-versions></volume-check>
    <choices-outline><line choice="prisme"/></choices-outline>
    <choice id="prisme" title="Prisme"><pkg-ref id="fr.thomas.prisme"/></choice>
    <pkg-ref id="fr.thomas.prisme" version="$version">application.pkg</pkg-ref>
</installer-gui-script>
XML
rm -f -- "$package"
productbuild --distribution "$temp/distribution.xml" --package-path "$temp" "$package"

# Contrôle : le contenu déployé est identique à l'application construite, et toujours signé.
pkgutil --expand-full "$package" "$temp/controle"
payload="$temp/controle/application.pkg/Payload"
diff -r "$temp/racine/Prisme.app" "$payload/Prisme.app"
/usr/bin/codesign --verify --strict "$payload/Prisme.app"
/usr/bin/codesign --verify --strict "$payload/Prisme.app/Contents/Resources/Server/jellyfin"
[[ ! -e "$temp/controle/application.pkg/Scripts" ]]
print "$package"
