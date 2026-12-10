import { api } from '../api.js';
import { reloadUser, rerender, state } from '../session.js';
import { empty, errorBox, fmtDate, h, icon, loading, toast } from '../ui.js';
import { pageHeader, sectionCard } from './common.js';
import { formModal } from './forms.js';

const ROLE = { CLINIC_ADMIN: 'Administrador de clínica', VET: 'Veterinario' };

async function clinicCard(c) {
  const [members, stats] = await Promise.all([api.get(`/clinics/${c.clinicId}/members`), api.get(`/clinics/${c.clinicId}/stats`)]);
  const addVet = () => formModal({
    title: 'Agregar veterinario',
    spec: [{ name: 'email', label: 'Correo de su cuenta PetCare', type: 'email', required: true, hint: 'La persona debe haberse registrado y tener su cédula verificada.' }],
    validate: (v) => (/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(v.email) ? {} : { email: 'Correo inválido' }),
    submit: async (v) => { await api.post(`/clinics/${c.clinicId}/members`, { email: v.email, role: 'VET' }); toast('Veterinario agregado'); rerender(); },
  });
  const toggle = async (m) => {
    try { await api.patch(`/clinics/${c.clinicId}/members/${m.id}`, undefined, { active: !m.active }); toast('Actualizado'); rerender(); } catch (e) { toast(e.message, 'danger'); }
  };
  return h('div', {},
    sectionCard(`${c.clinicName} · indicadores`,
      h('div', { class: 'd-flex gap-4 flex-wrap' },
        ...[['Consultas', stats.consultations], ['Vacunas', stats.vaccinations], ['Veterinarios activos', stats.activeVets]].map(([k, v]) =>
          h('div', {}, h('div', { class: 'fs-4 fw-bold' }, v), h('div', { class: 'small text-secondary' }, k)))),
      h('div', { class: 'small text-secondary mt-1' }, `Del ${fmtDate(stats.from)} al ${fmtDate(stats.to)}. Datos agregados, sin información de pacientes.`)),
    sectionCard(null,
      h('div', { class: 'd-flex justify-content-between align-items-center mb-2' }, h('h2', { class: 'h6 mb-0' }, 'Integrantes'),
        h('button', { class: 'btn btn-sm btn-primary', onclick: addVet }, icon('person-plus', 'me-1'), 'Agregar veterinario')),
      h('ul', { class: 'list-group list-group-flush' }, members.map((m) => h('li', { class: 'list-group-item px-0 d-flex justify-content-between align-items-center flex-wrap gap-2' },
        h('div', {}, h('strong', {}, m.name), h('div', { class: 'small text-secondary' }, `${m.email} · ${ROLE[m.role]}${m.vetStatus && m.role === 'VET' ? ' · cédula ' + (m.vetStatus === 'VERIFIED' ? 'verificada' : m.vetStatus.toLowerCase()) : ''}`)),
        m.userId === state.user.id ? h('span', { class: 'badge text-bg-light' }, 'Tú')
          : h('button', { class: `btn btn-sm ${m.active ? 'btn-outline-danger' : 'btn-outline-success'}`, onclick: () => toggle(m) }, m.active ? 'Desactivar' : 'Activar'))))));
}

export async function clinicView({ container }) {
  container.replaceChildren(loading());
  await reloadUser().catch(() => {}); // refleja roles asignados después de iniciar sesión
  const mine = state.user.clinics.filter((c) => c.role === 'CLINIC_ADMIN');
  if (!mine.length) return empty('hospital', 'No administras ninguna clínica');
  container.replaceChildren(loading());
  try {
    const cards = await Promise.all(mine.map(clinicCard));
    return h('div', {}, pageHeader('Mi clínica', 'Administración de integrantes. Este rol no da acceso a expedientes.'), ...cards);
  } catch (e) {
    return errorBox(e, rerender);
  }
}
