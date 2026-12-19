#!/usr/bin/env bash
# Builds the Windows release ZIP on Linux by reusing an existing jpackage
# Windows app-image (TavlaStudio.exe + runtime/) and replacing only the
# application JAR and version metadata.  jpackage cannot cross-build a
# Windows image from Linux; on Windows use Package.ps1 instead.
#
# Usage: scripts/repack-windows.sh <extracted-1.0.0-folder-containing-TavlaStudio/> [outdir]
set -euo pipefail
here="$(cd "$(dirname "$0")/.." && pwd)"
base="${1:?path to a folder that contains the TavlaStudio app-image}"
out="${2:-$here/release}"
version="$(tr -d '[:space:]' < "$here/VERSION")"
work="$here/build/package"
rm -rf "$work"
mkdir -p "$work/classes" "$work/image" "$out"

# 1. Compile only the game (no tests, fixtures or tools) for Java 17.
mapfile -t files < <(ls "$here"/src/*.java | grep -v -E '/(GameTests|V6Tests|Fixtures)\.java$')
javac --release 17 -encoding UTF-8 -d "$work/classes" "${files[@]}"
jar --create --file "$work/TavlaStudio.jar" --main-class TavlaStudio -C "$work/classes" .

# 2. Copy the base image and swap in the new JAR and version.
test -f "$base/TavlaStudio/TavlaStudio.exe" || { echo "No TavlaStudio/TavlaStudio.exe under $base" >&2; exit 1; }
test -d "$base/TavlaStudio/runtime" || { echo "No runtime/ under $base/TavlaStudio" >&2; exit 1; }
cp -a "$base/TavlaStudio" "$work/image/"
cp "$work/TavlaStudio.jar" "$work/image/TavlaStudio/app/TavlaStudio.jar"
sed -i -E "s/(jpackage\.app-version=)[0-9.]+/\1$version/" "$work/image/TavlaStudio/app/TavlaStudio.cfg"
sed -i -E "s#<app-version>[^<]*</app-version>#<app-version>$version</app-version>#" "$work/image/TavlaStudio/app/.jpackage.xml"
grep -q "app-version=$version" "$work/image/TavlaStudio/app/TavlaStudio.cfg"
grep -q "<app-version>$version</app-version>" "$work/image/TavlaStudio/app/.jpackage.xml"

# 3. Zip with forward-slash entry names (Compress-Archive on PS 5.1 writes backslashes).
zipname="TavlaStudio-Windows-$version.zip"
rm -f "$out/$zipname" "$out/$zipname.sha256"
(cd "$work/image" && find TavlaStudio -print | LC_ALL=C sort | zip -q -X -9 "$out/$zipname" -@)
hash="$(sha256sum "$out/$zipname" | cut -d' ' -f1)"
size="$(stat -c %s "$out/$zipname")"
printf '%s  %s\r\n' "$hash" "$zipname" > "$out/$zipname.sha256"
cat > "$out/release.json" <<JSON
{
  "version": "$version",
  "filename": "$zipname",
  "sizeBytes": $size,
  "sha256": "$hash",
  "checksumFile": "$zipname.sha256",
  "note": "Repacked on Linux from the jpackage 1.0.0 image (Java 17.0.21.1 runtime). Not yet launched on Windows."
}
JSON
echo "VERSION=$version"
echo "ZIP=$out/$zipname"
echo "SIZE=$size"
echo "SHA256=$hash"
