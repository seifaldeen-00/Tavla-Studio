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

## Current scope

The current increment includes reliable board input, legal move selection,
turn setup, five palettes, and Human-vs-AI games with Easy random, Medium
heuristic, and Hard risk-aware opponents. Human move options include combining
dice for one checker when each intermediate landing point is legal. AI moves
pause between checker steps and report the move and die used. Interactive
lessons, challenges, deeper search, match scoring, saves, statistics, replay,
probability analysis, audio, and full animation remain future work.

## Source layout

- `src/main.c` - Windows application, menus, board drawing, and input
- `src/game.c/.h` - game state, snapshots, validation, and pip counts
- `src/rules.c/.h` - movement, bearing-off, and compulsory maximum-turn rules
- `src/board_layout.c/.h` - shared logical point layout and mouse hit testing
- `src/computer.c/.h` - Easy selection, Medium heuristic, and Hard hit-risk evaluation
- `src/themes.c/.h` - five appearance palettes
- `src/tests.c` - reproducible C engine tests
