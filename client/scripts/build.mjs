// Construye dist/: copia la app, las dependencias de terceros (sin CDN, para que funcionen offline)
// y genera la lista de precarga del Service Worker con un identificador de versión único.
import { cpSync, mkdirSync, readFileSync, readdirSync, rmSync, statSync, writeFileSync } from 'node:fs';
import { join, relative } from 'node:path';

const root = new URL('..', import.meta.url).pathname;
const dist = join(root, 'dist');
const nm = join(root, 'node_modules');

rmSync(dist, { recursive: true, force: true });
cpSync(join(root, 'public'), dist, { recursive: true });
mkdirSync(join(dist, 'vendor', 'fonts'), { recursive: true });
cpSync(join(nm, 'bootstrap/dist/css/bootstrap.min.css'), join(dist, 'vendor/bootstrap.min.css'));
cpSync(join(nm, 'bootstrap-icons/font/bootstrap-icons.min.css'), join(dist, 'vendor/bootstrap-icons.min.css'));
cpSync(join(nm, 'bootstrap-icons/font/fonts/bootstrap-icons.woff2'), join(dist, 'vendor/fonts/bootstrap-icons.woff2'));
cpSync(join(nm, 'bootstrap-icons/font/fonts/bootstrap-icons.woff'), join(dist, 'vendor/fonts/bootstrap-icons.woff'));
cpSync(join(nm, 'qrcode-generator/dist/qrcode.mjs'), join(dist, 'vendor/qrcode.mjs'));

const walk = (dir) => readdirSync(dir).flatMap((f) => {
  const p = join(dir, f);
  return statSync(p).isDirectory() ? walk(p) : [p];
});
// Solo el "app shell" estático; nunca respuestas de la API ni datos de usuarios.
const precache = walk(dist)
  .map((p) => '/' + relative(dist, p).split('\\').join('/'))
  .filter((p) => !['/sw.js', '/vendor/fonts/bootstrap-icons.woff'].includes(p))
  .sort();
const buildId = new Date().toISOString().replace(/[-:.TZ]/g, '').slice(0, 14);
const swPath = join(dist, 'sw.js');
writeFileSync(swPath, readFileSync(swPath, 'utf8')
  .replace('__BUILD_ID__', buildId)
  .replace('__PRECACHE__', JSON.stringify(['/', ...precache], null, 2)));
writeFileSync(join(dist, 'version.json'), JSON.stringify({ build: buildId }));
console.log(`dist/ generado · versión ${buildId} · ${precache.length} archivos en precarga`);
