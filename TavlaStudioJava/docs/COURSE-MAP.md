# Course map — where each Java topic appears

Every reference is to a class and method in `TavlaStudioJava/src/` (default
package, compiled with plain `javac --release 17`). Line numbers are left out
on purpose because they change; search for the method name.

## 1. Language basics

| Topic | Where | What to point at |
|---|---|---|
| Primitive types, constants | `GameState` | `WHITE`, `BLACK`, `BOARD_POINTS = 24`, `CHECKERS = 15`, phase constants |
| One-dimensional arrays | `GameState` | `int[] board` (signed: + White, − Black), `bar`, `borneOff`, `dice`, `boolean[] dieUsed` |
| Multi-dimensional arrays | `ThemePalette` | `COLORS[5][7][3]`: theme × colour role × RGB |
| Loops and conditions | `GameState.calculatePips`, `GameRules.isValidMove` | pip sum; direction, bar priority, bearing-off checks |
| Methods with parameters and return values | `GameRules.applyMove`, `GameRules.unusedDice` | |
| Recursion | `GameRules.collectTurns` | generates every complete legal turn depth-first |
| Strings and formatting | `TavlaMatch.roll`, `PlayerCard.update` | history lines, "Pips 167", "Borne off 0 / 15" |
| Static members | `BoardGeometry` constants, `Theme.readableOn`, `StrategicComputer.evaluate` | |

## 2. Object-oriented programming

| Topic | Where |
|---|---|
| Classes and objects, constructors | `Move(origin, destination, die, dieIndex)`, `GameState()`, `TavlaMatch(DiceSource)` |
| Copying objects (deep copy of arrays) | copy constructor `GameState(GameState source)` and `copyFrom()` copy every array element; used for undo and for the AI, which only ever works on copies; `Move.copy()`, `Turn.copy()` |
| Encapsulation | `TavlaMatch` keeps the live `GameState` private and exposes `play`, `undo`, `confirm`; the UI cannot make an illegal move |
| Interfaces | `ComputerStrategy` (`choose(...)`), `DiceSource` (`nextDie()`), `SettingsPage.Host` (`apply`, `applied`, `defaults`, `leave`: the page asks the window to save or leave without knowing `GameFrame`) |
| Polymorphism | `TavlaMatch.createComputer(difficulty)` returns `EasyComputer`, `MediumComputer` or `HardComputer` behind the same interface; tests swap `RandomDice` for scripted dice |
| Composition / delegation | `MediumComputer` delegates to `StrategicComputer`; `GameFrame` owns a `TavlaMatch` and a `BoardPanel` |
| Inheritance | `GameFrame extends JFrame`, `BoardPanel extends JPanel`, `SettingsPage extends JPanel`, `PlayerCard`/`DiceView`/`BoardPreview extends JComponent`, `StatusStrip extends JLabel`, `Ui.GoldButton extends JButton` (and `MainMenuPanel.MenuButton extends Ui.GoldButton`), `Ui.DarkScrollBarUI extends BasicScrollBarUI` |
| Nested / inner classes | `StrategicComputer.Score` (static nested), `SettingsPage.Draft` (unsaved settings with `copy()`/`sameAs()`), `SettingsPage.ThemeCard`, `Ui.Paragraph`, `Fixtures.LcgDice`, many anonymous listener classes |
| Separation of model and view | rules/AI/match classes import no Swing: the same classes are compiled to JavaScript for the website |

## 3. GUI with Swing

| Topic | Where |
|---|---|
| `JFrame`, menu bar | `GameFrame` constructor, `createMenuBar()`: `JMenuBar`, `JMenu`, `JMenuItem`, `JRadioButtonMenuItem` (themes, in a `ButtonGroup`), `JCheckBoxMenuItem` (hints, animation, larger text), mnemonics |
| Components | `JLabel`, `JButton` (Roll, Undo, Confirm, Hint, Settings, Menu), `JTextField` (names), `JRadioButton` (mode, side), `JComboBox` (difficulty), `JCheckBox` (classroom demo, settings toggles), `JSlider` (RGB, `Ui.slider`), `JTextArea` in `JScrollPane` (move history) |
| Layout managers | `BorderLayout` (main window, game screen, pages), `CardLayout` (game screen ↔ page in `GameFrame`; the four Settings tabs), `GridBagLayout` (centred menu and setup cards, Learn/About), `GridLayout` (button grid), `BoxLayout` (side rails, settings columns), `FlowLayout` (page button rows) |
| Switching screens | `GameFrame.showPage(page, focus)` / `showGameScreen()`: the live game stays in the `CardLayout` while Settings, Learn to Play or About is open, so Back returns to the same game; `leaveGame` waits until an animation or computer move has finished |
| Dialogs and pages | `Ui.ask` builds a small modal `JDialog` (the result in `showResult`: Rematch / Main Menu / Close; unsaved settings: Apply / Discard / Stay); Settings (`SettingsPage`, with the RGB sliders and theme previews), Learn to Play and About (`InfoPages`) are full-window pages |
| Custom painting | `BoardPanel.paintComponent(Graphics)` (also `PlayerCard`, `DiceView`, `BoardPreview`, `MainMenuPanel`) with `Graphics2D`, anti-aliasing (`RenderingHints`), `BasicStroke`, `fillPolygon` for points, `fillOval` for checkers, `FontMetrics` to centre text |
| Layout maths kept separate | `BoardGeometry` computes every x/y from the panel size, so resizing works and the same maths serves the browser canvas |

## 4. Events

| Topic | Where |
|---|---|
| `ActionListener` (anonymous classes) | buttons and menu items in `GameFrame` |
| `ItemListener` | theme radio items, hint/animation/larger-text check boxes |
| `ChangeListener` | RGB sliders in `SettingsPage` preview the highlight colour immediately |
| `MouseAdapter.mousePressed` | `BoardPanel` → `BoardGeometry.hitTest(x, y)` → `GameFrame.handleBoardClick(hit)` |
| Listeners added once | all listeners are bound once (`createMenuBar`, `bindButtons`); a new game only resets state (the old code added them again on every game, so Confirm fired twice) |

## 5. Timers and animation

| Topic | Where |
|---|---|
| `javax.swing.Timer` | `GameFrame.animateAndPlay`: 15 ms ticks move a checker along a path; `playNow` applies the move once at the end |
| Computer turn | `playComputerTurn` / `nextComputerStep` / `finishComputerTurn` via `schedule(delay, action)`: the computer rolls 700 ms after the human confirms, plays one move every 650 ms and confirms itself |
| Cancelling stale work | a `generation` counter: each timer remembers the generation it was created in and stops if a new game or restart happened (`stopTimers()`) |
| Event Dispatch Thread | everything runs on the EDT; no extra threads; `TavlaStudio.main` calls `GameFrame.main`, which uses `SwingUtilities.invokeLater` |

## 6. Files and settings

| Topic | Where |
|---|---|
| `java.util.Properties`, `File`, streams, `try`/`finally`, exceptions | `Settings` constructor (load) and `save()`; file `%APPDATA%\TavlaStudio\settings.properties` |

## 7. Testing

| Topic | Where |
|---|---|
| Plain-Java test harness | `GameTests.main` + `V6Tests.run()`: `check(condition, name)`, exit code 1 on failure; 1226 checks including 25 complete simulated games |
| Test doubles through an interface | `V6Tests.ScriptedDice` and `Fixtures.LcgDice` implement `DiceSource` |
| GUI automation | `tools/UiSmokeTest` uses `java.awt.Robot` to click real buttons and board points |

## 8. Algorithms worth explaining

- **Legal turns** (`GameRules.generateLegalMoves`): generate all complete turns,
  then keep only moves that still allow the maximum number of dice to be used;
  if only one of two different dice can be used, the higher one must be.
- **Medium AI** (`StrategicComputer.evaluate`): score each complete turn: bear
  off +20, hit +15, make a new point +10, add to a pair +8, +1 per pip
  advanced, new blot −8, broken home point −6; ties broken by fewer blots.
- **Hard AI** (`HardComputer`): Medium's score minus a risk penalty: for each of
  the 36 dice rolls, can the opponent hit one of our blots? (`estimateRisk`).
- **Scoring** (`GameState.calculateWinPoints`): 1, gammon 2 (loser bore off none),
  backgammon 3 (also has a checker on the bar or in the winner's home board).
