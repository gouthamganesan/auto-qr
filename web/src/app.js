(() => {
'use strict';

const $ = (id) => document.getElementById(id);
const pause = () => new Promise((r) => setTimeout(r, 0));
const SEARCH_MS = 6000;

/* ---------- Read ---------- */

function crop(image, x, y, w, h, longest, maxZoom) {
  const k = Math.min(longest / Math.max(w, h), maxZoom);
  const c = document.createElement('canvas');
  c.width = Math.max(1, Math.round(w * k));
  c.height = Math.max(1, Math.round(h * k));
  const g = c.getContext('2d', { willReadFrequently: true });
  g.fillStyle = '#fff'; // transparent images would otherwise read as black
  g.fillRect(0, 0, c.width, c.height);
  g.imageSmoothingQuality = 'high';
  g.drawImage(image, x, y, w, h, 0, 0, c.width, c.height);
  return c;
}

/** Reads one QR. Returns the raw bytes, because jsQR's text drops anything that is not valid UTF-8. */
function scan(canvas, { channel = -1, invert = true } = {}) {
  const { width, height } = canvas;
  const { data } = canvas.getContext('2d', { willReadFrequently: true }).getImageData(0, 0, width, height);
  if (channel >= 0) {
    for (let i = 0; i < data.length; i += 4) data[i] = data[i + 1] = data[i + 2] = data[i + channel];
  }
  let hit = null;
  try {
    // jsQR remembers the last options it was given, so always pass this one.
    hit = jsQR(data, width, height, { inversionAttempts: invert ? 'attemptBoth' : 'dontInvert' });
  } catch { /* some odd shapes make it throw, which means "not found" */ }
  if (!hit || !hit.binaryData.length) return null;
  const kanji = hit.chunks.some((c) => c.type === 'kanji');
  const bytes = kanji ? new TextEncoder().encode(hit.data) : Uint8Array.from(hit.binaryData);
  return { bytes, corners: hit.location };
}

/** Scans, and if the QR found is not a UPI one, covers it and looks for another in the same picture. */
function scanForUpi(canvas, options) {
  let other = null;
  for (let i = 0; i < 3; i++) {
    const hit = scan(canvas, options);
    if (!hit) break;
    const upi = readUpi(hit.bytes);
    if (upi.error !== 'not-upi') return { upi };
    other = upi;
    const c = hit.corners;
    const points = [c.topLeftCorner, c.topRightCorner, c.bottomLeftCorner, c.bottomRightCorner];
    const xs = points.map((p) => p.x), ys = points.map((p) => p.y);
    const x = Math.min(...xs), y = Math.min(...ys);
    const g = canvas.getContext('2d');
    g.fillStyle = '#fff';
    g.fillRect(x, y, Math.max(...xs) - x, Math.max(...ys) - y);
  }
  return other && { upi: other };
}

function* views(w, h) {
  const seen = new Set();
  for (const longest of [1600, 1000, 2400, 640]) {
    const size = Math.round(Math.min(longest, Math.max(w, h) * 2));
    if (seen.has(size)) continue;
    seen.add(size);
    yield { x: 0, y: 0, w, h, longest: size, zoom: 2, channel: -1 };
  }
  yield 'system';
  for (const channel of [2, 0, 1]) yield { x: 0, y: 0, w, h, longest: 1400, zoom: 2, channel };
  // A small QR on a busy screen: look through overlapping windows, middle first.
  for (const part of [1, 0.66, 0.45]) {
    const side = Math.min(w, h) * part;
    const spots = [];
    const across = Math.ceil((w - side) / (side / 2)) || 0, down = Math.ceil((h - side) / (side / 2)) || 0;
    for (let i = 0; i <= across; i++) for (let j = 0; j <= down; j++) {
      spots.push({ x: across ? (w - side) * i / across : 0, y: down ? (h - side) * j / down : 0 });
    }
    const off = (s) => Math.hypot(s.x + side / 2 - w / 2, s.y + side / 2 - h / 2);
    spots.sort((a, b) => off(a) - off(b));
    for (const s of spots) yield { ...s, w: side, h: side, longest: 900, zoom: 3, channel: -1 };
  }
}

/** The phone's own on-device reader, where the browser has one. Plain ASCII only, so the text is exact. */
async function systemScan(canvas) {
  if (!('BarcodeDetector' in window)) return null;
  try {
    const reader = new BarcodeDetector({ formats: ['qr_code'] });
    const found = await Promise.race([reader.detect(canvas), new Promise((r) => setTimeout(r, 2500, []))]);
    const results = found
      .filter((f) => /^[\x20-\x7e]+$/.test(f.rawValue))
      .map((f) => readUpi(new TextEncoder().encode(f.rawValue)));
    const upi = results.find((r) => r.error !== 'not-upi') || results[0];
    return upi ? { upi } : null;
  } catch { return null; }
}

async function findUpi(image, w, h) {
  const stopAt = performance.now() + SEARCH_MS;
  for (const v of views(w, h)) {
    await pause();
    if (performance.now() > stopAt) break;
    const hit = v === 'system'
      ? await systemScan(crop(image, 0, 0, w, h, 2000, 1))
      : scanForUpi(crop(image, v.x, v.y, v.w, v.h, v.longest, v.zoom), { channel: v.channel });
    if (hit) return hit.upi;
  }
  return { error: 'no-qr' };
}

/* ---------- Understand ---------- */

/** For showing on screen only. Drops control and direction characters that could disguise a name or ID. */
const clean = (s) => s.replace(/[^\P{C}\u200c\u200d]/gu, '').replace(/\s+/g, ' ').trim();
const percent = (s) => { try { return decodeURIComponent(s); } catch { return s; } };

/** Pulls out what we need to show. The payload itself stays as bytes and is never rebuilt from these. */
function readUpi(bytes) {
  let text;
  try { text = new TextDecoder('utf-8', { fatal: true, ignoreBOM: true }).decode(bytes); }
  catch { text = new TextDecoder('windows-1252').decode(bytes); }
  if (!/^upi:\/\/pay([/?#]|$)/i.test(text)) return { error: 'not-upi' };

  const query = text.includes('?') ? text.slice(text.indexOf('?') + 1).split('#')[0] : '';
  const fields = query.split('&').map((part) => {
    const eq = part.indexOf('=');
    return eq < 1 ? ['', ''] : [percent(part.slice(0, eq)).toLowerCase(), part.slice(eq + 1)];
  });
  const all = (key) => fields.filter(([k]) => k === key).map(([, v]) => v);

  const ids = [...new Set(all('pa').map((v) => clean(percent(v))).filter(Boolean))];
  if (!ids.length) return { error: 'no-id' };
  if (ids.length > 1) return { error: 'two-ids' }; // apps may disagree on which one gets the money
  const name = all('pn').map((v) => clean(percent(v.replace(/\+/g, ' ')))).find(Boolean) || '';
  const amount = all('am').map((v) => clean(percent(v))).find((v) => v && Number(v) !== 0) || '';
  return { bytes, id: ids[0], name, amount };
}

/* ---------- Draw ---------- */

const W = 1080, H = 2400, QUIET = 4;
const LOOKS = {
  auto: { ground: '#F5C400', edge: '#15130C' },
  night: { ground: '#0B0B0A', edge: '#F5C400' },
  plain: { ground: '#F2F0E8', edge: '#15130C' },
};
const FACE = 'Anek, "Noto Sans Tamil", "Noto Sans Devanagari", system-ui, sans-serif';

function encode(bytes) {
  // Hand the encoder our bytes untouched, one character per byte.
  qrcode.stringToBytes = (s) => Array.from(s, (c) => c.charCodeAt(0));
  const binary = Array.from(bytes, (b) => String.fromCharCode(b)).join('');
  const make = (level) => { const q = qrcode(0, level); q.addData(binary, 'Byte'); q.make(); return q; };
  let best = null;
  try { best = make('M'); } catch { /* too long for M */ }
  if (!best || best.getModuleCount() > 113) best = make('L');
  for (const level of ['M', 'Q', 'H']) { // more damage protection when it costs no extra size
    try { const q = make(level); if (q.getModuleCount() === best.getModuleCount()) best = q; } catch { break; }
  }
  return best;
}

function drawCode(g, code, x, y, px) {
  const n = code.getModuleCount();
  g.fillStyle = '#000';
  for (let r = 0; r < n; r++) for (let c = 0; c < n; c++) {
    if (code.isDark(r, c)) g.fillRect(x + (c + QUIET) * px, y + (r + QUIET) * px, px, px);
  }
}

/** Shrinks text to fit, then cuts it. UPI IDs are cut in the middle so the @bank part still shows. */
function fit(g, text, font, largest, smallest, room, middle) {
  let size = largest;
  g.font = font(size);
  const wide = g.measureText(text).width;
  if (wide > room) { size = Math.max(smallest, Math.floor(largest * room / wide)); g.font = font(size); }
  if (g.measureText(text).width <= room) return text;
  const chars = Array.from(text);
  for (let keep = chars.length - 1; keep > 1; keep--) {
    const tail = middle ? Math.floor(keep / 2) : 0;
    const cut = chars.slice(0, keep - tail).join('').replace(/[\s.,-]+$/, '') + '\u2026' + (tail ? chars.slice(-tail).join('') : '');
    if (g.measureText(cut).width <= room) return cut;
  }
  return '\u2026';
}

/**
 * Lock screen picture. The card sits from about 42% to 81% of the height: notifications cover the middle of a
 * real lock screen, and the fingerprint spot and shortcuts take the bottom. Android also zooms the picture by
 * about 7%, so the card stays well inside the side edges.
 */
function drawWallpaper(code, upi, look) {
  const c = document.createElement('canvas');
  c.width = W; c.height = H;
  const g = c.getContext('2d', { willReadFrequently: true });
  g.fillStyle = look.ground;
  g.fillRect(0, 0, W, H);

  const cells = code.getModuleCount() + QUIET * 2;
  let px = Math.floor(812 / cells);
  if (px * cells < 720) px++;
  const gap = 12; // keeps the rounded corners out of the code's white margin
  const side = Math.max(836, px * cells + gap * 2);
  const words = 128; // name and UPI ID, below the code's own white margin
  const tall = Math.max(948, px * cells + gap + words);
  const left = Math.round((W - side) / 2), top = Math.round(H * 0.42), bottom = top + tall;
  const box = (grow, radius, colour) => {
    g.fillStyle = colour;
    g.beginPath();
    g.roundRect(left - grow, top - grow, side + grow * 2, tall + grow * 2, radius);
    g.fill();
  };
  box(10, 47, look.edge);
  box(0, 37, '#fff');
  drawCode(g, code, left + Math.floor((side - px * cells) / 2), top + Math.floor((tall - words + gap - px * cells) / 2), px);

  g.fillStyle = '#15130C';
  g.textAlign = 'center';
  const room = side * 0.88, big = upi.name || upi.id;
  const bold = (s) => `700 ${s}px ${FACE}`;
  if ('fontStretch' in g) {
    g.fontStretch = 'semi-condensed';
    g.font = bold(48);
    if (g.measureText(big).width > room) g.fontStretch = 'condensed'; // narrower letters before cutting a name
  }
  g.fillText(fit(g, big, bold, 66, 48, room, !upi.name), W / 2, bottom - (upi.name ? 82 : 58));
  if (upi.name) {
    if ('fontStretch' in g) g.fontStretch = 'normal';
    g.fillText(fit(g, upi.id, (s) => `500 ${s}px ${FACE}`, 40, 30, room, true), W / 2, bottom - 36);
  }
  return c;
}

function drawSticker(code) {
  const cells = code.getModuleCount() + QUIET * 2, px = Math.max(8, Math.floor(1100 / cells));
  const c = document.createElement('canvas');
  c.width = c.height = cells * px;
  const g = c.getContext('2d', { willReadFrequently: true });
  g.fillStyle = '#fff';
  g.fillRect(0, 0, c.width, c.height);
  drawCode(g, code, 0, 0, px);
  return c;
}

/** The finished picture must read back as exactly the bytes we started with, or it is not offered. */
function mustMatch(canvas, bytes) {
  const back = scan(canvas, { invert: false }) || scan(crop(canvas, 0, 0, canvas.width, canvas.height, canvas.height / 2, 1), { invert: false });
  if (!back || back.bytes.length !== bytes.length || back.bytes.some((b, i) => b !== bytes[i])) throw new Error('mismatch');
}

const toPng = (canvas) => new Promise((ok, no) => canvas.toBlob((b) => (b ? ok(b) : no(new Error('png'))), 'image/png'));

/* ---------- Screens ---------- */

const ERRORS = {
  'no-qr': ['No QR in that image', 'Open your payment app and go to your own QR. Take a screenshot with the whole QR showing, then pick that one.'],
  'not-upi': ['That is not a UPI QR', 'We read the QR, but it does not take UPI payments. Open your payment app, show the QR passengers scan to pay you, and take a screenshot of that.'],
  'no-id': ['That QR has no UPI ID', 'Nobody can pay you with it. Open your payment app, show the QR passengers scan to pay you, and take a screenshot of that.'],
  'two-ids': ['That QR has two UPI IDs', 'We cannot tell who gets the money, so we stopped. Use the QR shown inside your own payment app.'],
  'bad-file': ['That image did not open', 'Pick a screenshot or a photo of your QR.'],
  mismatch: ['We could not copy that QR', 'We scanned the new picture and it did not match your QR, so we stopped. Try a clearer screenshot.'],
};

let current = null; // the UPI QR on screen
let made = {};      // look name -> { blob, url }
let look = 'auto';
let job = 0;        // guards against a second pick while the first is still being read

function show(step) {
  for (const s of document.querySelectorAll('.screen')) s.hidden = s.id !== step;
  scrollTo(0, 0);
  const heading = $(step).querySelector('h1,h2');
  if (heading) heading.focus({ preventScroll: true });
}
function go(step) {
  history.pushState({ step }, '');
  show(step);
}
function fail(kind) {
  const [title, text] = ERRORS[kind];
  $('error-title').textContent = title;
  $('error-text').textContent = text;
  go('error');
}

let picked = '';
function showPicked(file) {
  URL.revokeObjectURL(picked);
  picked = file ? URL.createObjectURL(file) : '';
  for (const img of document.querySelectorAll('.picked')) file ? (img.src = picked) : img.removeAttribute('src');
}

async function open(file) {
  const mine = ++job;
  $('busy-text').textContent = 'Looking for your QR';
  showPicked(file);
  show('busy');
  let image, upi;
  try {
    image = await createImageBitmap(file, { imageOrientation: 'from-image' });
  } catch {
    if (mine === job) { showPicked(null); fail('bad-file'); }
    return;
  }
  try { upi = await findUpi(image, image.width, image.height); }
  catch { upi = { error: 'no-qr' }; }
  finally { image.close(); }
  if (mine !== job) return;
  if (upi.error) return fail(upi.error);
  current = upi;
  confirmStep();
}

function confirmStep() {
  const { name, id, amount } = current;
  $('who').textContent = name || 'This QR has no name in it';
  $('who').classList.toggle('none', !name);
  $('upi').textContent = id;
  $('upi').classList.toggle('long', id.length > 32);
  if (amount) {
    const rupees = /^\d+(\.\d+)?$/.test(amount) ? '₹' + amount.replace(/\.0+$/, '') : amount.slice(0, 20);
    $('amount-title').textContent = `This QR has a fixed amount of\u00a0${rupees}`;
    $('amount-text').textContent = 'Every passenger who scans it will be asked for that amount. Use the plain QR from your app instead.';
  }
  $('amount').hidden = $('confirm-amount').hidden = !amount;
  $('confirm-plain').hidden = !!amount;
  $('confirm').classList.toggle('has-alert', !!amount);
  go('confirm');
}

async function make() {
  const mine = ++job, upi = current;
  $('busy-text').textContent = 'Making your picture';
  show('busy');
  for (const m of Object.values(made)) URL.revokeObjectURL(m.url);
  made = {};
  try {
    await Promise.all([document.fonts.load('700 66px Anek', upi.name + '₹'), document.fonts.load('500 40px Anek', upi.id)]);
    await document.fonts.ready;
    const code = encode(upi.bytes);
    const next = {};
    for (const [key, paint] of Object.entries(LOOKS)) {
      await pause();
      const canvas = drawWallpaper(code, upi, paint);
      mustMatch(canvas, upi.bytes);
      const blob = await toPng(canvas);
      next[key] = { blob, url: URL.createObjectURL(blob) };
      canvas.width = canvas.height = 0; // give the memory back on small phones
    }
    const sticker = drawSticker(code);
    mustMatch(sticker, upi.bytes);
    if (mine !== job) return;
    made = next;
    fillStickers(sticker.toDataURL('image/png'), upi);
  } catch {
    if (mine === job) fail('mismatch');
    return;
  }
  wear(look);
  const phone = $('phone');
  phone.classList.remove('fresh');
  await $('preview').decode().catch(() => {});
  phone.classList.add('fresh');
  $('share').hidden = !canShare();
  go('result');
}

function fillStickers(src, upi) {
  const sheet = $('stickers');
  sheet.replaceChildren();
  for (let i = 0; i < 6; i++) {
    const card = document.createElement('div'), img = new Image();
    card.className = 'sticker';
    img.src = src;
    img.alt = '';
    const big = document.createElement('b');
    big.textContent = upi.name || upi.id;
    card.append(img, big);
    if (upi.name) {
      const small = document.createElement('span');
      small.textContent = upi.id;
      card.append(small);
    }
    sheet.append(card);
  }
}

function wear(name) {
  look = name;
  $('preview').src = made[name].url;
  $('phone').classList.toggle('night', name === 'night');
}

const pngFile = () => new File([made[look].blob], `upi-qr-lock-screen-${look}.png`, { type: 'image/png' });
function canShare() {
  try { return !!navigator.canShare && navigator.canShare({ files: [pngFile()] }); } catch { return false; }
}
function save() {
  const a = document.createElement('a');
  a.href = made[look].url;
  a.download = pngFile().name;
  document.body.append(a);
  a.click();
  a.remove();
}

function tellTime() {
  const now = new Date();
  $('clock-time').textContent = now.toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit', hour12: true }).replace(/\s?[ap]\.?m\.?/i, '');
  $('clock-date').textContent = now.toLocaleDateString('en-IN', { weekday: 'short', day: 'numeric', month: 'short' });
}

/* ---------- Controls ---------- */

for (const b of document.querySelectorAll('[data-pick]')) b.addEventListener('click', () => $('file').click());
for (const b of document.querySelectorAll('[data-yes]')) b.addEventListener('click', make);
$('file').addEventListener('change', (e) => {
  const file = e.target.files[0];
  e.target.value = ''; // so picking the same image again still counts
  if (file) open(file);
});
for (const r of document.querySelectorAll('[name=look]')) r.addEventListener('change', () => wear(r.value));
$('save').addEventListener('click', () => { save(); go('saved'); });
$('again').addEventListener('click', save);
$('back').addEventListener('click', () => history.back());
$('share').addEventListener('click', () => {
  navigator.share({ files: [pngFile()] }).catch(() => { /* closed the share sheet */ });
});
$('print').addEventListener('click', () => print());

addEventListener('popstate', (e) => {
  job++; // leaving mid-search cancels it
  const step = (e.state && e.state.step) || 'start';
  const ready = step === 'start' || step === 'error' || (step === 'confirm' && current) || made[look];
  show(ready ? step : 'start');
});
history.replaceState({ step: 'start' }, '');
tellTime();
setInterval(tellTime, 10000);
})();
