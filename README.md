# Tavla Studio

An offline C11/raylib desktop backgammon simulator for Windows.

## Build

This project is configured for:

- GCC from WinLibs
- raylib 5.5
- Windows 10 or 11

The default paths in `Makefile` are:

- `C:\WinLibs\mingw64\bin\gcc.exe`
- `C:\raylib\raylib-5.5_win64_mingw-w64`

Override either path on the make command if your installation differs:

```powershell
mingw32-make GCC=C:/path/to/gcc.exe RAYLIB=C:/path/to/raylib clean all test
```

Or, with the defaults:

```powershell
mingw32-make clean all test
.\tavla.exe
```

The `all` target copies `raylib.dll` beside the executable so Windows can load
the graphics library at startup.

## Tests

Run:

```powershell
mingw32-make test
```

The engine tests cover opening stacks, the 15-checker invariant,
167-pip opening counts, complete legal turn sequences, compulsory maximum
moves, the higher-die rule, blocked passes, bar entry, hits, bearing off,
Easy, Medium, and risk-aware Hard AI decisions, point hit testing, and
scaled-window coordinate conversion.

## Web build (WebAssembly)

The browser version uses the same C11 rules, game state, themes, and AI as the
Windows application. It needs Emscripten 3.1.64, raylib 5.5 sources, and the
WinLibs `mingw32-make` executable. The default paths are under
`%LOCALAPPDATA%\TavlaStudio` for the two SDK/source trees and
`C:\WinLibs\mingw64\bin\mingw32-make.exe` for make.

Clone the raylib 5.5 source tree once:

```powershell
git clone --branch 5.5 --depth 1 https://github.com/raysan5/raylib.git "$env:LOCALAPPDATA\TavlaStudio\raylib-5.5"
```

Build and run the C engine tests under WebAssembly, then build the playable
site:

```powershell
mingw32-make web-test
mingw32-make web
```

The static site is written to `dist\web`. Serve that directory over HTTP (the
WebAssembly binary will not load from a `file://` URL):

```powershell
py -3 -m http.server 8000 --directory dist\web
```

Open `http://localhost:8000/`. If your SDK paths differ, pass
`EMSDK_PATH=...`, `RAYLIB_SOURCE=...`, `MINGW_MAKE=...`, or `WEB_OUTPUT=...`
to `mingw32-make web`.

The web build copies raylib into the ignored `build\web` directory, builds a
separate WebGL library there, and applies a narrow build-only guard for raylib
5.5's optional WebGL normal attribute. This avoids invalid WebGL attribute
calls without changing the existing Windows raylib library or game rules.
The browser theme selector and the in-game settings share a `localStorage`
preference; native Windows settings use
`%APPDATA%\Tavla Studio\settings.dat`. Existing working-directory settings are
migrated on first launch.

## Portable Windows package

The version in `VERSION` is included in a portable ZIP with the executable,
the required `raylib.dll`, setup notes, and the raylib license:

```powershell
mingw32-make package-desktop
```

The package, SHA-256 checksum file, and release manifest are written to
`dist\release`. `mingw32-make web` builds that package first and copies it into
`dist\web\downloads`, so the website download link points to a real file. This
is a private presentation build; the Tavla Studio project license must be
decided before public redistribution.

## Current scope

The current increment includes reliable board input, legal move selection,
turn setup, five palettes, and Human-vs-AI games with Easy random, Medium
heuristic, and Hard risk-aware opponents. Human move options include combining
dice for one checker when each intermediate landing point is legal. AI moves
pause between checker steps and report the move and die used. Interactive
lessons, challenges, deeper search, match scoring, saves, statistics, replay,
probability analysis, audio, and full animation remain future work.

## Architecture and implementation notes

- `src/game.c` owns the game state and invariants; `src/rules.c` validates and
  generates legal moves and complete turns. A move remains legal only when all
  intermediate dice steps satisfy the rules.
- `src/computer.c` evaluates those legal complete turns. Easy selects a legal
  turn at random; Medium uses a weighted position heuristic; Hard adds an
  estimate of blot exposure across the 36 ordered dice rolls. Hard is
  risk-aware, not a deep-search or perfect-play engine.
- `src/main.c` keeps one frame update/draw function. Windows runs it in the
  native window loop and performs normal cleanup; WebAssembly registers it as
  an Emscripten browser callback so the browser can keep processing input and
  rendering.
- The browser controls only call a small C bridge for new games, pausing, and
  theme changes. Move legality and AI decisions stay in C, avoiding two
  independently implemented rule engines.
- The five palettes are shared. Royal Walnut remains theme ID 0 and the
  first-launch default. The responsive site uses local CSS and a procedural
  SVG preview; the actual game board is still drawn by raylib.

See [docs/IMPLEMENTATION_NOTES.md](docs/IMPLEMENTATION_NOTES.md) for a
presentation-oriented walkthrough, the verified test results, and remaining
limitations.

## Source layout

- `src/main.c` - Windows application, menus, board drawing, and input
- `src/game.c/.h` - game state, snapshots, validation, and pip counts
- `src/rules.c/.h` - movement, bearing-off, and compulsory maximum-turn rules
- `src/board_layout.c/.h` - shared logical point layout and mouse hit testing
- `src/computer.c/.h` - Easy selection, Medium heuristic, and Hard hit-risk evaluation
- `src/themes.c/.h` - five appearance palettes
- `src/tests.c` - reproducible C engine tests
- `web/` - responsive landing page and Emscripten shell for the playable game
- `tools/` - repeatable web build and WebAssembly test scripts
