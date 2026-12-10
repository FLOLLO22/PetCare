import { api } from '../api.js';
import { state } from '../session.js';
import { offlineSnapshot } from '../offline-sync.js';
import { REMINDER_TYPES, empty, errorBox, fmtDate, fmtDateTime, h, icon, isoToday, loading } from '../ui.js';
import { pageHeader, sectionCard } from './common.js';

function reminderItem(r) {
  const overdue = r.dueOn < isoToday();
  return h('li', { class: 'list-group-item d-flex justify-content-between align-items-center px-0' },
    h('div', {}, h('div', { class: 'fw-semibold' }, r.title), h('div', { class: 'small text-secondary' }, `${r.petName} · ${REMINDER_TYPES[r.type]}`)),
    h('span', { class: `badge ${overdue ? 'text-bg-danger' : 'text-bg-light'}` }, overdue ? 'Vencido · ' : '', fmtDate(r.dueOn)));
}

export async function homeView({ container }) {
  if (state.offlineMode) {
    const snap = await offlineSnapshot();
    return h('div', {}, pageHeader('Inicio', snap ? `Datos guardados el ${fmtDateTime(snap.savedAt)}` : ''),
      snap ? sectionCard('Próximos recordatorios', snap.reminders.length
        ? h('ul', { class: 'list-group list-group-flush' }, snap.reminders.slice(0, 8).map(reminderItem))
        : h('p', { class: 'small text-secondary mb-0' }, 'Sin recordatorios guardados.')) : empty('wifi-off', 'No hay datos guardados en este dispositivo'),
      h('a', { class: 'btn btn-outline-primary', href: '#/mascotas' }, 'Ver mis mascotas'));
  }
  container.replaceChildren(loading());
  try {
    const d = await api.get('/dashboard');
    const firstName = state.user.name.split(' ')[0];
    return h('div', {},
      pageHeader(`Hola, ${firstName}`, 'Resumen de tus mascotas', h('a', { class: 'btn btn-primary', href: '#/mascotas/nueva' }, icon('plus-lg', 'me-1'), 'Agregar mascota')),
      h('div', { class: 'row g-3 mb-3' },
        h('div', { class: 'col-6 col-lg-3' }, h('a', { href: '#/mascotas', class: 'text-decoration-none text-reset' }, h('div', { class: 'card h-100' }, h('div', { class: 'card-body' },
          h('div', { class: 'small text-secondary' }, 'Mascotas'), h('div', { class: 'fs-3 fw-bold' }, d.pets))))),
        h('div', { class: 'col-6 col-lg-3' }, h('a', { href: '#/recordatorios', class: 'text-decoration-none text-reset' }, h('div', { class: 'card h-100' }, h('div', { class: 'card-body' },
          h('div', { class: 'small text-secondary' }, 'Recordatorios vencidos'), h('div', { class: `fs-3 fw-bold ${d.overdueReminders ? 'text-danger' : ''}` }, d.overdueReminders)))))),
      h('div', { class: 'row g-3' },
        h('div', { class: 'col-lg-6' }, sectionCard('Próximos recordatorios (30 días)', d.upcomingReminders.length
          ? h('ul', { class: 'list-group list-group-flush' }, d.upcomingReminders.map(reminderItem))
          : h('p', { class: 'small text-secondary mb-0' }, 'No tienes recordatorios próximos.'),
        h('a', { href: '#/recordatorios', class: 'small' }, 'Ver todos'))),
        h('div', { class: 'col-lg-6' }, sectionCard('Próximas citas', d.upcomingAppointments.length
          ? h('ul', { class: 'list-group list-group-flush' }, d.upcomingAppointments.map((a) => h('li', { class: 'list-group-item px-0' },
            h('div', { class: 'fw-semibold' }, a.reason), h('div', { class: 'small text-secondary' }, `${a.petName} · ${fmtDateTime(a.scheduledAt)}${a.clinicName ? ' · ' + a.clinicName : a.place ? ' · ' + a.place : ''}`))))
          : h('p', { class: 'small text-secondary mb-0' }, 'No hay citas programadas.')))),
      d.pets === 0 ? empty('heart', 'Aún no registras mascotas', h('a', { href: '#/mascotas/nueva', class: 'btn btn-primary mt-2' }, 'Agregar la primera')) : null,
      h('p', { class: 'small text-secondary mt-2' }, icon('info-circle', 'me-1'), 'Los recordatorios son informativos y no sustituyen las indicaciones de tu veterinario.'));
  } catch (e) {
    return errorBox(e, () => location.reload());
  }
}
