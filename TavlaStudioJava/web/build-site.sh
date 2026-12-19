#!/usr/bin/env bash
# Builds the deployable static site into web/target/site.
# Requires a JDK 17+ and Maven (only for this web module).
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
cd "$here"
mvn -B -q package
cp -R site/. target/site/
# Publish the Windows download only when a complete, verified release exists.
rel="$here/../release"
rm -rf target/site/downloads
name=""
if [ -f "$rel/release.json" ]; then
  name="$(python3 -c 'import json,sys;print(json.load(open(sys.argv[1]))["filename"])' "$rel/release.json")"
fi
if [ -n "$name" ] && [ -f "$rel/$name" ]; then
  want="$(python3 -c 'import json,sys;print(json.load(open(sys.argv[1]))["sha256"])' "$rel/release.json")"
  got="$(sha256sum "$rel/$name" | cut -d' ' -f1)"
  if [ "$want" != "$got" ]; then echo "Checksum mismatch for $name; download left disabled" >&2; exit 1; fi
  mkdir -p target/site/downloads
  cp "$rel/release.json" "$rel/$name" "$rel/$name.sha256" target/site/downloads/
  echo "Download published: $name ($got)"
else
  echo "No complete release in ../release (release.json + ZIP): Windows download stays disabled"
fi
echo "Site ready: $here/target/site"
