import { api } from '../api.js';
import { reloadUser, rerender, state } from '../session.js';
import { SPECIES, ageText, empty, errorBox, fmtDate, h, icon, isoToday, loading } from '../ui.js';
import { pageHeader, petAvatar, sectionCard } from './common.js';

export async function patientsView({ container }) {
  container.replaceChildren(loading());
  await reloadUser().catch(() => {});
  let pets;
  try { pets = await api.get('/shared/pets'); } catch (e) { return errorBox(e, rerender); }
  const vetClinics = state.user.clinics.filter((c) => c.role === 'VET');
  const statsBox = h('div', { class: 'row g-3 mb-3' });
  for (const c of vetClinics) {
    api.get(`/clinics/${c.clinicId}/stats`).then((s) => statsBox.append(h('div', { class: 'col-md-6' }, sectionCard(`${s.clinicName} · últimos 30 días`,
      h('div', { class: 'd-flex gap-4' }, h('div', {}, h('div', { class: 'fs-4 fw-bold' }, s.consultations), h('div', { class: 'small text-secondary' }, 'Consultas')),
        h('div', {}, h('div', { class: 'fs-4 fw-bold' }, s.vaccinations), h('div', { class: 'small text-secondary' }, 'Vacunas'))),
      h('div', { class: 'small text-secondary mt-1' }, `${fmtDate(s.from)} – ${fmtDate(s.to)}`))))).catch(() => {});
  }
  return h('div', {},
    pageHeader('Pacientes', 'Mascotas cuyos propietarios compartieron información con tu clínica'),
    statsBox,
    pets.length ? h('div', { class: 'row row-cols-1 row-cols-md-2 row-cols-xl-3 g-3' }, pets.map((p) => h('div', { class: 'col' },
      h('div', { class: 'card h-100' }, h('div', { class: 'card-body d-flex gap-3 align-items-center' }, petAvatar(p),
        h('div', {}, h('a', { href: `#/mascotas/${p.id}?tab=historial`, class: 'stretched-link text-decoration-none text-reset' }, h('h2', { class: 'h6 mb-0' }, p.name)),
          h('div', { class: 'small text-secondary' }, `${SPECIES[p.species]} · ${ageText(p.birthDate, p.birthDateEstimated)}`),
          h('div', { class: 'small text-secondary' }, icon('person', 'me-1'), p.ownerName)))))))
      : empty('clipboard2-pulse', 'Aún no tienes pacientes compartidos', h('p', { class: 'small' }, 'El propietario debe compartir el expediente con tu clínica desde la app.')),
    h('p', { class: 'small text-secondary mt-3' }, icon('shield-lock', 'me-1'), `Cada consulta al expediente queda registrada y el propietario puede verla. Hoy: ${fmtDate(isoToday())}.`));
}
