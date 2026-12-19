#!/usr/bin/env bash
# Differential check: Java engine vs the original C engine on 3000 positions.
# Usage: crosscheck/run.sh [C_SOURCE_DIR]   (needs gcc and a JDK 17+)
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
csrc="${1:-}"
if [ -z "$csrc" ]; then
  for c in "$here/../../src" "$here/../../private-comparison/c-original/src"; do
    [ -f "$c/rules.c" ] && csrc="$c" && break
  done
fi
[ -n "$csrc" ] && [ -f "$csrc/rules.c" ] || { echo "Original C sources not found; pass their folder" >&2; exit 2; }
tmp="$(mktemp -d)"
gcc -std=c11 -O2 -o "$tmp/crosscheck" "$here/crosscheck.c" "$csrc/game.c" "$csrc/rules.c" "$csrc/computer.c" -I"$csrc"
javac --release 17 -encoding UTF-8 -d "$tmp/j" "$here"/../src/*.java "$here/CrossCheck.java"
java -cp "$tmp/j" CrossCheck eval "$here/positions-3000-seed7.txt" > "$tmp/java.out"
"$tmp/crosscheck" "$here/positions-3000-seed7.txt" > "$tmp/c.out"
lines=$(wc -l < "$tmp/c.out")
if diff -q "$tmp/java.out" "$tmp/c.out" > /dev/null; then echo "IDENTICAL: $lines lines (Java == C)"; else echo "DIFFERENT"; diff "$tmp/java.out" "$tmp/c.out" | head; exit 1; fi
