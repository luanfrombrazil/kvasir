#!/usr/bin/env bash
# Gera o Kvasir para Linux: target/dist/Kvasir-<versão>-x86_64.AppImage.
#
#   packaging/linux/empacotar.sh [versão]
#
# Sem versão, usa a do pom.xml. Precisa do JDK 25 (jpackage) e do Maven no PATH; o
# appimagetool é baixado para target/ se ainda não estiver lá. O Tectonic não vai dentro:
# o app usa o do sistema (PATH), que o usuário instala pelo gerenciador de pacotes.
set -euo pipefail

root="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$root"

version="${1:-$(mvn -q help:evaluate -Dexpression=project.version -DforceStdout)}"
version="${version%-SNAPSHOT}"
artifact="$(mvn -q help:evaluate -Dexpression=project.build.finalName -DforceStdout).jar"

mvn -q clean package -DskipTests
cp "target/$artifact" target/libs/

dist=target/dist
rm -rf "$dist"
jpackage @packaging/jpackage.args \
    --type app-image \
    --app-version "$version" \
    --input target/libs \
    --main-jar "$artifact" \
    --icon packaging/icon/kvasir.png \
    --dest "$dist"

appdir="$dist/Kvasir"
cache=target/downloads
mkdir -p "$cache"

cp packaging/linux/AppRun "$appdir/AppRun"
chmod +x "$appdir/AppRun"
cp packaging/linux/kvasir.desktop "$appdir/kvasir.desktop"
cp packaging/icon/kvasir.png "$appdir/kvasir.png"
ln -sf kvasir.png "$appdir/.DirIcon"

tool="$cache/appimagetool-x86_64.AppImage"
if [ ! -x "$tool" ]; then
    curl -fsSL -o "$tool" https://github.com/AppImage/appimagetool/releases/download/continuous/appimagetool-x86_64.AppImage
    chmod +x "$tool"
fi
# Sem FUSE (nos runners do GitHub, em contêineres) o appimagetool roda extraído.
APPIMAGE_EXTRACT_AND_RUN=1 ARCH=x86_64 "$tool" --no-appstream "$appdir" "$dist/Kvasir-$version-x86_64.AppImage"
echo "AppImage: $dist/Kvasir-$version-x86_64.AppImage"
