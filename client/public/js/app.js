// Punto de entrada: sesión, enrutador por hash, estado de conexión, Service Worker e instalación.
import { isNetworkError, onSessionExpired, refreshSession } from './api.js';
import { logout, startSession, state } from './session.js';
import { offline } from './offline-store.js';
import { h, icon, mount, toast } from './ui.js';
import { routes } from './routes.js';

const app = document.getElementById('app');

onSessionExpired(() => { state.user = null; location.hash = '#/login'; });

// ---------------- Conexión ----------------
function connectionBanner() {
  if (state.online && !state.offlineMode) return null;
  const owner = offline.owner();
  return h('div', { class: 'conn-banner alert alert-warning rounded-0 mb-0 py-2 small d-flex justify-content-between align-items-center', role: 'status' },
    h('span', {}, icon('wifi-off', 'me-2'), state.offlineMode
      ? `Sin conexión · mostrando datos guardados en este dispositivo${owner ? ' de ' + owner.name : ''}. Solo lectura.`
      : 'Sin conexión. Algunas funciones no están disponibles.'),
    state.online ? h('button', { class: 'btn btn-sm btn-outline-dark', onclick: () => location.reload() }, 'Reconectar') : null);
}

window.addEventListener('online', async () => {
  state.online = true;
  toast('Conexión restablecida. Sincronizando…', 'info');
  if (state.offlineMode) {
    try {
      const s = await refreshSession();
      await startSession(s);
    } catch { state.offlineMode = false; location.hash = '#/login'; }
  }
  render();
});
window.addEventListener('offline', () => { state.online = false; render(); });

// ---------------- Layout ----------------
function navLinks() {
  const u = state.user;
  const links = [
    { href: '#/', label: 'Inicio', icon: 'house' },
    { href: '#/mascotas', label: 'Mascotas', icon: 'heart' },
    { href: '#/recordatorios', label: 'Recordatorios', icon: 'bell' },
  ];
  if (!state.offlineMode && u) {
    if (u.vetStatus === 'VERIFIED' && u.clinics.some((c) => c.role === 'VET')) links.push({ href: '#/pacientes', label: 'Pacientes', icon: 'clipboard2-pulse' });
    if (u.clinics.some((c) => c.role === 'CLINIC_ADMIN')) links.push({ href: '#/clinica', label: 'Mi clínica', icon: 'hospital' });
    if (u.role === 'PLATFORM_ADMIN') links.push({ href: '#/admin', label: 'Plataforma', icon: 'gear' });
  }
  return links;
}

function layout(content, path) {
  const links = navLinks();
  const isActive = (href) => (href === '#/' ? path === '/' : ('#' + path).startsWith(href));
  const menu = h('div', { class: 'collapse navbar-collapse', id: 'menu' },
    h('ul', { class: 'navbar-nav me-auto' }, links.map((l) => h('li', { class: 'nav-item' },
      h('a', { class: `nav-link ${isActive(l.href) ? 'active' : ''}`, href: l.href, 'aria-current': isActive(l.href) ? 'page' : null }, icon(l.icon, 'me-1'), l.label)))),
    h('div', { class: 'd-flex align-items-center gap-2' },
      state.installPrompt ? h('button', { class: 'btn btn-sm btn-light', onclick: install }, icon('download', 'me-1'), 'Instalar app') : null,
      !state.offlineMode ? h('a', { class: 'nav-link text-white small', href: '#/perfil' }, icon('person-circle', 'me-1'), state.user?.name) : null,
      !state.offlineMode ? h('button', { class: 'btn btn-sm btn-outline-light', onclick: logout }, 'Salir') : null));
  const toggler = h('button', { class: 'navbar-toggler', type: 'button', 'aria-controls': 'menu', 'aria-expanded': 'false', 'aria-label': 'Abrir menú',
    onclick: (e) => { menu.classList.toggle('show'); e.currentTarget.setAttribute('aria-expanded', String(menu.classList.contains('show'))); } },
  h('span', { class: 'navbar-toggler-icon' }));
  const statusDot = h('span', { class: `badge ${state.online ? 'text-bg-success' : 'text-bg-warning'} ms-2`, title: state.online ? 'En línea' : 'Sin conexión' },
    icon(state.online ? 'wifi' : 'wifi-off'), h('span', { class: 'visually-hidden' }, state.online ? 'En línea' : 'Sin conexión'));
  const bottom = h('nav', { class: 'bottom-nav bg-white border-top d-flex d-md-none', 'aria-label': 'Navegación inferior' },
    links.slice(0, 4).map((l) => h('a', { href: l.href, class: isActive(l.href) ? 'active' : '' }, icon(l.icon), l.label)));
  return [
    h('a', { href: '#main', class: 'visually-hidden-focusable' }, 'Saltar al contenido'),
    h('nav', { class: 'navbar navbar-expand-md navbar-dark bg-brand sticky-top' },
      h('div', { class: 'container-fluid' }, h('a', { class: 'navbar-brand fw-bold', href: '#/' }, icon('heart-pulse', 'me-2'), 'PetCare', statusDot), toggler, menu)),
    connectionBanner(),
    updateBanner(),
    h('main', { id: 'main', class: 'container-xl py-3 with-bottom-nav', tabindex: '-1' }, content),
    bottom,
  ];
}

function updateBanner() {
  if (!state.swWaiting) return null;
  return h('div', { class: 'alert alert-info rounded-0 mb-0 py-2 small d-flex justify-content-between align-items-center no-print', role: 'status' },
    h('span', {}, icon('arrow-repeat', 'me-2'), 'Hay una nueva versión de PetCare disponible.'),
    h('button', { class: 'btn btn-sm btn-primary', onclick: () => { state.updateRequested = true; state.swWaiting.postMessage({ type: 'SKIP_WAITING' }); } }, 'Actualizar'));
}

// ---------------- Enrutador ----------------
function match(path) {
  for (const r of routes) {
    const m = path.match(r.pattern);
    if (m) return { route: r, params: m.groups || {} };
  }
  return null;
}

let renderSeq = 0;

export async function render() {
  if (!state.booted) return; // la sesión aún se está recuperando; boot() dibujará la ruta actual
  const seq = ++renderSeq; // si llega otra navegación mientras esta carga, se descarta la anterior
  const hash = location.hash.slice(1) || '/';
  const [path, query = ''] = hash.split('?');
  const found = match(path);
  const params = new URLSearchParams(query);
  if (!found) { mount(app, ...layout(h('p', {}, 'Página no encontrada'), path)); return; }
  const { route } = found;
  if (route.public) { mount(app, await route.view({ ...found.params, query: params })); return; }
  if (!state.user && !state.offlineMode) { location.hash = '#/login'; return; }
  if (state.offlineMode && !route.offline) {
    mount(app, ...layout(h('div', { class: 'alert alert-secondary' }, icon('wifi-off', 'me-2'),
      'Esta sección requiere conexión. Sin conexión puedes consultar tus mascotas y su carnet guardados.'), path));
    return;
  }
  const container = h('div');
  mount(app, ...layout(container, path));
  try {
    const content = await route.view({ ...found.params, query: params, container });
    if (seq !== renderSeq) return;
    if (content) mount(container, content);
  } catch (e) {
    if (seq !== renderSeq) return;
    mount(container, h('div', { class: 'alert alert-danger' }, e.message || 'Error al cargar la pantalla'));
  }
  document.getElementById('main')?.focus({ preventScroll: true });
}

window.addEventListener('hashchange', () => { window.scrollTo(0, 0); render(); });

// ---------------- PWA: Service Worker e instalación ----------------
async function registerSW() {
  if (!('serviceWorker' in navigator)) return;
  try {
    const reg = await navigator.serviceWorker.register('/sw.js', { scope: '/' });
    const track = (sw) => sw && sw.addEventListener('statechange', () => {
      if (sw.state === 'installed' && navigator.serviceWorker.controller) { state.swWaiting = sw; render(); }
    });
    if (reg.waiting && navigator.serviceWorker.controller) { state.swWaiting = reg.waiting; }
    reg.addEventListener('updatefound', () => track(reg.installing));
    // Solo se recarga cuando la persona aceptó actualizar; la primera instalación (clients.claim) no interrumpe nada.
    navigator.serviceWorker.addEventListener('controllerchange', () => {
      if (state.updateRequested) { state.updateRequested = false; location.reload(); }
    });
    setInterval(() => reg.update().catch(() => {}), 60 * 60 * 1000);
  } catch (e) {
    console.warn('Service Worker no registrado', e.message);
  }
}

window.addEventListener('beforeinstallprompt', (e) => { e.preventDefault(); state.installPrompt = e; render(); });
window.addEventListener('appinstalled', () => { state.installPrompt = null; toast('PetCare se instaló en tu dispositivo'); render(); });
async function install() {
  const p = state.installPrompt;
  if (!p) return;
  p.prompt();
  await p.userChoice;
  state.installPrompt = null;
  render();
}

// ---------------- Arranque ----------------
async function boot() {
  registerSW();
  const hash = location.hash.slice(1) || '/';
  if (!hash.startsWith('/p/')) {
    try {
      await startSession(await refreshSession());
    } catch (e) {
      // Sin red y con datos autorizados en el dispositivo: modo offline de solo lectura.
      if (isNetworkError(e) && offline.owner()) state.offlineMode = true;
    }
  }
  state.booted = true;
  document.getElementById('splash').remove();
  app.hidden = false;
  render();
}
boot();
