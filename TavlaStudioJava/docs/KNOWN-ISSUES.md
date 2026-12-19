# Known issues and limitations (version 1.1.0)

## Not verified because this work was done on Linux

| Item | Status | What to do |
|---|---|---|
| Windows launch of `TavlaStudio-Windows-1.1.0.zip` | **Not launched on Windows.** The ZIP was assembled on Linux: the user's own jpackage 1.0.0 image (launcher `TavlaStudio.exe` and Microsoft OpenJDK 17.0.21.1 runtime, byte-for-byte unchanged) with the new game JAR and version 1.1.0 in `app/TavlaStudio.cfg` and `app/.jpackage.xml`. The same JAR ran for 8 s under Linux Java 21 with no error. | Manual test M1 in `MANUAL-TESTS.md`. |
| `.exe` file properties | The launcher is reused, so *Properties → Details* still shows 1.0.0. | Run `Package.ps1` on Windows for a fully rebuilt 1.1.0. |
| Runtime size | The reused runtime contains every JDK module (≈135 MB unpacked, 48.9 MB zipped). | `Package.ps1` now passes `--add-modules java.base,java.desktop,jdk.charsets,jdk.localedata` (from `jdeps`), which should shrink it; not yet run on Windows. |
| `Run.ps1`, `Test.ps1`, `Package.ps1`, `web/build-site.ps1` | Parsed without errors by PowerShell 7.4.6 on Linux; `Test.ps1` ran end to end there (1226/0); `Package.ps1` ran through compile, JAR and jpackage, then correctly stopped at its Windows-only layout check. Not run in Windows PowerShell 5.1. | M2–M4. |
| Windows display scaling (125 %, 150 %), high-DPI laptops | Not tested on Windows. UI tests ran on Linux at 960×650, 1280×720 and 1920×1080 at 100 %, and at 2× scaling (`GDK_SCALE=2`, 2560×1440). | M5. |
| Real phones and tablets | Only Chromium device emulation (iPhone 13, Pixel 7, portrait, landscape, rotation). Zoom was approximated (a 1280×800 screen at 200 %: 640×400 CSS pixels at device scale 2), not with the browser's own zoom control. No Safari/WebKit or Firefox run. | M6–M8. |
| Website deployment, QR code | Not deployed (needs your permission). No QR code was made because there is no verified public URL; a QR code must never point to `localhost`. | `PUBLISHING.md`. |

## Behaviour and design limitations

- Easy uses `Math.random`, so its games cannot be replayed from a seed (Medium
  and Hard are deterministic for a given position and dice).
- A game in progress is not saved: closing the window or refreshing the web page
  starts again from the main menu (desktop and web). Settings
  (theme, highlight colour, hints, animation, larger text) are saved.
- Closing the window while the Settings page has unapplied changes discards
  them without asking; Back, Escape and the menus do ask (Apply / Discard /
  Stay).
- Desktop and web settings are separate (`settings.properties` file vs browser
  `localStorage`).
- The result dialog covers the middle of the result banner on the board until
  it is closed (cosmetic).
- Not carried over from the C version: the separate "move options (steps /
  dice)" buttons (Java uses click-the-destination instead, and the smallest
  matching die is chosen) and the old web pause overlay (the web page now has
  the same main menu as the desktop). *Continue Game* on the main menu (desktop
  and web) returns to the game in progress in the same window or tab (games are
  not saved to disk). *Challenges* and *Statistics* were marked "coming later"
  in C and are shown the same way, disabled, on both main menus.
- In the web page, Game > Exit to Website leaves a game in progress without
  asking (it is a plain link back to the landing page).
- The legacy C/WebAssembly website in `../web/` is left untouched for rollback;
  the new Java/TeaVM site is in `TavlaStudioJava/web/`.

## Test-history notes (honest record)

- In the first Robot UI run, two checks failed: "theme switch during an
  animated move" and "restart while the computer is moving". During that run
  `Robot.waitForIdle` also hung on the virtual display, so the driver was
  changed to short fixed pauses. Both checks passed in every run since
  (`evidence/logs/`). The original failure was not reproduced afterwards, so
  its exact cause is not proven; the most likely cause is the same idle-wait
  timing problem in the test driver.
- The first browser runs failed on test-harness timing (canvas sized while
  hidden, waiting for animations); those were fixed in the page and the test.
  The remaining earlier failure was a 404 for `downloads/release.json` while no
  release existed yet.
- After the play page was moved to the redesigned interface, the browser suite
  found two real layout bugs, both fixed and re-tested (61 checks, 0 failures):
  a long move history made the right-hand column, and with it the board, grow
  past the bottom of the window during complete games; and on short landscape
  screens (a phone on its side, 200 % zoom) the player cards pushed the board
  below the first screen. The landscape layout now puts the board beside the
  turn controls, with the player cards below.
