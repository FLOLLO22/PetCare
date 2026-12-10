import { api } from '../api.js';
import { reloadUser, rerender, state, logout } from '../session.js';
import { offline } from '../offline-store.js';
import { syncOffline } from '../offline-sync.js';
import { errorBox, field, fmtDateTime, formValues, h, icon, loading, toast } from '../ui.js';
import { pageHeader, sectionCard } from './common.js';

const PASSWORD = /^(?=.*[A-Za-z])(?=.*\d).{8,72}$/;

function urlBase64ToUint8Array(base64) {
  const padding = '='.repeat((4 - (base64.length % 4)) % 4);
  const raw = atob((base64 + padding).replace(/-/g, '+').replace(/_/g, '/'));
  return Uint8Array.from([...raw].map((c) => c.charCodeAt(0)));
}

async function pushCard() {
  const box = h('div');
  const supported = 'serviceWorker' in navigator && 'PushManager' in window && 'Notification' in window;
  if (!supported) {
    box.append(h('p', { class: 'small mb-0' }, 'Este navegador no admite notificaciones push. En iPhone/iPad funcionan solo si instalas PetCare en la pantalla de inicio (iOS 16.4 o posterior).'));
    return sectionCard('Notificaciones', box);
  }
  const [{ enabled, publicKey }, reg] = await Promise.all([api.get('/push/public-key'), navigator.serviceWorker.ready]);
  const sub = await reg.pushManager.getSubscription();
  const permission = Notification.permission;
  const explain = h('p', { class: 'small text-secondary' }, 'Recibirás un aviso genérico ("tienes recordatorios próximos") unos días antes de cada vencimiento. ',
    'El aviso no incluye datos de tus mascotas ni información médica.');
  if (!enabled) {
    box.append(explain, h('div', { class: 'alert alert-secondary small mb-0' }, 'El servidor no tiene configuradas las notificaciones push.'));
  } else if (permission === 'denied') {
    box.append(explain, h('div', { class: 'alert alert-warning small mb-0' }, 'Bloqueaste las notificaciones para este sitio. Puedes cambiarlo en la configuración del navegador.'));
  } else if (sub) {
    box.append(explain, h('p', { class: 'small' }, icon('check-circle', 'me-1 text-success'), 'Activas en este dispositivo.'),
      h('div', { class: 'd-flex gap-2' },
        h('button', { class: 'btn btn-sm btn-outline-primary', onclick: async () => { const r = await api.post('/push/test'); toast(r.sent ? 'Aviso de prueba enviado' : 'No se pudo enviar el aviso', r.sent ? 'success' : 'warning'); } }, 'Enviar prueba'),
        h('button', { class: 'btn btn-sm btn-outline-danger', onclick: async () => {
          await api.post('/push/unsubscribe', { endpoint: sub.endpoint }).catch(() => {});
          await sub.unsubscribe();
          toast('Notificaciones desactivadas'); rerender();
        } }, 'Desactivar')));
  } else {
    box.append(explain, h('button', { class: 'btn btn-primary btn-sm', onclick: async () => {
      // Consentimiento explícito: el permiso solo se pide al pulsar este botón.
      const result = await Notification.requestPermission();
      if (result !== 'granted') return toast('No se concedió el permiso', 'warning');
      try {
        const s = await reg.pushManager.subscribe({ userVisibleOnly: true, applicationServerKey: urlBase64ToUint8Array(publicKey) });
        const json = s.toJSON();
        await api.post('/push/subscriptions', { endpoint: json.endpoint, p256dh: json.keys.p256dh, auth: json.keys.auth });
        toast('Notificaciones activadas'); rerender();
      } catch (e) { toast(e.message || 'No se pudo activar', 'danger'); }
    } }, icon('bell', 'me-1'), 'Activar notificaciones'));
  }
  return sectionCard('Notificaciones', box);
}

async function offlineCard() {
  const u = state.user;
  const enabled = offline.enabledFor(u.id);
  const snap = enabled ? await offline.load(u.id) : null;
  return sectionCard('Consulta sin conexión en este dispositivo',
    h('p', { class: 'small text-secondary' }, 'Si lo activas, se guardará en este dispositivo una copia de solo lectura de la ficha básica de tus mascotas, su carnet (vacunas y desparasitaciones) y tus recordatorios. ',
      'No se guardan consultas, diagnósticos, tratamientos ni documentos. La copia se borra al cerrar sesión. Actívalo solo en dispositivos personales.'),
    enabled ? h('p', { class: 'small' }, icon('check-circle', 'me-1 text-success'), snap ? `Copia actualizada el ${fmtDateTime(snap.savedAt)}` : 'Activado') : null,
    h('div', { class: 'd-flex gap-2 flex-wrap' },
      enabled ? h('button', { class: 'btn btn-sm btn-outline-primary', onclick: async () => { await syncOffline(); toast('Copia actualizada'); rerender(); } }, 'Actualizar copia') : null,
      h('button', { class: `btn btn-sm ${enabled ? 'btn-outline-danger' : 'btn-primary'}`, onclick: async () => {
        if (enabled) { await offline.disable(); toast('Se borró la copia del dispositivo'); } else { await offline.enable(u); await syncOffline(); toast('Copia guardada para consulta sin conexión'); }
        rerender();
      } }, enabled ? 'Desactivar y borrar copia' : 'Activar en este dispositivo')));
}

export async function profileView({ container }) {
  container.replaceChildren(loading());
  let p;
  try { p = await reloadUser(); } catch (e) { return errorBox(e); }
  const u = state.user;
  const msg = h('div');
  const dataForm = h('form', { novalidate: true },
    field({ id: 'pname', label: 'Nombre', input: h('input', { id: 'pname', name: 'name', class: 'form-control', maxlength: 120, value: u.name }) }),
    field({ id: 'pphone', label: 'Teléfono (opcional)', hint: 'Solo lo ven las clínicas con las que compartas el expediente.', input: h('input', { id: 'pphone', name: 'phone', type: 'tel', class: 'form-control', maxlength: 30, value: p.phone || '' }) }),
    h('button', { class: 'btn btn-primary btn-sm' }, 'Guardar'));
  dataForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    const v = formValues(dataForm);
    if (!v.name) return msg.replaceChildren(errorBox(new Error('El nombre es obligatorio')));
    if (v.phone && !/^[0-9+()\-\s]*$/.test(v.phone)) return msg.replaceChildren(errorBox(new Error('Teléfono inválido')));
    try { await api.put('/profile', { name: v.name, phone: v.phone || null }); toast('Perfil actualizado'); rerender(); } catch (err) { msg.replaceChildren(errorBox(err)); }
  });
  const pwForm = h('form', { novalidate: true },
    field({ id: 'cur', label: 'Contraseña actual', input: h('input', { id: 'cur', name: 'currentPassword', type: 'password', autocomplete: 'current-password', class: 'form-control' }) }),
    field({ id: 'new', label: 'Nueva contraseña', hint: 'Mínimo 8 caracteres, con letras y números', input: h('input', { id: 'new', name: 'newPassword', type: 'password', autocomplete: 'new-password', class: 'form-control' }) }),
    h('button', { class: 'btn btn-outline-primary btn-sm' }, 'Cambiar contraseña'));
  pwForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    const v = formValues(pwForm);
    if (!PASSWORD.test(v.newPassword)) return msg.replaceChildren(errorBox(new Error('La nueva contraseña debe tener 8+ caracteres con letras y números')));
    try { await api.put('/profile/password', v); toast('Contraseña actualizada. Inicia sesión de nuevo.'); await logout(); } catch (err) { msg.replaceChildren(errorBox(err)); }
  });
  const vetStatus = { PENDING: ['En revisión', 'warning'], VERIFIED: ['Verificada', 'success'], REJECTED: ['Rechazada', 'danger'] }[u.vetStatus];
  const vetForm = h('form', { novalidate: true },
    field({ id: 'lic', label: 'Cédula profesional', input: h('input', { id: 'lic', name: 'licenseNumber', class: 'form-control', maxlength: 40, value: p.licenseNumber || '' }) }),
    field({ id: 'spec', label: 'Especialidad (opcional)', input: h('input', { id: 'spec', name: 'specialty', class: 'form-control', maxlength: 120, value: p.specialty || '' }) }),
    h('button', { class: 'btn btn-outline-primary btn-sm' }, u.vetStatus ? 'Actualizar solicitud' : 'Solicitar perfil profesional'));
  vetForm.addEventListener('submit', async (e) => {
    e.preventDefault();
    const v = formValues(vetForm);
    if (!/^[A-Za-z0-9-]+$/.test(v.licenseNumber)) return msg.replaceChildren(errorBox(new Error('Escribe una cédula válida (letras, números y guiones)')));
    try { await api.post('/profile/vet', { licenseNumber: v.licenseNumber, specialty: v.specialty || null }); toast('Solicitud enviada a revisión'); rerender(); } catch (err) { msg.replaceChildren(errorBox(err)); }
  });
  const [push, off] = await Promise.all([pushCard().catch((e) => sectionCard('Notificaciones', errorBox(e))), offlineCard()]);
  return h('div', {}, pageHeader('Mi perfil', u.email), msg,
    h('div', { class: 'row g-3' },
      h('div', { class: 'col-lg-6' }, sectionCard('Datos', dataForm), sectionCard('Seguridad', pwForm), push),
      h('div', { class: 'col-lg-6' }, off,
        u.vetStatus !== 'VERIFIED' ? sectionCard('¿Eres veterinario?', h('p', { class: 'small text-secondary' }, 'Solicita tu perfil profesional. La administración verificará tu cédula; después una clínica podrá agregarte.'),
          vetStatus ? h('p', {}, 'Estado: ', h('span', { class: `badge text-bg-${vetStatus[1]}` }, vetStatus[0])) : null, vetForm)
          : sectionCard('Perfil profesional', h('p', { class: 'mb-1' }, h('span', { class: 'badge text-bg-success' }, 'Cédula verificada'), ` ${p.licenseNumber}`),
            h('p', { class: 'small mb-0' }, u.clinics.length ? `Clínicas: ${u.clinics.map((c) => c.clinicName).join(', ')}` : 'Aún no perteneces a una clínica.')),
        sectionCard('Instalar la app', h('p', { class: 'small mb-0' }, 'En Android/Chrome usa el botón "Instalar app" de la barra superior. En iPhone: Compartir → "Agregar a pantalla de inicio".')))));
}
