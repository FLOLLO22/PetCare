import { test } from 'node:test';
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { readFileSync, existsSync } from 'node:fs';
import vm from 'node:vm';

const root = new URL('..', import.meta.url).pathname;
execFileSync('node', ['scripts/build.mjs'], { cwd: root });
const read = (p) => readFileSync(root + p, 'utf8');

test('el manifest cumple los requisitos de instalación', () => {
  const m = JSON.parse(read('dist/manifest.webmanifest'));
  assert.ok(m.name && m.short_name);
  assert.equal(m.display, 'standalone');
  assert.ok(m.start_url && m.scope);
  assert.ok(m.theme_color && m.background_color);
  const sizes = m.icons.map((i) => i.sizes);
  assert.ok(sizes.includes('192x192') && sizes.includes('512x512'));
  assert.ok(m.icons.some((i) => i.purpose === 'maskable'));
  m.icons.forEach((i) => assert.ok(existsSync(root + 'dist' + i.src), `falta ${i.src}`));
});

test('la precarga contiene el shell y nunca rutas de la API', () => {
  const sw = read('dist/sw.js');
  assert.ok(!sw.includes('__BUILD_ID__') && !sw.includes('__PRECACHE__'));
  const list = JSON.parse(sw.match(/const PRECACHE = (\[[\s\S]*?\]);/)[1]);
  for (const f of ['/', '/index.html', '/manifest.webmanifest', '/js/app.js', '/css/app.css', '/vendor/bootstrap.min.css', '/icons/icon-192.png']) {
    assert.ok(list.includes(f), `falta ${f} en la precarga`);
  }
  assert.ok(list.every((p) => !p.startsWith('/api')));
});

/** Ejecuta el Service Worker en un entorno simulado para comprobar la estrategia de caché. */
function loadSW() {
  const listeners = {};
  const stored = new Map();
  const ctx = {
    self: { addEventListener: (t, fn) => { listeners[t] = fn; }, location: { origin: 'https://petcare.test' }, registration: {}, clients: {} },
    caches: { match: async (req) => stored.get(typeof req === 'string' ? req : new URL(req.url).pathname) || null, open: async () => ({ addAll: async () => {} }), keys: async () => [] },
    fetch: async () => { throw new Error('offline'); },
    URL,
    console,
  };
  ctx.self.addEventListener.bind(ctx.self);
  vm.runInNewContext(read('dist/sw.js'), { ...ctx, addEventListener: ctx.self.addEventListener });
  return { listeners, stored, ctx };
}

function fetchEvent(url, mode = 'cors', method = 'GET') {
  const ev = { request: { url, method, mode }, responded: null, respondWith(p) { this.responded = p; } };
  return ev;
}

test('las peticiones a /api nunca pasan por la caché del Service Worker', () => {
  const { listeners } = loadSW();
  const ev = fetchEvent('https://petcare.test/api/pets/1/consultations');
  listeners.fetch(ev);
  assert.equal(ev.responded, null, 'la API debe ir directo a la red');
  const post = fetchEvent('https://petcare.test/api/pets', 'cors', 'POST');
  listeners.fetch(post);
  assert.equal(post.responded, null);
});

test('sin conexión, la navegación responde con el shell en caché', async () => {
  const { listeners, stored } = loadSW();
  stored.set('/index.html', 'SHELL');
  const ev = fetchEvent('https://petcare.test/', 'navigate');
  listeners.fetch(ev);
  assert.equal(await ev.responded, 'SHELL');
});

test('los recursos estáticos se sirven desde la caché', async () => {
  const { listeners, stored } = loadSW();
  stored.set('/css/app.css', 'CSS');
  const ev = fetchEvent('https://petcare.test/css/app.css');
  listeners.fetch(ev);
  assert.equal(await ev.responded, 'CSS');
});

test('la notificación push es genérica y no contiene datos de la mascota', async () => {
  const { listeners, ctx } = loadSW();
  let shown;
  ctx.self.registration.showNotification = async (title, opts) => { shown = { title, ...opts }; };
  let waited;
  listeners.push({ waitUntil: (p) => { waited = p; } });
  await waited;
  assert.equal(shown.title, 'PetCare');
  assert.match(shown.body, /recordatorios próximos/);
});
