import { api } from '../api.js';
import { rerender, state } from '../session.js';
import { empty, errorBox, fmtDateTime, h, icon, loading, toast } from '../ui.js';
import { pageHeader, sectionCard } from './common.js';
import { formModal, nullIfEmpty } from './forms.js';

const PHONE = /^[0-9+()\-\s]*$/;

export async function adminView({ query, container }) {
  if (state.user.role !== 'PLATFORM_ADMIN') return empty('lock', 'Sección exclusiva de la administración de la plataforma');
  const status = query.get('cedulas') || 'PENDING';
  container.replaceChildren(loading());
  let clinics; let vets;
  try { [clinics, vets] = await Promise.all([api.get('/admin/clinics'), api.get('/admin/vets', { status })]); } catch (e) { return errorBox(e, rerender); }

  const clinicForm = (c) => formModal({
    title: c ? 'Editar clínica' : 'Nueva clínica', values: c || { active: true },
    spec: [{ name: 'name', label: 'Nombre', required: true, maxlength: 150 }, { name: 'address', label: 'Dirección', maxlength: 255 },
      { name: 'phone', label: 'Teléfono', maxlength: 30, col: 'col-md-6' }, ...(c ? [{ name: 'active', label: 'Activa', type: 'checkbox', col: 'col-md-6' }] : [])],
    validate: (v) => (v.phone && !PHONE.test(v.phone) ? { phone: 'Teléfono inválido' } : {}),
    submit: async (v) => {
      const body = { name: v.name, address: nullIfEmpty(v.address), phone: nullIfEmpty(v.phone), active: c ? v.active : true };
      if (c) await api.put(`/admin/clinics/${c.id}`, body); else await api.post('/admin/clinics', body);
      toast('Clínica guardada'); rerender();
    },
  });
  const assignAdmin = (c) => formModal({
    title: `Administrador de ${c.name}`,
    spec: [{ name: 'email', label: 'Correo de la cuenta', type: 'email', required: true, hint: 'La persona debe estar registrada en PetCare.' }],
    submit: async (v) => { await api.post(`/clinics/${c.id}/members`, { email: v.email, role: 'CLINIC_ADMIN' }); toast('Administrador asignado'); },
  });
  const review = async (v, s) => {
    try { await api.post(`/admin/vets/${v.userId}/review`, { status: s }); toast(s === 'VERIFIED' ? 'Cédula verificada' : 'Solicitud rechazada'); rerender(); } catch (e) { toast(e.message, 'danger'); }
  };
  const statusLabel = { PENDING: 'Pendientes', VERIFIED: 'Verificadas', REJECTED: 'Rechazadas' };

  return h('div', {},
    pageHeader('Administración de la plataforma', 'Clínicas y validación de profesionales. Este rol no tiene acceso a expedientes.'),
    h('div', { class: 'row g-3' },
      h('div', { class: 'col-lg-6' }, sectionCard(null,
        h('div', { class: 'd-flex justify-content-between align-items-center mb-2' }, h('h2', { class: 'h6 mb-0' }, 'Clínicas'),
          h('button', { class: 'btn btn-sm btn-primary', onclick: () => clinicForm(null) }, icon('plus', 'me-1'), 'Nueva')),
        clinics.items.length ? h('ul', { class: 'list-group list-group-flush' }, clinics.items.map((c) => h('li', { class: 'list-group-item px-0' },
          h('div', { class: 'd-flex justify-content-between flex-wrap gap-1' }, h('strong', {}, c.name), c.active ? null : h('span', { class: 'badge text-bg-secondary' }, 'Inactiva')),
          h('div', { class: 'small text-secondary' }, [c.address, c.phone].filter(Boolean).join(' · ') || 'Sin datos de contacto'),
          h('div', { class: 'mt-1 d-flex gap-2' }, h('button', { class: 'btn btn-sm btn-outline-primary', onclick: () => clinicForm(c) }, 'Editar'),
            h('button', { class: 'btn btn-sm btn-outline-primary', onclick: () => assignAdmin(c) }, 'Asignar administrador')))))
          : h('p', { class: 'small text-secondary mb-0' }, 'Sin clínicas.'))),
      h('div', { class: 'col-lg-6' }, sectionCard(null,
        h('h2', { class: 'h6' }, 'Cédulas profesionales'),
        h('ul', { class: 'nav nav-pills mb-2' }, Object.entries(statusLabel).map(([k, v]) => h('li', { class: 'nav-item' },
          h('a', { class: `nav-link py-1 ${k === status ? 'active' : ''}`, href: `#/admin?cedulas=${k}` }, v)))),
        h('p', { class: 'small text-secondary' }, 'Verifica la cédula en el registro oficial antes de aprobar.'),
        vets.items.length ? h('ul', { class: 'list-group list-group-flush' }, vets.items.map((v) => h('li', { class: 'list-group-item px-0' },
          h('strong', {}, v.name), h('div', { class: 'small text-secondary' }, `${v.email} · Cédula ${v.licenseNumber}${v.specialty ? ' · ' + v.specialty : ''} · ${fmtDateTime(v.createdAt)}`),
          status === 'PENDING' ? h('div', { class: 'mt-1 d-flex gap-2' },
            h('button', { class: 'btn btn-sm btn-success', onclick: () => review(v, 'VERIFIED') }, 'Verificar'),
            h('button', { class: 'btn btn-sm btn-outline-danger', onclick: () => review(v, 'REJECTED') }, 'Rechazar')) : null)))
          : h('p', { class: 'small text-secondary mb-0' }, 'Sin solicitudes en esta lista.')))));
}
