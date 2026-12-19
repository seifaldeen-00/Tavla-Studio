#!/usr/bin/env bash
# Robot-driven Swing UI test on a virtual X display (Linux; needs xvfb-run).
# Usage: scripts/ui-test.sh [WIDTHxHEIGHT]   (default 1280x720)
set -euo pipefail
here="$(cd "$(dirname "$0")/.." && pwd)"
size="${1:-1280x720}"
cls="$here/build/ui-$size"; settings="$(mktemp -d)"
rm -rf "$cls"; mkdir -p "$cls"
javac --release 17 -encoding UTF-8 -d "$cls" "$here"/src/*.java "$here"/tools/UiDriver.java "$here"/tools/UiSmokeTest.java
xvfb-run -a -s "-screen 0 ${size}x24" java -Dtavla.settings.dir="$settings" -cp "$cls" UiSmokeTest
