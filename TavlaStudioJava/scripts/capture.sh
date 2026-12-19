#!/usr/bin/env bash
# Real screenshots of the Swing game on a virtual X display.
# Usage: scripts/capture.sh OUTDIR [WIDTHxHEIGHT] [prefix]
set -euo pipefail
here="$(cd "$(dirname "$0")/.." && pwd)"
out="${1:?output directory}"; size="${2:-1280x720}"; prefix="${3:-desktop-$size-}"
cls="$here/build/capture-$size"; settings="$(mktemp -d)"
rm -rf "$cls"; mkdir -p "$cls" "$out"
javac --release 17 -encoding UTF-8 -d "$cls" "$here"/src/*.java "$here"/tools/UiDriver.java "$here"/tools/DesktopCapture.java
xvfb-run -a -s "-screen 0 ${size}x24" java -Dtavla.settings.dir="$settings" -cp "$cls" DesktopCapture "$out" "$prefix"
