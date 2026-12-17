# Tavla Studio

An offline C11/raylib desktop backgammon simulator for Windows.

## Build

This project is configured for:

- GCC from WinLibs
- raylib 5.5
- Windows 10 or 11

The paths currently used in `Makefile` are:

- `C:\WinLibs\mingw64\bin\gcc.exe`
- `C:\raylib\raylib-5.5_win64_mingw-w64`

Run:

```powershell
mingw32-make clean all test
./tavla.exe
```

## Tests

Run:

```powershell
mingw32-make test
```

The engine tests cover opening stacks, the 15-checker invariant,
167-pip opening counts, basic bar entry, and bearing off.

## Source layout

- `src/main.c` - Windows application, menus, board drawing, and input
- `src/game.c/.h` - game state, snapshots, validation, and pip counts
- `src/rules.c/.h` - movement and bearing-off rules
- `src/themes.c/.h` - five appearance palettes
- `src/tests.c` - reproducible C engine tests
