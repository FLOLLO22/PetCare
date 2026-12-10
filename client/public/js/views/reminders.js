import { api } from '../api.js';
import { rerender, state } from '../session.js';
import { offlineSnapshot } from '../offline-sync.js';
import { REMINDER_TYPES, empty, errorBox, fmtDate, fmtDateTime, h, icon, isoToday, loading, toast } from '../ui.js';
import { pageHeader } from './common.js';
import { formModal } from './forms.js';

function item(r, actions) {
  const overdue = r.status === 'PENDING' && r.dueOn < isoToday();
  return h('li', { class: 'list-group-item d-flex justify-content-between align-items-center gap-2 flex-wrap' },
    h('div', {}, h('div', { class: 'fw-semibold' }, r.title),
      h('div', { class: 'small text-secondary' }, `${r.petName} · ${REMINDER_TYPES[r.type]}${r.automatic ? ' · automático' : ''}`)),
    h('div', { class: 'd-flex align-items-center gap-2' },
      h('span', { class: `badge ${overdue ? 'text-bg-danger' : 'text-bg-light'}` }, overdue ? 'Vencido · ' : '', fmtDate(r.dueOn)), actions));
}

export async function remindersView({ query, container }) {
  if (state.offlineMode) {
    const snap = await offlineSnapshot();
    return h('div', {}, pageHeader('Recordatorios', snap ? `Copia guardada el ${fmtDateTime(snap.savedAt)}` : ''),
      snap?.reminders.length ? h('ul', { class: 'list-group' }, snap.reminders.map((r) => item(r))) : empty('bell', 'Sin recordatorios guardados'));
  }
  const status = query.get('estado') || 'PENDING';
  container.replaceChildren(loading());
  let list;
  let pets;
  try { [list, pets] = await Promise.all([api.get('/reminders', { status }), api.get('/pets')]); } catch (e) { return errorBox(e, rerender); }
  const setStatus = async (r, s) => { try { await api.patch(`/reminders/${r.id}`, { status: s }); toast('Recordatorio actualizado'); rerender(); } catch (e) { toast(e.message, 'danger'); } };
  const add = () => formModal({
    title: 'Nuevo recordatorio',
    spec: [
      { name: 'petId', label: 'Mascota', type: 'select', required: true, options: Object.fromEntries(pets.map((p) => [p.id, p.name])) },
      { name: 'type', label: 'Tipo', type: 'select', required: true, options: REMINDER_TYPES, col: 'col-md-6' },
      { name: 'dueOn', label: 'Fecha', type: 'date', required: true, col: 'col-md-6' },
      { name: 'title', label: 'Recordatorio', required: true, maxlength: 150 },
    ],
    values: { type: 'OTHER', dueOn: isoToday(7) },
    submit: async (v) => { await api.post(`/pets/${v.petId}/reminders`, { title: v.title, dueOn: v.dueOn, type: v.type }); toast('Recordatorio creado'); rerender(); },
  });
  const tabs = { PENDING: 'Pendientes', DONE: 'Hechos', DISMISSED: 'Descartados' };
  return h('div', {},
    pageHeader('Recordatorios', 'Vacunas, desparasitaciones, citas y seguimientos', pets.length ? h('button', { class: 'btn btn-primary', onclick: add }, icon('plus-lg', 'me-1'), 'Nuevo') : null),
    h('ul', { class: 'nav nav-pills mb-3' }, Object.entries(tabs).map(([k, v]) => h('li', { class: 'nav-item' },
      h('a', { class: `nav-link ${k === status ? 'active' : ''}`, href: `#/recordatorios?estado=${k}` }, v)))),
    list.length ? h('ul', { class: 'list-group' }, list.map((r) => item(r, r.status === 'PENDING' ? [
      h('button', { class: 'btn btn-sm btn-outline-success', onclick: () => setStatus(r, 'DONE'), 'aria-label': `Marcar como hecho: ${r.title}` }, icon('check-lg')),
      h('button', { class: 'btn btn-sm btn-outline-secondary', onclick: () => setStatus(r, 'DISMISSED'), 'aria-label': `Descartar: ${r.title}` }, icon('x-lg'))]
      : h('button', { class: 'btn btn-sm btn-link', onclick: () => setStatus(r, 'PENDING') }, 'Reactivar'))))
      : empty('bell', 'No hay recordatorios en esta lista'),
    h('p', { class: 'small text-secondary mt-3' }, icon('info-circle', 'me-1'), 'Los recordatorios son informativos y no sustituyen las indicaciones del veterinario. Activa los avisos en ', h('a', { href: '#/perfil' }, 'tu perfil'), '.'));
}
