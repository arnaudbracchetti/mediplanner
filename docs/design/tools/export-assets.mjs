// Exporte chaque dessin de system/sprite.js en fichier SVG autonome dans docs/design/assets/.
// Usage : node docs/design/tools/export-assets.mjs
// Les fichiers produits s'importent dans Android Studio (Vector Asset > Local file).
// Ne pas modifier les SVG exportés à la main : modifier sprite.js puis relancer ce script.
import { createRequire } from 'node:module';
import { mkdirSync, writeFileSync, rmSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const require = createRequire(import.meta.url);
const { MP_SPRITE } = require(join(here, '../system/sprite.js'));
const out = join(here, '../assets');

const INK = '#16140F';
const FOLDERS = { i: 'icones', p: 'comprimes', d: 'gribouillis', m: 'mascottes' };
const MASCOT_NAMES = { caps: 'gelule', tab: 'comprime' };
const MOODS = ['attente', 'inquiete', 'contente'];

const clean = s => s
  .replace(/var\(--[a-z]+,(#[0-9A-Fa-f]{3,6})\)/g, '$1')
  .replace(/currentColor/g, INK)
  .replace(/\s+class="[^"]*"/g, '');

const svg = (viewBox, body) => {
  const [, , w, h] = viewBox.split(/\s+/);
  return `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${viewBox}" width="${w}" height="${h}">${clean(body).trim()}</svg>\n`;
};

rmSync(out, { recursive: true, force: true });
const symbols = Object.fromEntries([...MP_SPRITE.matchAll(/<symbol id="([a-z-]+)" viewBox="[^"]+">([\s\S]*?)<\/symbol>/g)].map(m => [m[1], m[2]]));
let n = 0;
for (const m of MP_SPRITE.matchAll(/<symbol id="([a-z])-([a-z-]+)" viewBox="([^"]+)">([\s\S]*?)<\/symbol>/g)) {
  const [, kind, name, viewBox, body] = m;
  const dir = join(out, FOLDERS[kind]);
  mkdirSync(dir, { recursive: true });
  if (kind === 'm') {
    if (MOODS.some(mood => name.endsWith('-' + mood))) continue; // visages : combinés au corps ci-dessous
    for (const mood of MOODS) {
      writeFileSync(join(dir, `${MASCOT_NAMES[name] ?? name}-${mood}.svg`), svg(viewBox, body + symbols[`m-${name}-${mood}`]));
      n++;
    }
  } else {
    writeFileSync(join(dir, `${name}.svg`), svg(viewBox, body));
    n++;
  }
}
console.log(`${n} fichiers SVG écrits dans ${out}`);
