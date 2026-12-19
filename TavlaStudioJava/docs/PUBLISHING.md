# Local preview, publishing and rollback

Nothing has been deployed. Publishing needs the owner's explicit permission.

## Local preview (what was tested)

```bash
cd TavlaStudioJava/web && ./build-site.sh          # or .\build-site.ps1 on Windows
cd target/site && python3 -m http.server 8765 --bind 127.0.0.1
```

Open `http://127.0.0.1:8765/` (landing page) and `http://127.0.0.1:8765/play/`
(game). `build-site` copies `release/release.json`, the Windows ZIP and its
`.sha256` into `downloads/` **only** if the ZIP's SHA-256 matches
`release.json`; otherwise the download button stays disabled and the page
says the download is not available.

Useful page options: `play/?demo=1` ticks the classroom 3-1 box;
`play/?selftest=1` runs the seeded fixture games (used by
`scripts/fixture-compare.sh`); `play/?fast=1` shortens timers (tests only).

## The web bundle

`release/TavlaStudio-Web-1.1.0.zip` holds one folder, `TavlaStudio-Web-1.1.0/`,
with the content of `web/target/site/`:
`index.html`, `site.css`, `site.js`, `favicon.svg`, `play/` (page, CSS and the
TeaVM-compiled `tavla.js`) and `downloads/` (Windows ZIP, `.sha256`,
`release.json`). It contains no private material (no review documents, no C
source, no test logs). It is plain static files: any static host works
(GitHub Pages, Netlify, Cloudflare Pages, a university web space).
The web bundle is not stored in Git (it would repeat the Windows ZIP): run
`web/build-site.sh` and zip `web/target/site/` to recreate it.

## Publishing checklist (only after permission)

1. Decide the host and the public URL. If the old C/WebAssembly site is live
   there, **download a copy of it first** (that copy is the rollback). The
   original source of that site is also still in `../web/` and `../dist/web`
   is produced by the C build.
2. Extract `TavlaStudio-Web-1.1.0.zip` and upload the *contents* of its
   `TavlaStudio-Web-1.1.0/` folder to the site root (so `index.html` is at the root and `play/` beside it). Keep
   `downloads/` together with `release.json`.
3. If the host limits file size (GitHub Pages warns above 50 MB per file and
   rejects 100 MB), the 48.9 MB Windows ZIP is close to the warning limit; host
   it as a GitHub Release asset instead and change `filename` in
   `release.json` to its full URL — then test that the link and checksum still
   work (`site.js` builds the link as `./downloads/<filename>`, so a full URL
   needs a small change there first).
4. Check on the public URL: landing page, **Play now**, a full game, the
   **Download** link, **Copy checksum**, and that the downloaded file's SHA-256
   equals the published one (`MANUAL-TESTS.md` M6–M9).
5. Only after step 4 passes: make the classroom QR code from the **public**
   URL. Never encode `localhost` or `127.0.0.1`.

## Rollback

Re-upload the saved copy from step 1 (or rebuild the old site from `../web/`
with the C/emscripten build in the root `README.md`). The Java site does not
change any server settings, so replacing the files is a complete rollback.
Visitors' saved theme (`localStorage` key `tavla.theme.v1`) is shared with the
old landing page and stays valid.
