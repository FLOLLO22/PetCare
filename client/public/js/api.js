// Cliente HTTP. El token de acceso vive SOLO en memoria; el refresh está en una cookie HttpOnly
// (inaccesible para JavaScript). No se guarda ningún token en localStorage ni en IndexedDB.
let accessToken = null;
let refreshing = null;
let onExpired = () => {};

export class ApiError extends Error {
  constructor(message, status, fields) {
    super(message);
    this.status = status;
    this.fields = fields || null;
  }
}

export const isNetworkError = (e) => e instanceof ApiError && e.status === 0;

export function setToken(t) { accessToken = t; }
export function onSessionExpired(fn) { onExpired = fn; }

async function parse(res) {
  try { return JSON.parse(await res.text()); } catch { return null; }
}

export function refreshSession() {
  if (!refreshing) {
    refreshing = fetch('/api/auth/refresh', { method: 'POST', credentials: 'same-origin' })
      .then(async (res) => {
        const body = await parse(res);
        if (!res.ok || !body?.data) throw new ApiError('Sesión expirada', res.status);
        accessToken = body.data.accessToken;
        return body.data;
      }, () => { throw new ApiError('Sin conexión', 0); })
      .finally(() => { refreshing = null; });
  }
  return refreshing;
}

async function send(path, { method = 'GET', body, form, params, raw = false, retry = true } = {}) {
  const url = new URL('/api' + path, location.origin);
  Object.entries(params || {}).forEach(([k, v]) => v !== undefined && v !== null && v !== '' && url.searchParams.set(k, v));
  const headers = {};
  if (!raw) headers.Accept = 'application/json';
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  if (accessToken) headers.Authorization = `Bearer ${accessToken}`;
  let res;
  try {
    res = await fetch(url, { method, headers, credentials: 'same-origin', cache: 'no-store',
      body: form || (body !== undefined ? JSON.stringify(body) : undefined) });
  } catch {
    throw new ApiError('Sin conexión con el servidor', 0);
  }
  if (res.status === 401 && retry && !path.startsWith('/auth/')) {
    try {
      await refreshSession();
    } catch (e) {
      if (!isNetworkError(e)) { accessToken = null; onExpired(); }
      throw new ApiError('Tu sesión expiró. Inicia sesión de nuevo.', 401);
    }
    return send(path, { method, body, form, params, raw, retry: false });
  }
  if (raw) {
    if (!res.ok) throw new ApiError((await parse(res))?.message || 'No se pudo descargar', res.status);
    return res.blob();
  }
  const payload = await parse(res);
  if (!res.ok || payload?.error) {
    const fields = payload?.data && typeof payload.data === 'object' && !Array.isArray(payload.data) ? payload.data : null;
    throw new ApiError(payload?.message || 'Ocurrió un error inesperado', res.status, fields);
  }
  return payload?.data;
}

export const api = {
  get: (p, params) => send(p, { params }),
  post: (p, body) => send(p, { method: 'POST', body: body ?? {} }),
  put: (p, body, params) => send(p, { method: 'PUT', body, params }),
  patch: (p, body, params) => send(p, { method: 'PATCH', body, params }),
  del: (p) => send(p, { method: 'DELETE' }),
  upload: (p, form) => send(p, { method: 'POST', form }),
  blob: (p) => send(p, { raw: true }),
};
