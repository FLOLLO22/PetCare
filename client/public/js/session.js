// Estado de sesión compartido por todas las vistas (en memoria; nada sensible se persiste).
import { api, setToken } from './api.js';
import { offline } from './offline-store.js';

export const state = { user: null, online: navigator.onLine, offlineMode: false, installPrompt: null, swWaiting: null };

export function startSession(session) {
  setToken(session.accessToken);
  state.user = session.user;
  state.offlineMode = false;
}

export async function reloadUser() {
  const p = await api.get('/profile');
  state.user = p.session;
  return p;
}

export async function logout() {
  try { await api.post('/auth/logout'); } catch { /* sin conexión: se limpia igual */ }
  setToken(null);
  state.user = null;
  await offline.disable(); // borra los datos guardados en el dispositivo
  location.hash = '#/login';
}

/** Vuelve a dibujar la pantalla actual. */
export function rerender() {
  window.dispatchEvent(new HashChangeEvent('hashchange'));
}

export const isVet = () => state.user?.vetStatus === 'VERIFIED' && state.user.clinics.some((c) => c.role === 'VET');
