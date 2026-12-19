# Java vs C differential check (private, not part of the game)

Simplest: `./run.sh` (finds the C sources in `../../src`, or in the review
package's `private-comparison/c-original/src`; or pass the folder).

By hand, run from `TavlaStudioJava/crosscheck` on Linux/macOS or Git Bash (needs gcc and a JDK):

```bash
gcc -std=c11 -O2 -I../../src -o /tmp/crosscheck crosscheck.c ../../src/game.c ../../src/rules.c ../../src/computer.c
javac --release 17 -d /tmp/xcj ../src/*.java CrossCheck.java
java -cp /tmp/xcj CrossCheck eval positions-3000-seed7.txt > /tmp/java.out
/tmp/crosscheck positions-3000-seed7.txt > /tmp/c.out
diff /tmp/java.out /tmp/c.out && echo IDENTICAL
```

`java -cp /tmp/xcj CrossCheck dump 3000 7` regenerates the position file.
The C sources are only read and compiled; they are never modified.
