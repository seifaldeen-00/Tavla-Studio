#!/usr/bin/env bash
# Same seeded games on the JVM and in the browser build must give the same transcript.
# Usage: scripts/fixture-compare.sh [BASE_URL] [EVIDENCE_DIR]   (site must be served, e.g. on 127.0.0.1:8765)
set -euo pipefail
here="$(cd "$(dirname "$0")/.." && pwd)"
base="${1:-http://127.0.0.1:8765}"
tmp="$(mktemp -d)"
javac --release 17 -encoding UTF-8 -d "$tmp/c" "$here"/src/*.java
java -cp "$tmp/c" Fixtures > "$tmp/jvm.txt"
node "$here/web/tests/selftest.js" "$tmp/browser.txt" "$base"
if diff <(tr -d '\r' < "$tmp/jvm.txt" | sed -e '$a\') <(tr -d '\r' < "$tmp/browser.txt" | sed -e '$a\') > /dev/null; then
  echo "IDENTICAL: $(wc -l < "$tmp/jvm.txt") lines; $(tail -1 "$tmp/jvm.txt")"
  if [ -n "${2:-}" ]; then mkdir -p "$2"; cp "$tmp/jvm.txt" "$2/fixtures-desktop-jvm.txt"; cp "$tmp/browser.txt" "$2/fixtures-browser-chromium.txt"; fi
else
  echo "DIFFERENT"; diff "$tmp/jvm.txt" "$tmp/browser.txt" | head; exit 1
fi
