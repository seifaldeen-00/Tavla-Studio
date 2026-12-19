# Class diagram

![Class diagram](class-diagram.png)

Source: `class-diagram.mmd` (Mermaid). `class-diagram.svg` is the same drawing
as a vector file. JFrame/JPanel are Swing classes; everything else is in `src/`
(plus `WebMain` in `web/src/main/java/`).

Reading guide:

- **Left: user interfaces.** `GameFrame` (Swing window) and `WebMain` (browser
  page) are both thin adapters. They hold a `TavlaMatch`, turn clicks into
  `BoardGeometry.hitTest` results, and draw with the same geometry. The
  desktop screens around the board are small Swing classes: `MainMenuPanel`,
  `SettingsPage` (with `BoardPreview`), `InfoPages`, `PlayerCard`, `DiceView`
  and `StatusStrip`; `Ui` holds the shared palette, buttons and dialog.
- **Middle: the match.** `TavlaMatch` owns the live `GameState`, the
  `GameRules`, a `DiceSource` and a `ComputerStrategy`. It is the only class
  that changes the live game, and it checks every move against the legal list.
- **Right: rules and AI.** `GameRules` generates `Move`s and complete `Turn`s.
  The three computer levels implement one interface, `ComputerStrategy`;
  `MediumComputer` delegates to `StrategicComputer`, and `HardComputer` reuses
  `StrategicComputer.evaluate` and subtracts a risk penalty.
- Arrows: hollow triangle = inheritance or interface implementation; filled
  diamond = owns (composition); open diamond = holds a replaceable part;
  dashed arrow = uses.
