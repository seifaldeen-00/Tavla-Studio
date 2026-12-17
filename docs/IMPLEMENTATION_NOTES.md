# Tavla Studio: implementation and test notes

This note describes the current implementation so the group can explain its
design choices accurately. It does not assign work to named team members;
add only contributions your group has verified.

## What is implemented

- A C11 backgammon engine and raylib desktop game.
- Local two-player games and Human-vs-AI at Easy, Medium, and Hard.
- Five board palettes; Royal Walnut (theme ID 0) remains the default.
- A static responsive site and a browser-playable WebAssembly build using the
  same rules and AI source as the desktop game.
- Browser theme persistence in `localStorage`; native theme persistence in
  `%APPDATA%\Tavla Studio\settings.dat`.

There is no online multiplayer, account system, server-side game state, or
external AI service. The browser build runs the game and AI locally.

## How to explain the C engine

`GameState` stores 24 signed point counts (positive for White, negative for
Black), each player's bar and borne-off counts, the side to move, dice usage,
and the game phase. `gameValidate` checks the state invariants.

`rules.c` is the authority for movement. It checks bar entry, direction,
blocked points, hits, bearing off, the maximum number of playable dice, and
the higher-die rule. Complete-turn generation searches possible legal
sequences, so the interface and AI can choose from turns that have already
passed the same rules checks. Combined-dice checker actions are available only
when each step and its landing point are legal.

The test suite includes opening setup, checker-count and pip invariants,
complete turns, blocked passes, bar entry, hits, bearing off, AI decisions,
and board-coordinate helpers.

## How to explain the AI

- **Easy:** chooses uniformly from the generated legal complete turns. It is
  deliberately unpredictable and makes no claim to judge position quality.
- **Medium:** scores each legal turn using explicit features: bearing off
  (+20), hitting (+15), creating a protected point (+10), creating an
  adjacent pair (+8), advancing pips (+1 per pip), creating a blot (-8), and
  breaking a protected home point (-6). It prefers a win and then the highest
  score, with deterministic tie-breaking.
- **Hard:** keeps the Medium score and estimates how many exposed blots could
  be hit over the 36 ordered dice rolls. It subtracts a risk penalty and
  prefers lower estimated exposure when scores tie. This is a bounded risk
  heuristic, not expectimax, rollout search, or an optimal backgammon solver.

Those levels are easy to defend because the evaluation is explicit and
deterministic once legal turns are supplied; the Hard level has a concrete,
measurable risk signal instead of only a different label.

## How the browser uses the same game

The native and browser builds call the same C source files. In `src/main.c`,
`updateAndDrawFrame` contains the per-frame input, update, and render work.
Windows calls it from its normal loop and unloads the render texture at exit.
Emscripten registers it with `emscripten_set_main_loop`, which yields control
between frames instead of holding the browser in a blocking loop.

The browser page supplies only controls and persistence. Its small C bridge
starts a local or AI match, pauses the frame updates, and applies a validated
theme ID. It does not reproduce game rules in JavaScript. The browser build
starts the board at the same 1280x720 logical resolution and scales the canvas
to the available width; on narrow portrait screens the whole board remains
visible, with a prompt to rotate for easier viewing.

The web build uses its own copy of the raylib 5.5 source and a separate
WebAssembly library output. raylib's GLES2 default shader omits the optional
normal attribute, but its WebGL render-batch code attempted to bind that
attribute at location -1 on every frame. The build script adds a guard around
those two optional-attribute bindings in its generated copy only. This removes
the repeated WebGL warnings without editing the upstream checkout or the
native raylib library.

## Reproducible build and run

From the repository root in PowerShell:

```powershell
mingw32-make clean all test
.\tavla.exe

mingw32-make package-desktop
mingw32-make web-test
mingw32-make web
py -3 -m http.server 8000 --directory dist\web
```

Then open `http://localhost:8000/`. Do not open the generated HTML directly
from disk: browsers require HTTP to fetch the `.wasm` asset. The web build
requires Emscripten 3.1.64 and raylib 5.5 source in the default locations
documented in the root README; override the Make variables when needed.

## Verified results for this implementation

- Native Windows build with WinLibs GCC 16.2.0 and raylib 5.5.0 completed.
- Native test suite: **539 checks, 0 failures**.
- WebAssembly engine suite under Node 18.20.3: **539 checks, 0 failures**.
- Full web target produced the static home page, Emscripten loader, and
  WebAssembly module, plus the tested Windows download and release manifest.
- A portable Windows ZIP includes the executable, dynamic raylib runtime,
  setup notes, and raylib license; its checksum is generated alongside it.
- Browser smoke checks confirmed the C game loads without browser console
  warnings/errors after the build-only raylib guard; AI and local-game start,
  theme persistence, and pause/resume controls work.
- At a 390x844 mobile viewport, the play page had no horizontal overflow; the
  canvas scaled to the viewport and showed the landscape recommendation.
- The built Windows executable opened a responsive raylib window in a local
  smoke test.

The raylib 5.5 build emits one upstream compiler warning about `mipOffset`
being unused. The game itself compiled without warnings in the tested native
and WebAssembly application builds.

## Limitations to present honestly

- The AI uses a heuristic; it is not a match-winning guarantee or a search
  engine. Hard evaluates estimated blot exposure, not every future position.
- The web canvas preserves the desktop board layout. It fits on a phone in
  portrait, but the board is small; landscape is recommended for comfortable
  play.
- Browser checks used the integrated desktop browser and a mobile-sized
  viewport, not a physical phone/tablet or a cross-browser certification run.
- No public website was deployed. The generated `dist\web` site is ready to
  host as static files, but deployment and public access have not been tested.
- The package was not run on a separate clean Windows computer. The project
  source license is still unspecified, so the ZIP is a private presentation
  package and must not be publicly redistributed yet.
- Match scoring, persistent game saves, replay, online play, audio, and
  advanced probability/statistics features are not implemented.
