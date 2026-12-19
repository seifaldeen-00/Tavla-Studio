# Migration summary: C/raylib → Java Swing (+ browser via TeaVM)

## Starting point

- **C version** (`../src/*.c`, about 3,200 lines, raylib): rules, three computer
  levels, five themes, setup and settings screens, WebAssembly build in
  `../web/`. Its own test program passes 539 checks (run on Linux without the
  raylib-dependent `themes.c`). It was not modified.
- **First Java version** (15 files from the Windows checkout, no Git history):
  a working Swing game with 1,114 passing checks, and a 1.0.0 jpackage ZIP.
  An untouched copy is kept privately for comparison.

## What changed in V6

| Area | Before | After |
|---|---|---|
| Structure | Rules and UI state mixed inside `GameFrame` | UI-independent `TavlaMatch`, `BoardGeometry`, `ThemePalette`, `DiceSource`; Swing and the web page are thin adapters over the same classes |
| Legal moves | Human moves did not enforce "use as many dice as possible / the higher die"; a board move was accepted with a checker on the bar | Compulsory maximum and bar priority enforced for people and computer alike (`GameRules.generateLegalMoves`) |
| Scoring | Backgammon looked at the loser's home board | Winner's home board, as in the rules and the C code |
| Board input | Point 24 hit-tested as the bar | Whole half-column of each point is clickable; tested on all 24 points at 6 window sizes |
| Computer | Medium/Hard weights differed from C (no hit bonus, wrong blot logic, flat blot count) | Exact port of C `computer.c`: identical choices on 3000 positions |
| Colour vs computer | Person always White | Person chooses White or Black, as in the C setup screen |
| Events | Listeners added again each game (Confirm fired twice in game 2) | Bound once |
| Timers | Restart left the computer's and animation timers running | `generation` counter + `stopTimers()` |
| Animation | Only a delay | The checker slides along its path; the move is applied once at the end |
| Computer turn | Person pressed Roll/Confirm for the computer | The computer rolls, moves and confirms by itself |
| Drawing | Tray text off the panel; point labels under checkers | Labels in the frame band, trays with an *OFF n* count, dice on the board, result banner |
| RGB highlight | Reset and Cancel did not restore colours | Reset = theme default, Cancel = colour before opening |
| Settings | Not saved | `Settings` (`java.util.Properties`) |
| Tests | 1,114 checks | 1,226 checks + Robot GUI test + Java-vs-C differential test + browser tests |
| Packaging | ZIP entries with backslashes, version 1.0.0 | 1.1.0 ZIP with `/` entries, `.sha256`, `release.json`; `Package.ps1` rewritten |
| Web | C/WebAssembly build | Java compiled to JavaScript with TeaVM; same rules and AI; landing page design kept |

## Course constraints kept

Default package, flat `src/`, plain `javac`, Java 17, only Swing/AWT and
`java.util` in the game. Maven is used only inside `web/` for TeaVM.
The five themes are unchanged and Royal Walnut stays the default.

## Not migrated

See `KNOWN-ISSUES.md` (die-option buttons, *Continue Game*, web pause overlay).
