# Demo plan (6–7 minutes) and offline backup

## Before the class (10 minutes, at home)

- [ ] Extract `TavlaStudio-Windows-1.1.0.zip` to `C:\TavlaStudio` on the demo
      laptop **and** to a USB stick. Start `TavlaStudio.exe` once: if Windows
      SmartScreen asks, choose *More info → Run anyway* now, not in class.
- [ ] Open `Help → Learn to Play` and the Settings page once to make sure they fit the projector.
- [ ] Set *Appearance → Royal Walnut* (default). Turn *Larger Text* on if the
      room is big.
- [ ] Open the project folder in the IDE with `BoardPanel.java`,
      `GameFrame.java`, `ComputerStrategy.java` and `HardComputer.java` in tabs.
- [ ] PowerShell window open in `TavlaStudioJava\` (for `.\Test.ps1`).
- [ ] Website: local preview running (see `PUBLISHING.md`) or the public URL if
      one has been approved and checked. Phone on the same Wi-Fi only if a
      public URL exists; never use a QR code that points to `localhost`.
- [ ] Copy `evidence\screenshots\` to the USB stick (last-resort backup).

## Running order

| Time | What you show | What you say |
|---|---|---|
| 0:00–0:40 | Title screen | "Tavla Studio is backgammon. We first wrote it in C with raylib; for this course we migrated it to Java Swing. The same Java rules also run in a browser." |
| 0:40–2:00 | Setup: names, *Local two-player*, tick *Classroom demo: White starts with 3-1*, **Start game** | Click point 8: points 5 and 7 glow (only legal moves are offered). Play 8→5, then **Undo**, then 8→5 and 6→5. Point out the pip counts dropping from 167 to 163 and the history list. **Confirm**: turn passes to Black. |
| 2:00–3:15 | *Game → New Game…*: *Play against the computer*, *You play as White*, difficulty **Hard** | Roll. Press **Hint** (ringed checker = the Medium AI's choice). Play, Confirm; the computer rolls, its checkers move with animation and it confirms by itself. Switch *Appearance → Cyber Tavla* while it moves, then back to Royal Walnut. Open *Custom Highlight (RGB)* (the Settings page, Highlights tab): drag a slider (live preview), **Reset to Theme Color**, **Back** to the same game. |
| 3:15–4:45 | IDE | `BoardPanel.paintComponent` (Graphics2D) and the `MouseAdapter` that calls `BoardGeometry.hitTest`. `GameFrame`: anonymous `ActionListener`s bound once; `javax.swing.Timer` plus the `generation` counter that cancels old timers on Restart. `ComputerStrategy` interface with Easy/Medium/Hard: polymorphism. |
| 4:45–5:30 | PowerShell: `.\Test.ps1` | A few seconds (compile + run): 1226 checks, 0 failures, including 25 complete simulated games. Mention the separate check against the original C engine (3000 positions, identical) and the Robot test that clicks the real window. |
| 5:30–6:30 | Browser | Open the site, **Play now**: "this is not a rewrite in JavaScript; the same Java classes are compiled with TeaVM." Play one move with the mouse (or on a phone if a public URL exists). Show **Download for Windows** with the SHA-256. |
| 6:30–7:00 | Back to the slides/title | Summary: what was migrated, what was tested, one known limitation (see `KNOWN-ISSUES.md`). |

If time is short, skip the browser part (5:30–6:30); everything else is
the Java course content.

## Backup plan: no internet, or something fails

The desktop demo needs **no internet**: the ZIP contains its own Java runtime.

| Problem | Do this |
|---|---|
| `TavlaStudio.exe` will not start or is blocked | Run the copy on the USB stick. If still blocked: in PowerShell `.\Run.ps1` (needs a JDK 17+ on the laptop; compiles and starts the same game). |
| No JDK and the exe fails | Show the browser version from the laptop with no internet: extract `TavlaStudio-Web-1.1.0.zip`, run `python -m http.server 8765 --bind 127.0.0.1` inside its `TavlaStudio-Web-1.1.0` folder and open `http://127.0.0.1:8765/`. (Opening `index.html` directly from disk was not tested; use the local server.) |
| Projector resolution is low (1024×768 or less) | Turn *Larger Text* off; the board scales with the window. The UI was tested at 1280×720 and 1920×1080. |
| Nothing runs at all | Walk through `evidence/screenshots/desktop/` in order (01 setup → 10 result) and the test logs in `evidence/logs/`. Say clearly that these are recorded screenshots. |
| A question about the rules interrupts the demo | *Help → Learn to Play* summarises them; `PROFESSOR-QA.md` has prepared answers. |
