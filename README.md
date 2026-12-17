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
167-pip opening counts, legal 3-1 continuations, compulsory maximum moves,
the higher-die rule, bar entry and blocked entries, hits, bearing off,
point hit testing, and scaled-window coordinate conversion.

## Current scope

The current increment focuses on reliable board input, legal move selection,
turn setup, five palettes, and understandable feedback. Interactive lessons,
challenges, computer opponents, match scoring, saves, statistics, replay,
probability analysis, audio, and full animation remain future work.

## Source layout

- `src/main.c` - Windows application, menus, board drawing, and input
- `src/game.c/.h` - game state, snapshots, validation, and pip counts
- `src/rules.c/.h` - movement, bearing-off, and compulsory maximum-turn rules
- `src/board_layout.c/.h` - shared logical point layout and mouse hit testing
- `src/themes.c/.h` - five appearance palettes
- `src/tests.c` - reproducible C engine tests
