// Runs Fixtures.transcript() inside the browser build (TeaVM) and saves the text.
// Usage: node selftest.js OUTPUT_FILE [BASE_URL]
const { chromium } = require('playwright');
const fs = require('fs');
(async () => {
  const browser = await chromium.launch();
  const page = await browser.newPage();
  const errors = [];
  page.on('pageerror', e => errors.push(String(e)));
  page.on('console', m => { if (m.type() === 'error') errors.push(m.text()); });
  const t0 = Date.now();
  await page.goto((process.argv[3] || 'http://127.0.0.1:8765') + '/play/?selftest=1');
  await page.waitForSelector('#selftest[data-done="1"]', { timeout: 60000 });
  const text = await page.$eval('#selftest', e => e.innerText);
  fs.writeFileSync(process.argv[2], text);
  console.log('selftest ms', Date.now() - t0, 'errors', JSON.stringify(errors));
  await browser.close();
})();
