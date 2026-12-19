# Manual tests still needed (could not be done in the Linux build environment)

Tick each one and note the Windows version, screen size and scaling.

| # | Test | Steps | Pass when |
|---|---|---|---|
| M1 | Windows launch of the 1.1.0 ZIP | Download `TavlaStudio-Windows-1.1.0.zip` + `.sha256`; `Get-FileHash .\TavlaStudio-Windows-1.1.0.zip -Algorithm SHA256`; extract to a **new** folder; run `TavlaStudio\TavlaStudio.exe` | Hash equals `4e03fa1a98895819b064b34006d8b24f5f58afaf3edfce95783e90ef2027bc6b` (also in the `.sha256` file); window opens with Royal Walnut; a full game against Medium finishes; *Help → About Us* opens |
| M2 | `Test.ps1` in Windows PowerShell 5.1 | `cd TavlaStudioJava`; `.\Test.ps1` (folder path containing a space, e.g. `C:\Users\You\My Projects\…`) | Last line before the build path: `Java tests: 1226 checks, 0 failures` |
| M3 | `Run.ps1` | `.\Run.ps1` | Game starts |
| M4 | `Package.ps1` | `.\Package.ps1` with a JDK 17+ | Prints VERSION/ZIP/SIZE/SHA256; the new ZIP extracts and starts (repeat M1 with it); note its size |
| M5 | Scaling | Windows display scaling 125 % and 150 % | Board, buttons and dialogs are fully visible and clicks hit the right points |
| M6 | Phone, portrait and landscape | Open the public URL (only after deployment) on a real iPhone (Safari) and Android (Chrome); play several moves with a finger; rotate | Taps select and move the right checkers; nothing is cut off; rotation keeps the game |
| M7 | Browser zoom | Desktop Chrome/Edge/Firefox at 200 % with Ctrl + | Board readable and playable |
| M8 | Keyboard (website) | Tab through the setup dialog and the game buttons; press R, U, C, H on the play page | Visible focus; the keys roll / undo / confirm / hint |
| M9 | Download link on the deployed site | Click **Download for Windows**, **Copy checksum** | Same file and hash as M1 |
| M10 | Classroom rehearsal | Follow `DEMO-PLAN.md` on the real projector | Under 7 minutes |
