# Ten likely professor questions, with answers

**1. Why does `BoardPanel` override `paintComponent` and not `paint`?**
`paintComponent` is the Swing hook for a component's own drawing; `paint` also
draws borders and children. We call `super.paintComponent(g)` first so the
background is cleared, cast to `Graphics2D` for anti-aliasing and strokes, and
never call it ourselves: we call `repaint()` and Swing schedules the drawing on
the Event Dispatch Thread.

**2. How does a mouse click become a move?**
`BoardPanel` has a `MouseAdapter` whose `mousePressed` passes x/y to
`BoardGeometry.hitTest`, which returns a point number 1–24, `BAR` (25) or a
tray. `GameFrame.handleBoardClick` then either selects a checker (only if it
has a legal move) or asks `TavlaMatch.findMove(origin, destination)` for the
matching legal move. `TavlaMatch.play` refuses anything that is not in the
legal list, so the GUI can never break the rules.

**3. How do you know which moves are legal? Backgammon has a "use both dice" rule.**
`GameRules.generateTurns` recursively builds every complete turn. From that,
`generateLegalMoves` keeps only first moves that still allow the largest
possible number of dice to be used; if only one of two different dice can be
used, it must be the higher one. Checkers on the bar must enter first. These
rules are tested in `V6Tests` (`testCompulsoryMaximum`, `testBarPriority`) and
compared with the original C engine on 3000 positions: identical.

**4. Where is polymorphism in your project?**
`ComputerStrategy` is an interface with one method, `choose(...)`.
`EasyComputer` (random legal turn), `MediumComputer`/`StrategicComputer`
(position score) and `HardComputer` (score minus hit risk) implement it.
`TavlaMatch.createComputer(difficulty)` returns one of them, and the rest of
the program only sees the interface. `DiceSource` is the same idea: real games
use `RandomDice`, tests use scripted dice.

**5. How does the computer decide, and does it cheat?**
It sees only the current position and its own dice. Medium scores every
complete legal turn: bear off +20, hit +15, new point +10, add to a pair +8,
+1 per pip moved, new blot −8, broken home point −6, and prefers an immediate
win. Hard subtracts a penalty for the chance (out of 36 rolls) that the
opponent can hit one of its blots. It plans on a copy of the game and then
plays the moves one by one through the same `TavlaMatch.play` as a person.

**6. How does animation work without freezing the window?**
A `javax.swing.Timer` fires every 15 ms on the Event Dispatch Thread and moves
the drawn checker a little along its path; when the time is up, `playNow`
applies the move once. There are no extra threads. Every timer remembers a
`generation` number; *Restart* or *New Game* increases it, so an old timer
stops instead of moving a checker in the new game.

**7. What was wrong in the first Java version, and how did you find it?**
Reading the code and writing tests found, among others: clicking point 24 was
treated as the bar; people could ignore the "use both dice" rule; backgammon
looked at the wrong home board; listeners were added again in every game, so
*Confirm* fired twice in game 2; *Restart* did not stop the computer's timer;
and the Medium/Hard computers behaved differently from the C version (they
differed on about half of 3000 positions). Each fix has a regression test.

**8. How did you test the GUI, not only the rules?**
`tools/UiSmokeTest` starts the real `GameFrame` and uses `java.awt.Robot` to
move the mouse and click buttons and board points, including complete games
against all three levels and as Black. It ran on a virtual screen at 1280×720
and 1920×1080. The browser version is tested the same way with Playwright,
including phone-sized screens (emulated).

**9. Why is there a `TavlaMatch` class between the window and the rules?**
Separation of model and view. `TavlaMatch`, `GameRules`, `GameState` and the
AI classes do not import Swing, so they can be tested without a window and
compiled unchanged to JavaScript (TeaVM) for the website. `GameFrame` and the
web page `WebMain` are thin adapters: input in, drawing out.

**10. How is the Windows version packaged, and does the user need Java?**
`jpackage` (part of the JDK) makes an app-image: `TavlaStudio.exe`, the game
JAR in `app\`, and a private Java runtime in `runtime\`, so the user needs no
Java installation. We zip that folder and publish its SHA-256 so the download
can be checked with `Get-FileHash`. Honest status: the current 1.1.0 ZIP was
assembled on Linux from our earlier jpackage build and has not been launched on
Windows yet; `Package.ps1` rebuilds it properly on Windows.
