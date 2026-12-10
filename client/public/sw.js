/* PetCare Service Worker.
 * Estrategia:
 *  - App shell (HTML/CSS/JS/íconos propios y de Bootstrap) precargado y servido desde caché → abre sin conexión.
 *  - /api/** NUNCA se guarda en Cache Storage: los expedientes no quedan en una caché accesible por URL.
 *    Los datos offline autorizados por el propietario viven en IndexedDB (ver js/offline-store.js).
 *  - Navegaciones: primero red; si no hay conexión, se responde con el shell en caché.
 *  - Actualización controlada: la nueva versión espera hasta que la persona pulse "Actualizar" (SKIP_WAITING).
 *  - Push: sin contenido; el aviso es genérico para no exponer datos médicos a servicios de terceros.
 */
const VERSION = '__BUILD_ID__';
const SHELL_CACHE = `petcare-shell-${VERSION}`;
// La lista la genera scripts/build.mjs con todos los archivos estáticos de dist/.
// eslint-disable-next-line no-undef
const PRECACHE = __PRECACHE__;

self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(SHELL_CACHE).then((cache) => cache.addAll(PRECACHE)));
});

self.addEventListener('activate', (event) => {
  event.waitUntil((async () => {
    const keys = await caches.keys();
    await Promise.all(keys.filter((k) => k.startsWith('petcare-') && k !== SHELL_CACHE).map((k) => caches.delete(k)));
    await self.clients.claim();
  })());
});

self.addEventListener('message', (event) => {
  if (event.data && event.data.type === 'SKIP_WAITING') self.skipWaiting();
  if (event.data && event.data.type === 'GET_VERSION') event.source.postMessage({ type: 'VERSION', version: VERSION });
});

self.addEventListener('fetch', (event) => {
  const req = event.request;
  if (req.method !== 'GET') return;
  const url = new URL(req.url);
  if (url.origin !== self.location.origin) return;
  if (url.pathname.startsWith('/api/')) return; // red directa, sin caché

  if (req.mode === 'navigate') {
    event.respondWith(fetch(req).catch(() => caches.match('/index.html', { cacheName: SHELL_CACHE })));
    return;
  }
  event.respondWith(caches.match(req, { cacheName: SHELL_CACHE, ignoreSearch: true }).then((hit) => hit || fetch(req)));
});

self.addEventListener('push', (event) => {
  event.waitUntil(self.registration.showNotification('PetCare', {
    body: 'Tienes recordatorios próximos para tus mascotas. Abre la app para verlos.',
    icon: '/icons/icon-192.png',
    badge: '/icons/badge-96.png',
    tag: 'petcare-reminders',
    renotify: false,
  }));
});

self.addEventListener('notificationclick', (event) => {
  event.notification.close();
  event.waitUntil((async () => {
    const all = await self.clients.matchAll({ type: 'window', includeUncontrolled: true });
    const existing = all.find((c) => new URL(c.url).origin === self.location.origin);
    if (existing) {
      await existing.focus();
      existing.navigate('/#/recordatorios');
    } else {
      await self.clients.openWindow('/#/recordatorios');
    }
  })());
});
