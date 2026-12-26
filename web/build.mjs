// Puts everything in src/ into one index.html. Run: node build.mjs
// The policy lists the hash of each script and style, so editing index.html by hand stops them running.
import { createHash } from 'node:crypto';
import { readFileSync, writeFileSync } from 'node:fs';

const src = new URL('./src/', import.meta.url);
const text = (p) => readFileSync(new URL(p, src), 'utf8');
const hash = (s) => `'sha256-${createHash('sha256').update(s).digest('base64')}'`;

const font = readFileSync(new URL('vendor/anek-latin-subset.woff2', src)).toString('base64');
const css = text('style.css').replace('%FONT%', () => `data:font/woff2;base64,${font}`);
const scripts = { JSQR: text('vendor/jsQR.js'), QRCODE: text('vendor/qrcode.js'), APP: text('app.js') };
for (const [name, code] of Object.entries(scripts)) {
  if (/<\/script|<!--/i.test(code)) throw new Error(`${name} would break out of its script tag`);
}
const csp = [
  "default-src 'none'",
  "connect-src 'none'",
  `script-src ${Object.values(scripts).map(hash).join(' ')}`,
  `style-src ${hash(css)}`,
  'img-src blob: data:',
  'font-src data:',
  "form-action 'none'",
  "base-uri 'none'",
].join('; ');
const licences = [
  'jsQR: Apache License 2.0', text('vendor/jsQR.LICENSE.txt'),
  'Anek Latin: SIL Open Font License 1.1', text('vendor/anek-latin.OFL.txt'),
].join('\n\n');
if (licences.includes('-->')) throw new Error('licence text would close its comment');

const parts = { CSP: csp, CSS: css, ...scripts, LICENCES: licences };
const html = text('page.html').replace(/%(CSP|CSS|JSQR|QRCODE|APP|LICENCES)%/g, (_, key) => parts[key]);
writeFileSync(new URL('./index.html', import.meta.url), html);
console.log(`index.html ${(html.length / 1024).toFixed(0)} KB`);
