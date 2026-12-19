# Tavla Studio — Java Swing edition (version 1.1.0)

Backgammon (Tavla) for two players on one computer or against three computer
levels. This folder is the Java migration of the original C/raylib game in
`../src` (left unchanged). The same Java rule and AI classes run:

- in the **Windows desktop game** (Java Swing, packaged with jpackage), and
- in the **browser** (compiled to JavaScript with TeaVM, see `web/`).

Royal Walnut (brown and white) is the default of the five board themes.

## Quick start

Requirements: a JDK 17 or newer (the course uses Java 17). Plain `javac`,
default package, no build tool for the desktop game.

Windows (PowerShell, from this folder; paths with spaces are fine):

```powershell
.\Test.ps1      # compile everything and run the automated tests
.\Run.ps1       # compile the game and start it
.\Package.ps1   # jpackage app-image -> release\TavlaStudio-Windows-<VERSION>.zip (+ .sha256, release.json)
```

The scripts look for a JDK in `JDK17`, then `JAVA_HOME`, then `javac` on
`PATH`, then the usual install folders.

Linux/macOS/Git Bash:

```bash
mkdir -p build/run && javac --release 17 -encoding UTF-8 -d build/run src/*.java
java -cp build/run GameTests      # 1226 checks, 0 failures
java -cp build/run TavlaStudio    # start the game
```

Extra scripts (Linux, need `xvfb-run` for the GUI ones):

| Script | What it does |
|---|---|
| `scripts/ui-test.sh [1280x720]` | Robot-driven Swing test: clicks real buttons and board points, plays full games |
| `scripts/capture.sh OUTDIR [size]` | Real screenshots of the running Swing game |
| `scripts/repack-windows.sh BASE` | Builds the Windows ZIP on Linux by reusing an existing jpackage Windows image (see "Windows release") |
| `crosscheck/run.sh` | Differential test of the Java engine against the original C engine |
| `web/build-site.sh` / `web/build-site.ps1` | Builds the website (Maven + TeaVM, only inside `web/`) |

## Playing

1. Enter names, choose *Local two-player* or *Play against the computer
   (Black)* and a difficulty, and press **Start game**. *Classroom demo* makes
   only the first roll a fixed 3-1 for White.
2. **Roll**. Movable checkers are ringed; click one, then click a glowing
   destination (or the tray to bear off). Click the selected checker again to
   clear the selection; a checker on the bar must enter first.
3. **Undo** takes back moves of this turn; **Confirm** ends the turn. **Hint**
   shows the move the Medium computer would make.
4. The computer rolls, moves (animated) and confirms by itself.
5. A single win scores 1, a gammon 2, a backgammon 3. The result dialog offers
   Rematch, Main Menu or Close.

Menus: *Game* (New Game, Restart, Exit), *Appearance* (Appearance Settings, five
themes, Custom Highlight (RGB), Theme Previews, Larger Text), *Options* (Gameplay
Settings, Hint markers, Animation), *Help* (Learn to Play, About Us). The
**Settings** page (also the Settings button beside the board) has four tabs,
Appearance, Highlights, Gameplay and Display, with Apply, Cancel and Restore
Defaults; leaving it with unapplied changes asks first. Settings are saved in
`%APPDATA%\TavlaStudio\settings.properties` (Windows) or `~/.tavlastudio/`.

## Source layout

| Folder | Contents |
|---|---|
| `src/` | The game (default package). Rules: `GameState`, `GameRules`, `Move`, `Turn`. AI: `ComputerStrategy` with `EasyComputer`, `MediumComputer`/`StrategicComputer`, `HardComputer`. UI-independent match: `TavlaMatch`, `BoardGeometry`, `ThemePalette`, `DiceSource`, `RandomDice`. Swing: `TavlaStudio`, `GameFrame`, `BoardPanel`, `Theme`, `Settings`, and the interface pieces `Ui` (palette, buttons, dialogs), `MainMenuPanel`, `SettingsPage`, `InfoPages` (Learn to Play, About), `PlayerCard`, `DiceView`, `StatusStrip`, `BoardPreview`. Tests: `GameTests`, `V6Tests`, `Fixtures`. |
| `tools/` | `UiDriver`, `UiSmokeTest`, `DesktopCapture` (GUI test and screenshot tools; not shipped) |
| `web/` | TeaVM browser build: `pom.xml`, `src/main/java/WebMain.java`, the site in `site/`, Playwright test in `tests/` |
| `crosscheck/` | Java-vs-C differential test |
| `docs/` | Course map, class diagram, demo plans, professor Q&A, known issues, migration summary, test results, manual tests, publishing |
| `evidence/` | Logs and real screenshots from the test runs |

More: `docs/COURSE-MAP.md` explains where each Java course topic appears.

## Release files (`release/`)

| File | What it is |
|---|---|
| `TavlaStudio-Windows-1.1.0.zip` (+ `.sha256`, `release.json`) | Offline Windows game |
| `TavlaStudio-Web-1.1.0.zip` (+ `.sha256`) | Static website, ready to host (not deployed) |
| `TavlaStudio-Review-1.1.0.zip` (+ `.sha256`) | Private review package: sources, docs, tests and evidence |

## Windows release

`release/TavlaStudio-Windows-1.1.0.zip` contains `TavlaStudio/TavlaStudio.exe`,
`app/` and a bundled Java 17 `runtime/`, so no Java installation is needed.
Extract the whole ZIP to a folder (do not run it from inside the ZIP), then
start `TavlaStudio\TavlaStudio.exe`. Check the download first:

```powershell
Get-FileHash .\TavlaStudio-Windows-1.1.0.zip -Algorithm SHA256
```

and compare it with `TavlaStudio-Windows-1.1.0.zip.sha256`.

**Status:** this 1.1.0 ZIP was produced on Linux by `scripts/repack-windows.sh`,
which takes the user's own jpackage 1.0.0 Windows image (launcher and Microsoft
OpenJDK 17.0.21.1 runtime, byte-for-byte unchanged) and replaces only the
application JAR and the version metadata. It has **not yet been launched on
Windows**. The `.exe` file properties still say 1.0.0 because the launcher is
reused. Running `Package.ps1` on Windows produces a clean jpackage build with a
smaller runtime; see `docs/MANUAL-TESTS.md`.
