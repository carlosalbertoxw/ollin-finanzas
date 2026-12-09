#!/usr/bin/env bash
# Regenera gradle/verification-metadata.xml despues de cambiar dependencias.
#
# Uso, en Git Bash o Linux, sobre la rama del PR de Dependabot o la propia:
#
#   gh pr checkout <numero>
#   bash scripts/actualiza-huellas.sh
#   git diff gradle/verification-metadata.xml   # solo las versiones del cambio
#   git commit -am "Verifica las dependencias de <lo que suba>" && git push
#
# Hace las dos cosas que a mano se olvidan (docs/desarrollo.md, "Dependencias
# verificadas"):
#
#  1. Corre las tareas de todos los flujos con --refresh-dependencies. Sin eso,
#     Gradle sirve de la cache local los POM padre y los BOM sin apuntarlos, y
#     el runner, que empieza con la cache vacia, falla.
#  2. Agrega el aapt2 de Linux de cada version de AGP que no lo tenga. Gradle
#     solo apunta el del sistema donde corre, y los runners son Linux. Antes de
#     apuntar su SHA-256 comprueba el SHA-1 contra el .sha1 que publica Google.
#
# No hace commit: el diff es la revision, y la decide quien lo corre. Con el
# commit empujado y el CI en verde, el auto-merge de .github/workflows/
# dependabot.yml fusiona los parches y las menores.
set -euo pipefail

cd "$(dirname "$0")/.."
META=gradle/verification-metadata.xml

./gradlew --write-verification-metadata sha256 --refresh-dependencies --no-configuration-cache \
  spotlessCheck licenseeAndroidRelease testDebugUnitTest koverHtmlReportDebug koverXmlReportDebug lintDebug \
  assembleDebug assembleDebugAndroidTest assembleRelease bundleRelease :app:cyclonedxDirectBom :app:dependencies

ORIGEN="Google Maven; SHA-1 comprobado contra el .sha1 publicado. Lo usan los runners de Linux"
temporal=$(mktemp -d)
trap 'rm -rf "$temporal"' EXIT

versiones=$(sed -n 's/.*<component group="com.android.tools.build" name="aapt2" version="\([^"]*\)">.*/\1/p' "$META")
for version in $versiones; do
  jar="aapt2-$version-linux.jar"
  if grep -q "<artifact name=\"$jar\">" "$META"; then
    continue
  fi
  base="https://dl.google.com/dl/android/maven2/com/android/tools/build/aapt2/$version"
  curl -fsSL -o "$temporal/$jar" "$base/$jar"
  publicado=$(curl -fsSL "$base/$jar.sha1" | tr -d '[:space:]')
  calculado=$(sha1sum "$temporal/$jar" | cut -d' ' -f1)
  if [ "$publicado" != "$calculado" ]; then
    echo "El SHA-1 de $jar no coincide con el publicado ($calculado frente a $publicado)." >&2
    exit 1
  fi
  sha256=$(sha256sum "$temporal/$jar" | cut -d' ' -f1)
  # Va justo debajo de su <component>: Gradle ordena los artefactos por nombre,
  # y "-linux.jar" queda antes que "-windows.jar" y que el ".pom".
  awk -v marca="name=\"aapt2\" version=\"$version\">" -v jar="$jar" -v sha="$sha256" -v origen="$ORIGEN" '
    { print }
    index($0, marca) {
      fin = (substr($0, length($0)) == "\r") ? "\r" : ""
      print "         <artifact name=\"" jar "\">" fin
      print "            <sha256 value=\"" sha "\" origin=\"" origen "\"/>" fin
      print "         </artifact>" fin
    }' "$META" > "$temporal/metadata.xml"
  cat "$temporal/metadata.xml" > "$META"
  echo "Agregado $jar"
done

git diff --stat -- "$META"
