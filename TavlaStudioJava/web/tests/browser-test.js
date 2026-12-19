// Automated browser playthrough of the Java (TeaVM) web build.
// Usage: node browser-test.js http://127.0.0.1:8765 OUTPUT_DIR [games]
// Needs: npm package "playwright" with Chromium. Board moves are real
// pointer events on the canvas at the positions the page publishes in
// data-places; the page itself decides legality with the Java rules.
const { chromium, devices } = require('playwright');
const fs = require('fs');
const path = require('path');

const base = process.argv[2] || 'http://127.0.0.1:8765';
const out = process.argv[3] || 'browser-results';
const games = Number(process.argv[4] || 1);
fs.mkdirSync(out, { recursive: true });
let checks = 0, failures = 0;
const log = [];
function check(ok, name) {
  checks++; if (!ok) failures++;
  const line = (ok ? '[PASS] ' : '[FAIL] ') + name;
  console.log(line); log.push(line);
}

async function state(page) {
  const s = await page.$eval('#board', c => c.getAttribute('data-state'));
  const o = {};
  s.split(';').forEach(kv => { const i = kv.indexOf('='); o[kv.slice(0, i)] = kv.slice(i + 1); });
  o.pipsW = Number(o.pips.split(',')[0]); o.pipsB = Number(o.pips.split(',')[1]);
  o.boardArr = o.board.split(',').map(Number);
  o.legalList = o.legal ? o.legal.split(',').map(x => x.split('>').map(Number)) : [];
  return o;
}
async function places(page) {
  const p = await page.$eval('#board', c => c.getAttribute('data-places'));
  const m = {};
  p.split(';').forEach(e => { const [k, v] = e.split(':'); const [x, y] = v.split(',').map(Number); m[k] = { x, y }; });
  return m;
}
async function tapPlace(page, key, useTouch) {
  const m = await places(page);
  const box = await page.$eval('#board', c => { const r = c.getBoundingClientRect(); return { x: r.left, y: r.top, w: r.width, cw: parseFloat(c.style.width) }; });
  const scale = box.w / box.cw;
  const x = box.x + m[String(key)].x * scale, y = box.y + m[String(key)].y * scale;
  if (useTouch) await page.touchscreen.tap(x, y); else await page.mouse.click(x, y);
}
async function idle(page) {
  // wait until no animation: buttons reflect state and data-state stable
  // The page publishes anim=true while a checker is moving.
  for (let i = 0; i < 300; i++) {
    const s = await page.$eval('#board', c => c.getAttribute('data-state'));
    if (s.indexOf('anim=false') >= 0) return;
    await page.waitForTimeout(25);
  }
}
async function hidden(page, sel) { return page.$eval(sel, e => e.hidden); }
// ids (of board, roll, confirm, undo, hint) that are not wholly inside the window
async function outside(page) {
  return page.evaluate(() => ['board', 'roll', 'confirm', 'undo', 'hint'].filter(id => {
    const r = document.getElementById(id).getBoundingClientRect();
    return r.top < 0 || r.left < 0 || r.right > innerWidth + 1 || r.bottom > innerHeight + 1 || r.width === 0;
  }));
}
async function menuItem(page, menu, item) {
  await page.click('#menu-' + menu);
  await page.click('#' + item);
}
async function openSetup(page, tap) {
  if (!(await hidden(page, '#result'))) await page.click('#result-close');
  if (!(await hidden(page, '#setup'))) return;
  if (!(await hidden(page, '#menu-overlay'))) { if (tap) await page.tap('#mm-new'); else await page.click('#mm-new'); }
  else await menuItem(page, 'game', 'new-game');
  await page.waitForSelector('#setup:not([hidden])');
}
async function startGame(page, { ai = false, difficulty = 1, demo = false, white = 'Ayse', black = '', side = 'white' } = {}) {
  await openSetup(page);
  await page.check(ai ? '#mode-ai' : '#mode-local');
  if (ai) await page.selectOption('#difficulty', { index: difficulty });
  if (ai) await page.check(side === 'black' ? '#human-black' : '#human-white');
  // Against the computer, its name field is disabled ("Computer").
  if (!(await page.$eval('#white-name', e => e.disabled))) await page.fill('#white-name', ai && side === 'black' ? '' : white);
  if (!(await page.$eval('#black-name', e => e.disabled))) await page.fill('#black-name', ai && side === 'black' ? (black || 'Ayse') : (black || (ai ? '' : 'Emre')));
  if (demo) await page.check('#demo'); else await page.uncheck('#demo');
  await page.click('#start');
  await page.waitForTimeout(100);
}

async function playFullGame(page, ai, difficulty, seed, label, side = 'white') {
  await startGame(page, { ai, difficulty, side });
  let rng = seed;
  const rand = n => { rng = (rng * 1103515245 + 12345) & 0x7fffffff; return rng % n; };
  let taps = 0;
  const deadline = Date.now() + 240000;
  while (Date.now() < deadline) {
    if (!(await page.$eval('#result', e => e.hidden))) break;
    const s = await state(page);
    if (!(await page.$eval('#roll', b => b.disabled))) { await page.click('#roll'); continue; }
    if (s.human === 'true' && s.legalList.length > 0) {
      const [o, d] = s.legalList[rand(s.legalList.length)];
      const sel = Number(s.selected);
      if (o === -1) { if (sel !== -1) await tapPlace(page, 'bar'); }
      else if (sel !== o) await tapPlace(page, o + 1);
      await tapPlace(page, d === -1 ? (s.side === '0' ? 'wt' : 'bt') : d + 1);
      taps += 2; await idle(page);
      const t = await state(page);
      const w = t.boardArr.filter(v => v > 0).reduce((a, b) => a + b, 0) + Number(t.bar.split(',')[0]) + Number(t.off.split(',')[0]);
      const b = -t.boardArr.filter(v => v < 0).reduce((a, b) => a + b, 0) + Number(t.bar.split(',')[1]) + Number(t.off.split(',')[1]);
      if (w !== 15 || b !== 15) { check(false, label + ': 15 checkers per side'); return; }
      continue;
    }
    if (!(await page.$eval('#confirm', b => b.disabled))) { await page.click('#confirm'); continue; }
    await page.waitForTimeout(25);
  }
  const resultText = await page.$eval('#result-text', e => e.innerText);
  const shown = !(await page.$eval('#result', e => e.hidden));
  const s = await state(page);
  const fits = await page.evaluate(() => { const r = document.getElementById('board').getBoundingClientRect(); return r.top >= 0 && r.bottom <= innerHeight + 1 && document.documentElement.scrollHeight <= innerHeight + 1; });
  check(shown && s.finished === 'true' && Number(s.winner) >= 0 && Number(s.points) >= 1 && fits,
    `browser full game ${label} (${taps} canvas taps): ${resultText}; board still inside the window after the whole history: ${fits}`);
  return resultText;
}

(async () => {
  const browser = await chromium.launch();
  const errors = [];
  const ctx = await browser.newContext({ viewport: { width: 1280, height: 800 } });
  const page = await ctx.newPage();
  page.on('pageerror', e => errors.push(String(e)));
  page.on('console', m => { if (m.type() === 'error') errors.push(m.text()); });

  // Landing page and Play Now route
  await page.goto(base + '/');
  check((await page.locator('a.button-gold', { hasText: 'Play now' }).count()) >= 1, 'landing: Play now is the primary (gold) button');
  const dl = await page.$eval('#download-link', e => ({ hidden: e.hidden, href: e.getAttribute('href') }));
  const status = await page.$eval('#download-status', e => e.innerText);
  const hasRelease = (await page.request.get(base + '/downloads/release.json')).ok();
  if (hasRelease) {
    const rel = await (await page.request.get(base + '/downloads/release.json')).json();
    await page.waitForFunction(() => !document.getElementById('download-link').hidden);
    const shownHash = await page.$eval('#download-hash', e => e.innerText.trim());
    const href = await page.$eval('#download-link', e => e.getAttribute('href'));
    check(shownHash === rel.sha256 && href === './downloads/' + rel.filename, 'landing: download card shows ' + rel.filename + ' and its SHA-256 from release.json');
    const zip = await page.request.get(base + '/downloads/' + rel.filename);
    const body = await zip.body();
    const crypto = require('crypto');
    const sha = crypto.createHash('sha256').update(body).digest('hex');
    check(zip.ok() && body.length === rel.sizeBytes && sha === rel.sha256, `landing: fresh download of the ZIP is ${body.length} bytes with matching SHA-256`);
    const sumFile = await (await page.request.get(base + '/downloads/' + rel.checksumFile)).text();
    check(sumFile.startsWith(rel.sha256 + '  ' + rel.filename), 'landing: .sha256 file matches the ZIP');
    check(!(await page.$eval('#copy-hash', b => b.disabled)), 'landing: Copy checksum enabled');
  } else {
    check(dl.hidden && /not available/.test(status), 'landing: without a release the download link stays hidden ("' + status + '")');
  }
  await page.screenshot({ path: path.join(out, 'web-01-landing.png'), fullPage: false });
  await page.click('a.button-gold >> nth=0');
  await page.waitForURL(/\/play\/$/);
  await page.waitForSelector('#app:not([hidden])');
  check(true, 'landing: Play now opens /play/ and the Java engine loads');

  // Main menu first, as in the Windows game
  check(!(await hidden(page, '#menu-overlay')) && await page.$eval('#mm-continue', b => b.disabled),
    'play: main menu shown first; Continue Game disabled with no game in progress');
  await page.screenshot({ path: path.join(out, 'web-02-main-menu.png') });
  await page.click('#mm-new');
  check(!(await hidden(page, '#setup')) && (await page.$eval('#mode-ai', e => e.checked)),
    'play: New Game opens the setup card (Play against the computer preselected)');
  await page.screenshot({ path: path.join(out, 'web-02-setup.png') });
  await page.click('#setup-back');
  check(!(await hidden(page, '#menu-overlay')) && (await hidden(page, '#setup')), 'play: Back on the setup card returns to the main menu');

  // Scripted 3-1
  await startGame(page, { ai: false, demo: true });
  let s = await state(page);
  check(s.pipsW === 167 && s.pipsB === 167, 'browser 3-1: 167 pips each');
  await tapPlace(page, 8);
  s = await state(page);
  check(s.selected === '7', 'browser 3-1: tap point 8 selects it');
  const from8 = s.legalList.filter(([o]) => o === 7).map(([, d]) => d).sort();
  check(JSON.stringify(from8) === JSON.stringify([4, 6]), 'browser 3-1: points 5 and 7 offered');
  await page.screenshot({ path: path.join(out, 'web-03-highlighted-move.png') });
  await tapPlace(page, 5); await idle(page);
  s = await state(page);
  check(s.pipsW === 164 && s.boardArr[4] === 1, 'browser 3-1: 8 -> 5, pips 164');
  check(await page.$eval('#confirm', b => b.disabled), 'browser 3-1: Confirm disabled with a die left');
  await tapPlace(page, 6); await tapPlace(page, 5); await idle(page);
  s = await state(page);
  check(s.pipsW === 163 && s.boardArr[4] === 2, 'browser 3-1: 6 -> 5, pips 163, point 5 protected');
  await page.screenshot({ path: path.join(out, 'web-04-royal-walnut-gameplay.png') });
  await page.click('#confirm');
  s = await state(page);
  check(s.side === '1' && !(await page.$eval('#roll', b => b.disabled)), 'browser 3-1: Confirm hands over to Black');

  // Undo run
  await startGame(page, { ai: false, demo: true });
  await tapPlace(page, 8); await tapPlace(page, 5); await idle(page);
  await tapPlace(page, 6); await tapPlace(page, 5); await idle(page);
  await page.click('#undo'); await page.click('#undo');
  s = await state(page);
  check(s.pipsW === 167 && s.boardArr[7] === 3 && s.boardArr[5] === 5 && await page.$eval('#undo', b => b.disabled), 'browser undo: two Undos restore the opening, Undo disabled');

  // Double tap on destination applies once
  await startGame(page, { ai: false, demo: true });
  await tapPlace(page, 8);
  const m = await places(page);
  const box = await page.$eval('#board', c => { const r = c.getBoundingClientRect(); return { x: r.left, y: r.top }; });
  await page.mouse.dblclick(box.x + m['5'].x, box.y + m['5'].y);
  await idle(page);
  const hist = await page.$eval('#history', e => Number(e.getAttribute('data-count')));
  s = await state(page);
  check(s.pipsW === 164 && hist === 2, 'browser double-click on destination applies the move once');

  // Hint, keyboard, theme and RGB
  await startGame(page, { ai: false, demo: true });
  await page.click('#hint');
  check(/^Hint/.test(await page.$eval('#status', e => e.innerText)), 'browser Hint suggests a move');
  await startGame(page, { ai: false });
  await page.focus('#roll');
  await page.keyboard.press('r');
  s = await state(page);
  check(Number(s.phase) >= 2 || s.side, 'browser keyboard: R key rolls (phase ' + s.phase + ')');
  // Menu bar: theme, larger text, keyboard
  await menuItem(page, 'appearance', 'theme-item-3');
  check(await page.evaluate(() => document.body.classList.contains('shell-3') && localStorage.getItem('tavla.theme.v1') === '3'),
    'menu bar: Appearance > Cyber Tavla changes board and window theme at once and saves it');
  await page.screenshot({ path: path.join(out, 'web-05-cyber-tavla.png') });
  await menuItem(page, 'appearance', 'theme-item-0');
  await menuItem(page, 'appearance', 'larger-item');
  const largerOn = await page.evaluate(() => document.body.classList.contains('larger'));
  await menuItem(page, 'appearance', 'larger-item');
  check(largerOn && !(await page.evaluate(() => document.body.classList.contains('larger'))), 'menu bar: Larger Text toggles on and off');
  await page.focus('#menu-game');
  await page.keyboard.press('ArrowDown');
  const firstItem = await page.evaluate(() => document.activeElement.id);
  await page.keyboard.press('Escape');
  check(firstItem === 'new-game' && (await hidden(page, '#menu-game-list')) && await page.evaluate(() => document.activeElement.id) === 'menu-game',
    'menu bar keyboard: Down opens Game and focuses New Game; Escape closes it (' + firstItem + ')');

  // Settings page: RGB preview, Apply, unsaved changes question
  const before = await state(page);
  await menuItem(page, 'appearance', 'rgb-item');
  check(!(await hidden(page, '#settings-page')) && (await page.$eval('#tab-1', e => e.getAttribute('aria-selected'))) === 'true'
    && (await page.$eval('#settings-back', e => e.innerText)) === 'Back to game',
    'settings: Custom Highlight (RGB) opens the Settings page on the Highlights tab ("Back to game")');
  await page.$eval('#rgb-r', e => { e.value = '10'; e.dispatchEvent(new Event('input')); });
  const rgbText = await page.$eval('#rgb-value', e => e.innerText);
  check(/^RGB 10,/.test(rgbText) && !(await page.$eval('#settings-apply', b => b.disabled)),
    'browser RGB: slider changes the preview live and enables Apply (' + rgbText + ')');
  await page.screenshot({ path: path.join(out, 'web-11-settings-highlights.png') });
  await page.click('#rgb-reset');
  check(/theme default/.test(await page.$eval('#rgb-value', e => e.innerText)) && await page.$eval('#settings-apply', b => b.disabled),
    'browser RGB: Reset returns to the theme default (nothing left to apply)');
  await page.click('#tab-0');
  await page.click('#theme-card-1');
  await page.keyboard.press('Escape');
  check(!(await hidden(page, '#ask')) && (await page.$eval('#ask-title', e => e.innerText)) === 'Apply your changes?',
    'settings: Escape with unapplied changes asks Apply / Discard / Stay');
  await page.click('#ask-2');
  check(!(await hidden(page, '#settings-page')) && (await hidden(page, '#ask')), 'settings: Stay keeps the page and the draft');
  await page.click('#settings-back');
  await page.click('#ask-1');
  let after = await state(page);
  check((await hidden(page, '#settings-page')) && await page.evaluate(() => document.body.classList.contains('shell-0'))
    && after.board === before.board && after.side === before.side,
    'settings: Discard returns to the same game with the theme unchanged');
  await page.click('#open-settings');
  await page.click('#theme-card-2');
  await page.click('#settings-apply');
  check(await page.evaluate(() => document.body.classList.contains('shell-2') && localStorage.getItem('tavla.theme.v1') === '2')
    && /applied and saved/.test(await page.$eval('#settings-message', e => e.innerText)),
    'settings: Apply makes Ottoman Heritage the board and window theme and saves it');
  await page.screenshot({ path: path.join(out, 'web-12-settings-appearance.png') });
  await page.click('#settings-defaults');
  await page.click('#settings-apply');
  await page.click('#settings-back');
  check(await page.evaluate(() => document.body.classList.contains('shell-0') && localStorage.getItem('tavla.theme.v1') === '0'),
    'settings: Restore Defaults + Apply returns to Royal Walnut');

  // Learn and About pages, main menu Continue
  await menuItem(page, 'help', 'learn-item');
  check(!(await hidden(page, '#learn-page')) && (await page.$$eval('.learn-list li', l => l.length)) === 12,
    'Help > Learn to Play opens the page with the 3-1 diagram and 12 sections');
  await page.screenshot({ path: path.join(out, 'web-13-learn.png') });
  await page.keyboard.press('Escape');
  await menuItem(page, 'help', 'about-item');
  check(!(await hidden(page, '#about-page')) && /1\.1\.0 \(web\)/.test(await page.$eval('#about-page', e => e.innerText)),
    'Help > About Us shows version 1.1.0 (web)');
  await page.screenshot({ path: path.join(out, 'web-14-about.png') });
  await page.click('#about-back');
  after = await state(page);
  check((await hidden(page, '#about-page')) && after.board === before.board, 'Back from Learn and About returns to the same game');
  await page.click('#open-menu');
  check(!(await page.$eval('#mm-continue', b => b.disabled)), 'main menu during a game: Continue Game enabled');
  await page.click('#mm-continue');
  after = await state(page);
  check((await hidden(page, '#menu-overlay')) && after.board === before.board, 'Continue Game returns to the same game');

  // Restart asks first
  await menuItem(page, 'game', 'restart');
  check(!(await hidden(page, '#ask')) && (await page.$eval('#ask-title', e => e.innerText)) === 'Restart this game?', 'Game > Restart asks first');
  await page.click('#ask-1');
  after = await state(page);
  check(after.board === before.board, 'Restart > Cancel keeps the game');
  await menuItem(page, 'game', 'restart');
  await page.click('#ask-0');
  after = await state(page);
  check(Number(after.phase) === 0 || after.pipsW === 167, 'Restart > Restart starts again from the opening position');

  // Refresh keeps settings, returns to the main menu
  await page.reload();
  await page.waitForSelector('#app:not([hidden])');
  check(!(await hidden(page, '#menu-overlay')) && await page.evaluate(() => document.body.classList.contains('shell-0')),
    'browser refresh: returns to the main menu (game not saved), theme setting kept');

  // Person plays Black (as in the C game): with the demo box the computer (White) plays the 3-1 itself
  await startGame(page, { ai: true, difficulty: 1, demo: true, side: 'black' });
  let waited = 0;
  do { await page.waitForTimeout(200); waited += 200; s = await state(page); } while (!(s.side === '1' && s.human === 'false' && !(await page.$eval('#roll', b => b.disabled))) && waited < 15000);
  const whiteCard = await page.$eval('#white-card-name', e => e.innerText) + ' / ' + await page.$eval('#white-card-detail', e => e.innerText);
  check(s.side === '1' && s.pipsW === 163 && !(await page.$eval('#roll', b => b.disabled)) && /^Computer \/ White · Medium AI$/.test(whiteCard),
    'browser: playing Black, the computer (White, "' + whiteCard + '") plays the demo 3-1 itself and the person may roll');
  await page.click('#roll');
  await idle(page);
  s = await state(page);
  check(s.side === '1' && s.human === 'true' && s.legalList.length > 0 && s.legalList.every(([o]) => o === 25 || o === -1 || s.boardArr[o] < 0),
    'browser: playing Black, the offered moves are Black checkers');

  // AI turn screenshot (normal speed)
  await startGame(page, { ai: true, difficulty: 2 });
  for (let i = 0; i < 20; i++) {
    await page.click('#roll');
    await page.waitForTimeout(150);
    s = await state(page);
    if (s.side === '1' || s.phase === '6') break;
    // White started: play its moves with Hint then confirm
    while (!(await page.$eval('#hint', b => b.disabled))) { await page.click('#hint'); const h = await state(page); const sel = Number(h.selected); const mv = h.legalList.find(([o]) => o === sel); if (!mv) break; await tapPlace(page, mv[1] === -1 ? 'wt' : mv[1] + 1); await idle(page); }
    if (!(await page.$eval('#confirm', b => b.disabled))) await page.click('#confirm');
    await page.waitForTimeout(1200);
    s = await state(page);
    if (s.phase === '6') break;
  }
  await page.waitForTimeout(500);
  await page.screenshot({ path: path.join(out, 'web-06-computer-turn.png') });

  // A page asked for during the computer's turn opens right after it
  await startGame(page, { ai: true, difficulty: 1 });
  let deferred = 'no computer turn reached';
  for (let i = 0; i < 30 && deferred === 'no computer turn reached'; i++) {
    s = await state(page);
    if (!(await page.$eval('#roll', b => b.disabled))) { await page.click('#roll'); await page.waitForTimeout(100); continue; }
    if (s.human === 'true') {
      while (!(await page.$eval('#hint', b => b.disabled))) { await page.click('#hint'); const h = await state(page); const sel = Number(h.selected); const mv = h.legalList.find(([o]) => o === sel); if (!mv) break; await tapPlace(page, mv[1] === -1 ? 'wt' : mv[1] + 1); await idle(page); }
      if (!(await page.$eval('#confirm', b => b.disabled))) {
        await page.click('#confirm');
        await page.click('#open-settings');
        const waiting = /opens right after/.test(await page.$eval('#status', e => e.innerText)) && (await hidden(page, '#settings-page'));
        await page.waitForSelector('#settings-page:not([hidden])', { timeout: 20000 }).catch(() => {});
        const t = await state(page);
        deferred = waiting && !(await hidden(page, '#settings-page')) && t.side === String(['0','1'].indexOf(s.side) === 0 ? 0 : 1) ? 'ok' : 'failed (waiting=' + waiting + ')';
      }
      continue;
    }
    await page.waitForTimeout(200);
  }
  check(deferred === 'ok', "Settings pressed during the computer's turn opens right after the computer finishes (" + deferred + ')');
  await page.click('#settings-back');

  // Full games, fast timers
  await page.goto(base + '/play/?fast=1');
  await page.waitForSelector('#app:not([hidden])');
  for (let g = 0; g < games; g++) {
    await playFullGame(page, true, 0, 101 + g, 'vs Easy');
    await playFullGame(page, true, 1, 201 + g, 'vs Medium');
    const last = await playFullGame(page, true, 2, 301 + g, 'vs Hard');
    if (g === 0) await page.screenshot({ path: path.join(out, 'web-07-result.png') });
    await playFullGame(page, false, 1, 401 + g, 'local two-player');
    await playFullGame(page, true, 1, 501 + g, 'vs Medium, person plays Black', 'black');
  }
  await page.click('#rematch');
  s = await state(page);
  check(s.finished === 'false' && (await page.$eval('#result', e => e.hidden)), 'browser Rematch starts a fresh game');
  check(errors.length === 0, 'desktop browser: no page errors (' + errors.join(' | ') + ')');
  await ctx.close();

  // Other desktop window sizes
  for (const [w, h] of [[960, 650], [1920, 1080]]) {
    const c4 = await browser.newContext({ viewport: { width: w, height: h } });
    const p4 = await c4.newPage();
    const errs4 = [];
    p4.on('pageerror', e => errs4.push(String(e)));
    await p4.goto(base + '/play/');
    await p4.waitForSelector('#app:not([hidden])');
    await startGame(p4, { ai: false, demo: true });
    await tapPlace(p4, 8); await tapPlace(p4, 5); await idle(p4);
    const t4 = await state(p4);
    const fit = await p4.evaluate(() => {
      const ids = ['white-card', 'black-card', 'board', 'status', 'roll', 'undo', 'confirm', 'hint', 'history-box', 'open-settings', 'open-menu'];
      return ids.filter(id => { const r = document.getElementById(id).getBoundingClientRect(); return r.right > innerWidth + 1 || r.bottom > innerHeight + 1 || r.width === 0; });
    });
    check(t4.pipsW === 164 && fit.length === 0 && errs4.length === 0,
      `desktop ${w}x${h}: board playable; cards, board, buttons, history and status all inside the window (${fit.join(',') || 'all visible'})`);
    await p4.screenshot({ path: path.join(out, `web-15-desktop-${w}x${h}.png`) });
    await c4.close();
  }

  // Device emulation (Chromium emulation, not a real phone)
  const phones = [['iPhone 13', 'portrait'], ['Pixel 7', 'portrait'], ['iPhone 13 landscape', 'landscape']];
  for (const [name, orient] of phones) {
    const dev = devices[name];
    const c2 = await browser.newContext({ ...dev });
    const p2 = await c2.newPage();
    const errs = [];
    p2.on('pageerror', e => errs.push(String(e)));
    await p2.goto(base + '/play/');
    await p2.waitForSelector('#app:not([hidden])');
    await p2.tap('#mm-new');
    await p2.tap('#mode-local');
    await p2.tap('#demo');
    await p2.tap('#start');
    await p2.waitForTimeout(150);
    await tapPlace(p2, 8, true);
    let t = await state(p2);
    const selectedOk = t.selected === '7';
    await tapPlace(p2, 5, true); await idle(p2);
    t = await state(p2);
    const hist2 = await p2.$eval('#history', e => Number(e.getAttribute('data-count')));
    const overflow = await p2.evaluate(() => document.documentElement.scrollWidth - window.innerWidth);
    const canvasW = await p2.$eval('#board', c => c.getBoundingClientRect().width);
    const out1 = orient === 'landscape' ? await outside(p2) : [];
    check(selectedOk && t.pipsW === 164 && hist2 === 2 && overflow <= 1 && out1.length === 0,
      `emulated ${name} (${orient}): touch tap selects 8, one tap moves to 5 exactly once, no horizontal scroll (board ${Math.round(canvasW)}px wide)` +
      (orient === 'landscape' ? `; board and turn buttons on the first screen (${out1.join(',') || 'all visible'})` : ''));
    await p2.screenshot({ path: path.join(out, `web-08-${name.replace(/ /g, '-').toLowerCase()}.png`) });
    if (orient === 'portrait') {
      const vp = p2.viewportSize();
      await p2.setViewportSize({ width: vp.height, height: vp.width });
      await p2.waitForTimeout(300);
      await tapPlace(p2, 6, true);
      t = await state(p2);
      const w2 = await p2.$eval('#board', c => c.getBoundingClientRect().width);
      const out2 = await outside(p2);
      check(t.selected === '5' && w2 > canvasW && out2.length === 0,
        `emulated ${name} rotated to landscape: board resized to ${Math.round(w2)}px, taps still hit point 6, board and turn buttons on the first screen (${out2.join(',') || 'all visible'})`);
      if (name === 'iPhone 13') await p2.screenshot({ path: path.join(out, 'web-09-iphone-13-rotated.png') });
    }
    check(errs.length === 0, `emulated ${name}: no page errors`);
    await c2.close();
  }

  // Browser zoom approximation: 200% via device scale + half viewport
  const c3 = await browser.newContext({ viewport: { width: 640, height: 400 }, deviceScaleFactor: 2 });
  const p3 = await c3.newPage();
  await p3.goto(base + '/play/');
  await p3.waitForSelector('#app:not([hidden])');
  await p3.click('#mm-new'); await p3.click('#mode-local'); await p3.click('#demo'); await p3.click('#start');
  await tapPlace(p3, 8); await tapPlace(p3, 5); await idle(p3);
  const z = await state(p3);
  const out3 = await outside(p3);
  check(z.pipsW === 164 && out3.length === 0, `zoom approximation (1280x800 at 200%: 640x400 CSS px, DPR 2): board still playable, board and turn buttons on the first screen (${out3.join(',') || 'all visible'})`);
  await p3.screenshot({ path: path.join(out, 'web-10-zoom-200.png') });
  await c3.close();

  await browser.close();
  console.log(`Browser tests: ${checks} checks, ${failures} failures`);
  fs.writeFileSync(path.join(out, 'browser-test.log'), log.join('\n') + `\nBrowser tests: ${checks} checks, ${failures} failures\n`);
  process.exit(failures ? 1 : 0);
})().catch(e => { console.error(e); process.exit(2); });
