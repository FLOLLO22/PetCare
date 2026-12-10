// Almacenamiento offline en IndexedDB, SOLO con autorización explícita del propietario en este dispositivo.
// Se guarda únicamente: ficha básica de sus mascotas, carnet (vacunas y desparasitaciones) y recordatorios.
// No se guardan consultas, diagnósticos, tratamientos, documentos ni tokens. Todo se borra al cerrar sesión.
const DB = 'petcare-offline';
const STORE = 'snapshots';
const PREF_KEY = 'pc_offline_owner'; // {id, name}: no es un dato sensible ni una credencial

function open() {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB, 1);
    req.onupgradeneeded = () => req.result.createObjectStore(STORE);
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

async function tx(mode, fn) {
  const db = await open();
  return new Promise((resolve, reject) => {
    const t = db.transaction(STORE, mode);
    const result = fn(t.objectStore(STORE));
    t.oncomplete = () => { db.close(); resolve(result?.result); };
    t.onerror = () => { db.close(); reject(t.error); };
  });
}

export const offline = {
  enabledFor(userId) {
    try { return JSON.parse(localStorage.getItem(PREF_KEY))?.id === userId; } catch { return false; }
  },
  owner() {
    try { return JSON.parse(localStorage.getItem(PREF_KEY)); } catch { return null; }
  },
  async enable(user) {
    localStorage.setItem(PREF_KEY, JSON.stringify({ id: user.id, name: user.name }));
  },
  async disable() {
    localStorage.removeItem(PREF_KEY);
    try { await tx('readwrite', (s) => s.clear()); } catch { /* sin datos */ }
  },
  async save(userId, snapshot) {
    if (!this.enabledFor(userId)) return;
    await tx('readwrite', (s) => s.put({ ...snapshot, savedAt: new Date().toISOString() }, String(userId)));
  },
  async load(userId) {
    return tx('readonly', (s) => s.get(String(userId)));
  },
};
