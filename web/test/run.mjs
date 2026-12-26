// Drives the page in the installed Chrome with every fixture and saves what it produces.
// Needs puppeteer-core from any folder: node test/run.mjs <folder with node_modules> <output folder>
import { createServer } from 'node:http';
import { createRequire } from 'node:module';
import { mkdirSync, readFileSync, readdirSync, renameSync, rmSync, writeFileSync } from 'node:fs';
import { join, resolve } from 'node:path';

const [modules, out] = process.argv.slice(2).map((p) => resolve(p));
const puppeteer = createRequire(join(modules, 'x.js'))('puppeteer-core');
const web = resolve(import.meta.dirname, '..');
const expected = JSON.parse(readFileSync(join(web, 'fixtures/expected.json')));
rmSync(out, { recursive: true, force: true });
for (const d of ['png', 'shots', 'dl']) mkdirSync(join(out, d), { recursive: true });

const server = createServer((q, r) => {
  if (q.url !== '/') { r.writeHead(404); return r.end(); }
  r.setHeader('content-type', 'text/html'); r.end(readFileSync(join(web, 'index.html')));
}).listen(0, '127.0.0.1');
await new Promise((r) => server.on('listening', r));
const url = `http://127.0.0.1:${server.address().port}/`;
const browser = await puppeteer.launch({ executablePath: '/Applications/Google Chrome.app/Contents/MacOS/Google Chrome', headless: true });
let bad = 0;
const check = (ok, what) => { if (!ok) { bad++; console.log('   FAIL', what); } };

async function fresh({ slow = 1, before } = {}) {
  const page = await browser.newPage();
  await page.setViewport({ width: 412, height: 915, deviceScaleFactor: 2.625, isMobile: true, hasTouch: true });
  page.requests = []; page.problems = [];
  page.on('request', (r) => page.requests.push(r.url()));
  page.on('pageerror', (e) => page.problems.push(String(e)));
  page.on('console', (m) => ['error', 'warn'].includes(m.type()) && page.problems.push(m.text()));
  page.on('dialog', (d) => { page.problems.push('dialog ' + d.message()); d.dismiss(); });
  await page.evaluateOnNewDocument(() => { delete window.BarcodeDetector; }); // test our own reader, not the Mac's
  if (before) await page.evaluateOnNewDocument(before);
  if (slow > 1) await page.emulateCPUThrottling(slow);
  const cdp = await page.createCDPSession();
  await cdp.send('Browser.setDownloadBehavior', { behavior: 'allow', downloadPath: join(out, 'dl') });
  await page.goto(url);
  await page.evaluate(() => document.fonts.ready);
  return page;
}
const step = (page) => page.$eval('.screen:not([hidden])', (s) => s.id);
const until = (page, ...ids) => page.waitForFunction((want) => want.includes(document.querySelector('.screen:not([hidden])').id), { timeout: 60000 }, ids);
const text = (page, sel) => page.$eval(sel, (e) => e.innerText);
const tap = (page, sel) => page.locator(sel).click();
const shot = async (page, name) => { await new Promise((r) => setTimeout(r, 750)); await page.screenshot({ path: join(out, 'shots', name + '.png') }); };
async function pick(page, file) {
  const t = Date.now();
  await (await page.$('#file')).uploadFile(join(web, 'fixtures', file));
  await until(page, 'confirm', 'error');
  return Date.now() - t;
}
async function saved(name) {
  for (let i = 0; i < 100; i++) {
    const done = readdirSync(join(out, 'dl')).filter((f) => f.endsWith('.png'));
    if (done.length) { renameSync(join(out, 'dl', done[0]), join(out, 'png', name)); return done[0]; }
    await new Promise((r) => setTimeout(r, 50));
  }
  throw new Error('nothing was downloaded');
}

for (const [file, want] of Object.entries(expected)) {
  const page = await fresh();
  const ms = await pick(page, file);
  const at = await step(page);
  console.log(file, at, ms + ' ms');
  const base = file.replace(/\..*/, '');
  if (want.error) {
    check(at === 'error' && (await text(page, '#error-title')) === want.error, 'expected: ' + want.error);
    await shot(page, base);
  } else if (at !== 'confirm') {
    check(false, 'not read: ' + await text(page, '#error-title'));
  } else {
    if (want.name) check((await text(page, '#who')) === want.name, 'name: ' + await text(page, '#who'));
    if (want.id) check((await text(page, '#upi')) === want.id, 'id: ' + await text(page, '#upi'));
    check(!!want.amount === await page.$eval('#amount', (e) => !e.hidden), 'amount warning');
    if (want.amount) check((await text(page, '#amount-title')).includes(want.amount), 'amount text');
    await shot(page, base + '-confirm');
    await tap(page, want.amount ? '#confirm-amount [data-yes]' : '#confirm-plain [data-yes]');
    await until(page, 'result', 'error');
    check(await step(page) === 'result', 'no picture made');
    for (const look of ['marigold', 'peacock', 'rani']) {
      await page.$eval(`[value=${look}]`, (r) => r.click());
      if (file === 'light.png' || look === 'marigold') await shot(page, `${base}-result-${look}`);
      await tap(page, '#save');
      check((await saved(`${base}--${look}.png`)).includes(look), 'file name');
      await until(page, 'saved');
      if (file === 'light.png' && look === 'marigold') await shot(page, 'saved');
      await tap(page, '#back');
      await until(page, 'result');
    }
    writeFileSync(join(out, 'png', base + '--print.pdf'), await page.pdf({ preferCSSPageSize: true, printBackground: true }));
  }
  check(page.requests.filter((r) => !/^(data|blob):/.test(r)).length === 1, 'extra requests: ' + page.requests.filter((r) => !/^data:/.test(r)).slice(1));
  check(!page.problems.length, 'console: ' + page.problems.join(' | '));
  await page.close();
}

console.log('--- other checks');
{
  const page = await fresh();
  await shot(page, 'start');
  check(await page.evaluate(() => fetch('/x').then(() => false, () => true)), 'fetch should be blocked');
  check(await page.evaluate(() => { const s = document.createElement('script'); s.textContent = 'window.hacked=1'; document.body.append(s); return !window.hacked; }), 'injected script should be blocked');
  await page.close();
}
{ // the finished picture is damaged on purpose: it must not be offered
  const page = await fresh({ before: () => {
    const real = CanvasRenderingContext2D.prototype.fillRect; let n = 0;
    CanvasRenderingContext2D.prototype.fillRect = function (x, y, w, h) { if (this.canvas.height === 2400 && this.canvas.width === 1080 && w < 60 && ++n % 2) return; real.call(this, x, y, w, h); };
  } });
  await pick(page, 'light.png'); await tap(page, '#confirm-plain [data-yes]'); await until(page, 'result', 'error');
  check(await step(page) === 'error', 'damaged picture was offered'); await shot(page, 'mismatch'); await page.close();
}
{ // share, print button, Android back, second pick
  const page = await fresh({ before: () => {
    navigator.canShare = (d) => d.files[0].type === 'image/png'; navigator.share = async (d) => { window.shared = [d.files[0].name, d.files[0].size]; };
    window.print = () => { window.printed = true; };
  } });
  await pick(page, 'light.png'); await tap(page, '#confirm-plain [data-yes]'); await until(page, 'result');
  await shot(page, 'result-with-share');
  await tap(page, '#share'); await tap(page, '#print');
  const got = await page.evaluate(() => [window.shared, window.printed]); console.log('shared', got);
  check(got[0]?.[1] > 1000 && got[1], 'share or print');
  await page.goBack(); check(await step(page) === 'confirm', 'back to confirm');
  await page.goBack(); check(await step(page) === 'start', 'back to start');
  await pick(page, 'merchant-signed.png'); check((await text(page, '#upi')).startsWith('fake-merchant'), 'second pick');
  await page.close();
}
{ // while it searches
  const page = await fresh({ slow: 4 });
  await (await page.$('#file')).uploadFile(join(web, 'fixtures/no-qr.png')); await until(page, 'busy'); await shot(page, 'busy'); await page.close();
}
{ // no share support
  const page = await fresh({ before: () => { navigator.canShare = undefined; } });
  await pick(page, 'light.png'); await tap(page, '#confirm-plain [data-yes]'); await until(page, 'result');
  check(await page.$eval('#share', (b) => b.hidden), 'share should be hidden'); await page.close();
}
{ // a file that is not an image
  const page = await fresh(); await pick(page, 'expected.json');
  check((await text(page, '#error-title')) === 'That image did not open', 'bad file'); await page.close();
}
{ // small and short screens: nothing cut off, targets big enough
  for (const [w, h] of [[360, 640], [412, 780], [412, 915]]) {
    const page = await fresh({ before: () => { navigator.canShare = () => true; } });
    await page.setViewport({ width: w, height: h, deviceScaleFactor: 2, isMobile: true, hasTouch: true });
    const audit = async (name) => {
      const r = await page.evaluate(() => ({
        wide: document.documentElement.scrollWidth > innerWidth, tall: document.documentElement.scrollHeight - innerHeight,
        small: [...document.querySelectorAll('.screen:not([hidden]) button, .screen:not([hidden]) label')].filter((b) => b.offsetParent && b.getBoundingClientRect().height < 48).map((b) => b.innerText) }));
      check(!r.wide && !r.small.length, `${name} at ${w}x${h}: ${JSON.stringify(r)}`);
      console.log(`${name} ${w}x${h} scrolls by ${r.tall}px`);
      await shot(page, `${name}-${w}x${h}`);
    };
    await audit('start'); await pick(page, 'long-name.png'); await audit('confirm');
    await tap(page, '#confirm-plain [data-yes]'); await until(page, 'result'); await audit('result');
    await tap(page, '#save'); await until(page, 'saved'); await saved('ignore.tmp'); await audit('saved');
    await page.close();
  }
}
for (const file of ['light.png', 'pale-yellow.png', 'no-qr.png', 'photo-tilted.jpg']) { // a phone is roughly 4x slower
  const page = await fresh({ slow: 4 }); const ms = await pick(page, file); let make = '';
  if (await step(page) === 'confirm') { const t = Date.now(); await page.$eval('#confirm-plain [data-yes]', (b) => b.click()); await until(page, 'result'); make = `, made in ${Date.now() - t} ms`; }
  console.log(`4x slower: ${file} ${ms} ms${make}`); await page.close();
}
await browser.close(); server.close();
console.log(bad ? `${bad} FAILED` : 'browser checks passed');
process.exit(bad ? 1 : 0);
