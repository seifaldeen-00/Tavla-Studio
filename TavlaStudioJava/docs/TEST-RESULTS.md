# Test results (version 1.1.0, 2026-12-18)

Environment: Linux container, OpenJDK 21.0.13 compiling with `--release 17`,
gcc 13.3.0, Xvfb virtual display, Playwright 1.63.0 with Chromium, Maven 3.9.11,
TeaVM 0.17.1, PowerShell 7.4.6 (for script checks only). No Windows machine
and no real phone were available. Logs are in `evidence/` and `evidence/logs/`.

| # | Suite | Command | Result | Evidence |
|---|---|---|---|---|
| 1 | Java rules, AI, geometry, match, 25 complete simulated games (incl. 3 with the person as Black) | `java -cp <classes> GameTests` | **1226 checks, 0 failures** | `evidence/gametests-core.log` |
| 2 | Same through `Test.ps1` (PowerShell 7 on Linux, fake `JDK17` folder) | `.\Test.ps1` | **1226 / 0** | `evidence/logs/test-ps1-pwsh-linux.log` |
| 3 | Original C engine's own tests (unchanged C sources) | `gcc … src/tests.c …` | **539 checks, 0 failures** | `evidence/logs/c-engine-tests.log` |
| 4 | Java vs C differential: legal turn sets + Medium choice + Hard choice on 3000 positions | `crosscheck/run.sh` | **identical (62,008 lines)**; the pre-V6 Java differed on 1556 (Medium) and 1438 (Hard) positions | `evidence/crosscheck-summary.txt`, `evidence/logs/crosscheck-run.log` |
| 5 | Robot GUI test of the real Swing window, 1280×720 | `scripts/ui-test.sh 1280x720` | **38 checks, 0 failures** (setup by mouse incl. playing Black, 3-1, undo, double-click, theme switch during animation, hint, resize, restart during the computer's turn, RGB Cancel/Apply/Reset, Learn to Play, 5 complete mouse-driven games: Easy, Medium, Hard, local, Medium as Black) | `evidence/logs/ui-1280x720.log` |
| 6 | Same at 1920×1080 | `scripts/ui-test.sh 1920x1080` | **38 / 0** | `evidence/logs/ui-1920x1080.log` |
| 7 | Browser (Chromium) end-to-end on the local site, redesigned play page | `node web/tests/browser-test.js http://127.0.0.1:8765 OUT 1` | **61 checks, 0 failures**: landing page, Play now primary, download card from `release.json`, fresh download 49,138,505 bytes with matching SHA-256, `.sha256` file, Copy checksum button enabled (clipboard content not read); main menu, menu bar (themes, larger text, keyboard), Settings page (RGB, Apply / Discard / Stay, Restore Defaults), Learn to Play, About Us, Continue Game, Restart question, refresh, playing Black, Settings deferred during the computer's turn; 3-1, undo, double-click, hint, keyboard keys; 5 complete games with the board kept inside the window, rematch; desktop 960x650 and 1920x1080 fit; iPhone 13 and Pixel 7 emulation (portrait, landscape, rotation) with board and turn buttons on the first screen in landscape, 200 % zoom approximation, no page errors | `evidence/logs/browser-tests.log`, `evidence/screenshots/web/` |
| 8 | Same seeded games on the JVM and in the browser build | `scripts/fixture-compare.sh` | **identical** (43 lines, checksum 2082129371) | `evidence/fixtures-desktop-jvm.txt`, `evidence/fixtures-browser-chromium.txt` |
| 9 | Real screenshots of the Swing game | `scripts/capture.sh … 1280x720` and `1920x1080` | 13 screenshots each. The review ZIP has only the 1280×720 set; the 1920×1080 set stays in the project folder (`evidence/screenshots/desktop/desktop-1920x1080-*.png`) | `evidence/screenshots/desktop/` |
| 10 | Windows ZIP contents | unzip + `diff -r` against the 1.0.0 image | only `app/TavlaStudio.jar`, `TavlaStudio.cfg`, `.jpackage.xml` differ; 433 entries, no backslashes; JAR is class version 61 (Java 17) without test classes; the JAR ran 8 s under Xvfb without errors | this file |
| 11 | PowerShell scripts | PowerShell 7.4.6 parser | `Run.ps1`, `Test.ps1`, `Package.ps1`, `scripts/Find-Jdk.ps1`, `web/build-site.ps1` parse without errors; `Package.ps1` ran through javac, jar and jpackage on Linux | this file |

## Not tested (see `MANUAL-TESTS.md`)

Launching on Windows, Windows PowerShell 5.1, display scaling, real phones,
Safari/Firefox, the browser's real zoom control, and any public deployment.

## Earlier runs kept for honesty

`evidence/logs/ui-1280x720-run1-partial.log` (first run: 2 failures and a
`waitForIdle` hang, see `KNOWN-ISSUES.md`) and
`evidence/logs/ui-1280x720-run2-before-colour-choice.log` (34 / 0 before the
White/Black choice was added).
