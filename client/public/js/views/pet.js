import { api } from '../api.js';
import { isVet, rerender, state } from '../session.js';
import { offlineSnapshot, syncOffline } from '../offline-sync.js';
import {
  DEWORM_KIND, DOC_TYPES, SECTIONS, SEX, SPECIES, ageText, confirmDialog, empty, errorBox, fmtDate, fmtDateTime,
  h, icon, isoToday, loading, modal, toast,
} from '../ui.js';
import { petAvatar, sectionCard, sourceBadge } from './common.js';
import { formModal, nullIfEmpty } from './forms.js';

const TABS = [
  ['resumen', 'Resumen', 'card-text'], ['carnet', 'Carnet', 'shield-check'], ['historial', 'Historial', 'journal-medical'],
  ['documentos', 'Documentos', 'file-earmark-medical'], ['citas', 'Citas', 'calendar-event'],
  ['compartir', 'Compartir y QR', 'share'], ['actividad', 'Actividad', 'clock-history'],
];

const OWNER_ONLY = ['compartir', 'actividad'];
const AMEND_HINT = 'Las correcciones quedan registradas con el valor anterior, el motivo y quién las hizo.';

function forbiddenOr(e, retry) {
  if (e.status === 403) return h('div', { class: 'alert alert-secondary' }, icon('lock', 'me-2'), e.message);
  return errorBox(e, retry);
}

// ---------------- Resumen ----------------
async function summaryTab(pet) {
  const info = h('dl', { class: 'row mb-0 small' },
    ...[['Especie', SPECIES[pet.species]], ['Raza', pet.breed || '—'], ['Sexo', SEX[pet.sex]],
      ['Nacimiento', pet.birthDate ? `${fmtDate(pet.birthDate)}${pet.birthDateEstimated ? ' (aprox.)' : ''}` : 'Desconocido'],
      ['Edad', ageText(pet.birthDate, pet.birthDateEstimated)], ['Color', pet.color || '—'], ['Microchip', pet.microchip || '—'],
      ['Peso actual', pet.currentWeightKg ? `${pet.currentWeightKg} kg (${fmtDate(pet.currentWeightOn)})` : 'Sin registro'],
      ['Características', pet.distinguishingMarks || '—']]
      .flatMap(([k, v]) => [h('dt', { class: 'col-5 col-md-4' }, k), h('dd', { class: 'col-7 col-md-8' }, v)]));
  const parts = [sectionCard('Ficha', info)];
  if (!pet.mine && pet.ownerName) {
    parts.push(sectionCard('Propietario', h('p', { class: 'mb-0 small' }, pet.ownerName, pet.ownerPhone ? ` · ${pet.ownerPhone}` : ' · sin teléfono registrado')));
  }
  if (state.offlineMode) return h('div', {}, ...parts);

  const weightsBox = h('div', {}, loading());
  parts.push(sectionCard('Historial de peso', weightsBox));
  const loadWeights = async () => {
    try {
      const ws = await api.get(`/pets/${pet.id}/weights`);
      weightsBox.replaceChildren(
        h('button', { class: 'btn btn-sm btn-outline-primary mb-2', onclick: addWeight }, icon('plus', 'me-1'), 'Registrar peso'),
        ws.length ? h('ul', { class: 'list-group list-group-flush small' }, ws.map((w) => h('li', { class: 'list-group-item px-0 d-flex justify-content-between' },
          h('span', {}, h('strong', {}, `${w.weightKg} kg`), ` · ${fmtDate(w.measuredOn)}`),
          h('span', { class: 'text-secondary' }, w.source === 'VET' ? `${w.recordedBy}${w.clinicName ? ' · ' + w.clinicName : ''}` : 'Propietario'))))
          : h('p', { class: 'small text-secondary mb-0' }, 'Sin registros de peso.'));
    } catch (e) { weightsBox.replaceChildren(forbiddenOr(e, loadWeights)); }
  };
  const addWeight = () => formModal({
    title: 'Registrar peso', values: { measuredOn: isoToday() },
    spec: [{ name: 'weightKg', label: 'Peso (kg)', type: 'number', step: '0.01', min: '0.01', required: true, col: 'col-6' },
      { name: 'measuredOn', label: 'Fecha', type: 'date', max: isoToday(), required: true, col: 'col-6' }],
    validate: (v) => (Number(v.weightKg) > 0 && Number(v.weightKg) < 1000 ? {} : { weightKg: 'Peso inválido' }),
    submit: async (v) => { await api.post(`/pets/${pet.id}/weights`, { weightKg: Number(v.weightKg), measuredOn: v.measuredOn }); toast('Peso registrado'); loadWeights(); },
  });
  loadWeights();

  if (pet.mine) {
    const fileInput = h('input', { type: 'file', accept: 'image/jpeg,image/png', class: 'visually-hidden', id: 'photo-input' });
    fileInput.addEventListener('change', async () => {
      const f = fileInput.files[0];
      if (!f) return;
      if (f.size > 10 * 1024 * 1024) return toast('La foto supera 10 MB', 'danger');
      const form = new FormData();
      form.append('file', f);
      try { await api.upload(`/pets/${pet.id}/photo`, form); toast('Foto actualizada'); rerender(); } catch (e) { toast(e.message, 'danger'); }
    });
    parts.push(sectionCard('Opciones',
      h('div', { class: 'd-flex flex-wrap gap-2' },
        h('a', { class: 'btn btn-outline-primary btn-sm', href: `#/mascotas/${pet.id}/editar` }, icon('pencil', 'me-1'), 'Editar ficha'),
        h('label', { class: 'btn btn-outline-primary btn-sm mb-0', for: 'photo-input' }, icon('camera', 'me-1'), 'Cambiar foto'), fileInput,
        h('button', { class: 'btn btn-outline-secondary btn-sm', onclick: async () => {
          const ok = await confirmDialog({ title: pet.active ? 'Archivar mascota' : 'Reactivar mascota', variant: 'warning', confirmText: pet.active ? 'Archivar' : 'Reactivar',
            message: pet.active ? 'Dejará de aparecer en tu lista y no generará avisos. Su historial clínico se conserva.' : 'Volverá a aparecer en tu lista.' });
          if (!ok) return;
          await api.patch(`/pets/${pet.id}/status`, { active: !pet.active });
          toast('Listo');
          syncOffline().catch(() => {});
          location.hash = '#/mascotas';
        } }, icon('archive', 'me-1'), pet.active ? 'Archivar' : 'Reactivar'))));
  }
  return h('div', {}, ...parts);
}

// ---------------- Carnet ----------------
function vaccinationSpec(amend) {
  const s = [
    { name: 'vaccine', label: 'Vacuna', required: true, maxlength: 120, col: 'col-md-8' },
    { name: 'batch', label: 'Lote', maxlength: 60, col: 'col-md-4' },
    { name: 'appliedOn', label: 'Fecha de aplicación', type: 'date', max: isoToday(), required: true, col: 'col-md-6' },
    { name: 'nextDueOn', label: 'Próxima fecha recomendada', type: 'date', col: 'col-md-6', hint: 'Crea un recordatorio automático' },
    { name: 'notes', label: 'Notas', type: 'textarea', rows: 2, maxlength: 500 },
  ];
  if (amend) s.push({ name: 'amendReason', label: 'Motivo de la corrección', required: true, maxlength: 500, hint: AMEND_HINT });
  return s;
}

function dewormingSpec(amend) {
  const s = [
    { name: 'product', label: 'Producto', required: true, maxlength: 120, col: 'col-md-8' },
    { name: 'kind', label: 'Tipo', type: 'select', options: DEWORM_KIND, required: true, col: 'col-md-4' },
    { name: 'appliedOn', label: 'Fecha de aplicación', type: 'date', max: isoToday(), required: true, col: 'col-md-6' },
    { name: 'nextDueOn', label: 'Próxima fecha recomendada', type: 'date', col: 'col-md-6' },
    { name: 'notes', label: 'Notas', type: 'textarea', rows: 2, maxlength: 500 },
  ];
  if (amend) s.push({ name: 'amendReason', label: 'Motivo de la corrección', required: true, maxlength: 500, hint: AMEND_HINT });
  return s;
}

const dateOrder = (v) => (v.nextDueOn && v.nextDueOn < v.appliedOn ? { nextDueOn: 'No puede ser anterior a la aplicación' } : {});
const reason = (v) => (v.amendReason !== undefined && v.amendReason.length < 5 ? { amendReason: 'Explica el motivo (mínimo 5 caracteres)' } : {});

function preventiveItem(r, title, sub, onAmend) {
  const due = r.nextDueOn ? (r.nextDueOn < isoToday() ? h('span', { class: 'badge text-bg-danger ms-1' }, `Refuerzo vencido ${fmtDate(r.nextDueOn)}`)
    : h('span', { class: 'badge text-bg-info ms-1' }, `Próxima: ${fmtDate(r.nextDueOn)}`)) : null;
  return h('li', { class: `list-group-item record ${r.confirmed ? 'vet' : 'owner'}` },
    h('div', { class: 'd-flex justify-content-between flex-wrap gap-1' }, h('strong', {}, title), h('span', { class: 'small' }, fmtDate(r.appliedOn))),
    h('div', { class: 'small text-secondary' }, sub),
    h('div', { class: 'mt-1 d-flex flex-wrap gap-1 align-items-center' }, sourceBadge(r.confirmed), due,
      r.amended ? h('span', { class: 'badge text-bg-light' }, 'Corregido') : null),
    r.confirmed ? h('div', { class: 'small mt-1' }, icon('person-badge', 'me-1'), `${r.vetName}${r.clinicName ? ' · ' + r.clinicName : ''}`) : null,
    r.notes ? h('div', { class: 'small mt-1' }, r.notes) : null,
    onAmend && r.canAmend && !state.offlineMode ? h('button', { class: 'btn btn-link btn-sm px-0', onclick: () => onAmend(r) }, icon('pencil-square', 'me-1'), 'Corregir') : null);
}

async function cardTab(pet) {
  let data;
  if (state.offlineMode) {
    const snap = await offlineSnapshot();
    data = snap?.cards?.[pet.id] || { vaccinations: [], dewormings: [] };
  } else {
    try {
      const [vaccinations, dewormings] = await Promise.all([api.get(`/pets/${pet.id}/vaccinations`), api.get(`/pets/${pet.id}/dewormings`)]);
      data = { vaccinations, dewormings };
    } catch (e) { return forbiddenOr(e, rerender); }
  }
  const canAdd = !state.offlineMode;
  const addVaccine = () => formModal({ title: pet.mine ? 'Agregar vacuna (reportada por ti)' : 'Registrar vacuna aplicada', spec: vaccinationSpec(false), validate: dateOrder,
    submit: async (v) => { await api.post(`/pets/${pet.id}/vaccinations`, { ...v, batch: nullIfEmpty(v.batch), nextDueOn: nullIfEmpty(v.nextDueOn), notes: nullIfEmpty(v.notes) }); toast('Vacuna registrada'); syncOffline().catch(() => {}); rerender(); } });
  const amendVaccine = (r) => formModal({ title: 'Corregir vacuna', spec: vaccinationSpec(true), values: r, validate: (v) => ({ ...dateOrder(v), ...reason(v) }),
    submit: async (v) => { await api.put(`/vaccinations/${r.id}`, { ...v, batch: nullIfEmpty(v.batch), nextDueOn: nullIfEmpty(v.nextDueOn), notes: nullIfEmpty(v.notes), version: r.version }); toast('Corrección registrada'); rerender(); } });
  const addDeworm = () => formModal({ title: 'Registrar desparasitación', spec: dewormingSpec(false), validate: dateOrder,
    submit: async (v) => { await api.post(`/pets/${pet.id}/dewormings`, { ...v, nextDueOn: nullIfEmpty(v.nextDueOn), notes: nullIfEmpty(v.notes) }); toast('Desparasitación registrada'); syncOffline().catch(() => {}); rerender(); } });
  const amendDeworm = (r) => formModal({ title: 'Corregir desparasitación', spec: dewormingSpec(true), values: r, validate: (v) => ({ ...dateOrder(v), ...reason(v) }),
    submit: async (v) => { await api.put(`/dewormings/${r.id}`, { ...v, nextDueOn: nullIfEmpty(v.nextDueOn), notes: nullIfEmpty(v.notes), version: r.version }); toast('Corrección registrada'); rerender(); } });

  return h('div', {},
    h('div', { class: 'alert alert-light small' }, icon('info-circle', 'me-1'),
      'Este carnet digital es informativo y no es un documento oficial. Los registros "reportados por el propietario" no están confirmados por un veterinario; una vacuna sin fecha de refuerzo no se considera vigente.'),
    sectionCard(null, h('div', { class: 'd-flex justify-content-between align-items-center mb-2' }, h('h2', { class: 'h6 mb-0' }, 'Vacunas'),
      canAdd ? h('button', { class: 'btn btn-sm btn-primary no-print', onclick: addVaccine }, icon('plus', 'me-1'), 'Agregar') : null),
    data.vaccinations.length ? h('ul', { class: 'list-group list-group-flush' }, data.vaccinations.map((r) => preventiveItem(r, r.vaccine, r.batch ? `Lote ${r.batch}` : '', amendVaccine)))
      : h('p', { class: 'small text-secondary mb-0' }, 'Sin vacunas registradas.')),
    sectionCard(null, h('div', { class: 'd-flex justify-content-between align-items-center mb-2' }, h('h2', { class: 'h6 mb-0' }, 'Desparasitaciones'),
      canAdd ? h('button', { class: 'btn btn-sm btn-primary no-print', onclick: addDeworm }, icon('plus', 'me-1'), 'Agregar') : null),
    data.dewormings.length ? h('ul', { class: 'list-group list-group-flush' }, data.dewormings.map((r) => preventiveItem(r, r.product, DEWORM_KIND[r.kind], amendDeworm)))
      : h('p', { class: 'small text-secondary mb-0' }, 'Sin desparasitaciones registradas.')),
    h('button', { class: 'btn btn-outline-secondary btn-sm no-print', onclick: () => window.print() }, icon('printer', 'me-1'), 'Imprimir carnet'));
}

// ---------------- Historial médico ----------------
function consultationSpec(amend) {
  const s = [
    { name: 'visitDate', label: 'Fecha', type: 'date', max: isoToday(), required: true, col: 'col-md-4' },
    { name: 'reason', label: 'Motivo de consulta', required: true, maxlength: 255, col: 'col-md-8' },
    { name: 'observations', label: 'Observaciones', type: 'textarea', maxlength: 2000 },
    { name: 'diagnosis', label: 'Diagnóstico', type: 'textarea', maxlength: 2000 },
    { name: 'weightKg', label: 'Peso (kg)', type: 'number', step: '0.01', min: '0.01', col: 'col-6' },
    { name: 'temperatureC', label: 'Temperatura (°C)', type: 'number', step: '0.1', min: '30', max: '45', col: 'col-6' },
  ];
  if (amend) s.push({ name: 'amendReason', label: 'Motivo de la corrección', required: true, maxlength: 500, hint: AMEND_HINT });
  return s;
}

function treatmentSpec(amend, consultations) {
  const s = [
    { name: 'description', label: 'Tratamiento', required: true, maxlength: 255 },
    { name: 'instructions', label: 'Indicaciones', type: 'textarea', maxlength: 2000 },
    { name: 'startOn', label: 'Inicio', type: 'date', required: true, col: 'col-md-4' },
    { name: 'endOn', label: 'Fin', type: 'date', col: 'col-md-4' },
    { name: 'followUpOn', label: 'Seguimiento', type: 'date', col: 'col-md-4', hint: 'Crea un recordatorio' },
    { name: 'consultationId', label: 'Consulta relacionada', type: 'select', options: Object.fromEntries(consultations.map((c) => [c.id, `${fmtDate(c.visitDate)} · ${c.reason}`])) },
  ];
  if (amend) s.push({ name: 'amendReason', label: 'Motivo de la corrección', required: true, maxlength: 500, hint: AMEND_HINT });
  return s;
}

async function historyTab(pet) {
  const box = h('div');
  let consultations;
  try { consultations = await api.get(`/pets/${pet.id}/consultations`); } catch (e) { box.append(forbiddenOr(e, rerender)); consultations = null; }
  let treatments;
  try { treatments = await api.get(`/pets/${pet.id}/treatments`); } catch (e) { box.append(forbiddenOr(e, rerender)); treatments = null; }
  const vet = !pet.mine && isVet();
  const num = (v) => (v === '' ? null : Number(v));
  const consBody = (v) => ({ ...v, observations: nullIfEmpty(v.observations), diagnosis: nullIfEmpty(v.diagnosis), weightKg: num(v.weightKg), temperatureC: num(v.temperatureC) });
  const trBody = (v) => ({ ...v, instructions: nullIfEmpty(v.instructions), endOn: nullIfEmpty(v.endOn), followUpOn: nullIfEmpty(v.followUpOn), consultationId: v.consultationId ? Number(v.consultationId) : null });
  const trDates = (v) => (v.endOn && v.endOn < v.startOn ? { endOn: 'No puede ser anterior al inicio' } : {});

  if (consultations) {
    box.append(sectionCard(null,
      h('div', { class: 'd-flex justify-content-between align-items-center mb-2' }, h('h2', { class: 'h6 mb-0' }, 'Consultas'),
        vet ? h('button', { class: 'btn btn-sm btn-primary', onclick: () => formModal({ title: 'Registrar consulta', size: 'lg', spec: consultationSpec(false), values: { visitDate: isoToday() },
          submit: async (v) => { await api.post(`/pets/${pet.id}/consultations`, consBody(v)); toast('Consulta registrada'); rerender(); } }) }, icon('plus', 'me-1'), 'Registrar') : null),
      pet.mine ? h('p', { class: 'small text-secondary' }, icon('lock', 'me-1'), 'Solo los veterinarios autorizados registran consultas y diagnósticos. Tú no puedes modificarlos.') : null,
      consultations.length ? h('div', { class: 'd-grid gap-2' }, consultations.map((c) => h('div', { class: 'record vet p-2 bg-white border rounded' },
        h('div', { class: 'd-flex justify-content-between flex-wrap' }, h('strong', {}, c.reason), h('span', { class: 'small' }, fmtDate(c.visitDate))),
        c.observations ? h('div', { class: 'small mt-1' }, h('span', { class: 'text-secondary' }, 'Observaciones: '), c.observations) : null,
        c.diagnosis ? h('div', { class: 'small mt-1' }, h('span', { class: 'text-secondary' }, 'Diagnóstico: '), c.diagnosis) : null,
        (c.weightKg || c.temperatureC) ? h('div', { class: 'small mt-1 text-secondary' }, [c.weightKg ? `Peso ${c.weightKg} kg` : null, c.temperatureC ? `Temp. ${c.temperatureC} °C` : null].filter(Boolean).join(' · ')) : null,
        h('div', { class: 'small mt-1' }, icon('person-badge', 'me-1'), `${c.vetName} · ${c.clinicName}`, c.amended ? h('span', { class: 'badge text-bg-light ms-2' }, 'Corregido') : null),
        c.canAmend ? h('button', { class: 'btn btn-link btn-sm px-0', onclick: () => formModal({ title: 'Corregir consulta', size: 'lg', spec: consultationSpec(true), values: c, validate: reason,
          submit: async (v) => { await api.put(`/consultations/${c.id}`, { ...consBody(v), version: c.version }); toast('Corrección registrada'); rerender(); } }) }, icon('pencil-square', 'me-1'), 'Corregir') : null)))
        : h('p', { class: 'small text-secondary mb-0' }, 'Sin consultas registradas.')));
  }
  if (treatments) {
    box.append(sectionCard(null,
      h('div', { class: 'd-flex justify-content-between align-items-center mb-2' }, h('h2', { class: 'h6 mb-0' }, 'Tratamientos'),
        vet ? h('button', { class: 'btn btn-sm btn-primary', onclick: () => formModal({ title: 'Registrar tratamiento', size: 'lg', spec: treatmentSpec(false, consultations || []), values: { startOn: isoToday() }, validate: trDates,
          submit: async (v) => { await api.post(`/pets/${pet.id}/treatments`, trBody(v)); toast('Tratamiento registrado'); rerender(); } }) }, icon('plus', 'me-1'), 'Registrar') : null),
      treatments.length ? h('div', { class: 'd-grid gap-2' }, treatments.map((t) => h('div', { class: 'record vet p-2 bg-white border rounded' },
        h('div', { class: 'd-flex justify-content-between flex-wrap' }, h('strong', {}, t.description), h('span', { class: 'small' }, `${fmtDate(t.startOn)}${t.endOn ? ' – ' + fmtDate(t.endOn) : ''}`)),
        t.instructions ? h('div', { class: 'small mt-1', style: 'white-space:pre-wrap' }, t.instructions) : null,
        t.followUpOn ? h('div', { class: 'small mt-1' }, icon('calendar-check', 'me-1'), `Seguimiento: ${fmtDate(t.followUpOn)}`) : null,
        h('div', { class: 'small mt-1' }, icon('person-badge', 'me-1'), `${t.vetName} · ${t.clinicName}`, t.amended ? h('span', { class: 'badge text-bg-light ms-2' }, 'Corregido') : null),
        t.canAmend ? h('button', { class: 'btn btn-link btn-sm px-0', onclick: () => formModal({ title: 'Corregir tratamiento', size: 'lg', spec: treatmentSpec(true, consultations || []), values: t, validate: (v) => ({ ...trDates(v), ...reason(v) }),
          submit: async (v) => { await api.put(`/treatments/${t.id}`, { ...trBody(v), version: t.version }); toast('Corrección registrada'); rerender(); } }) }, icon('pencil-square', 'me-1'), 'Corregir') : null)))
        : h('p', { class: 'small text-secondary mb-0' }, 'Sin tratamientos registrados.')));
  }
  return box;
}

// ---------------- Documentos ----------------
async function documentsTab(pet) {
  let docs;
  try { docs = await api.get(`/pets/${pet.id}/documents`); } catch (e) { return forbiddenOr(e, rerender); }
  const upload = () => {
    const fileInput = h('input', { type: 'file', id: 'doc-file', class: 'form-control', accept: 'application/pdf,image/jpeg,image/png' });
    const title = h('input', { id: 'doc-title', class: 'form-control', maxlength: 150 });
    const type = h('select', { id: 'doc-type', class: 'form-select' }, Object.entries(DOC_TYPES).map(([k, v]) => h('option', { value: k }, v)));
    const msg = h('div');
    const btn = h('button', { class: 'btn btn-primary' }, 'Subir');
    const m = modal({ title: 'Adjuntar documento', body: h('div', {}, msg,
      h('div', { class: 'mb-3' }, h('label', { class: 'form-label', for: 'doc-title' }, 'Título *'), title),
      h('div', { class: 'mb-3' }, h('label', { class: 'form-label', for: 'doc-type' }, 'Tipo *'), type),
      h('div', { class: 'mb-2' }, h('label', { class: 'form-label', for: 'doc-file' }, 'Archivo *'), fileInput, h('div', { class: 'form-text' }, 'PDF, JPG o PNG de hasta 10 MB. Se valida el contenido real del archivo.'))),
    footer: (close) => [h('button', { class: 'btn btn-outline-secondary', onclick: close }, 'Cancelar'), btn] });
    btn.addEventListener('click', async () => {
      const f = fileInput.files[0];
      if (!title.value.trim() || !f) return msg.replaceChildren(errorBox(new Error('Escribe un título y elige un archivo')));
      if (f.size > 10 * 1024 * 1024) return msg.replaceChildren(errorBox(new Error('El archivo supera 10 MB')));
      const form = new FormData();
      form.append('file', f);
      form.append('type', type.value);
      form.append('title', title.value.trim());
      btn.disabled = true;
      try { await api.upload(`/pets/${pet.id}/documents`, form); toast('Documento guardado'); m.close(); rerender(); } catch (e) { msg.replaceChildren(errorBox(e)); } finally { btn.disabled = false; }
    });
  };
  const download = async (d) => {
    try {
      const blob = await api.blob(`/documents/${d.id}/download`);
      const url = URL.createObjectURL(blob);
      const a = h('a', { href: url, download: `${d.title}${d.contentType === 'application/pdf' ? '.pdf' : '.jpg'}` });
      document.body.append(a); a.click(); a.remove();
      setTimeout(() => URL.revokeObjectURL(url), 2000);
    } catch (e) { toast(e.message, 'danger'); }
  };
  const remove = async (d) => {
    if (!await confirmDialog({ title: 'Eliminar documento', message: `“${d.title}” dejará de estar disponible. Queda constancia en la actividad.`, confirmText: 'Eliminar' })) return;
    try { await api.del(`/documents/${d.id}`); toast('Documento eliminado'); rerender(); } catch (e) { toast(e.message, 'danger'); }
  };
  return sectionCard(null,
    h('div', { class: 'd-flex justify-content-between align-items-center mb-2' }, h('h2', { class: 'h6 mb-0' }, 'Documentos'),
      h('button', { class: 'btn btn-sm btn-primary', onclick: upload }, icon('upload', 'me-1'), 'Adjuntar')),
    docs.length ? h('ul', { class: 'list-group list-group-flush' }, docs.map((d) => h('li', { class: 'list-group-item px-0 d-flex justify-content-between align-items-center gap-2 flex-wrap' },
      h('div', {}, icon(d.contentType === 'application/pdf' ? 'file-earmark-pdf' : 'file-earmark-image', 'me-1'), h('strong', {}, d.title),
        h('div', { class: 'small text-secondary' }, `${DOC_TYPES[d.type]} · ${fmtDateTime(d.createdAt)} · ${d.uploadedBy}${d.clinicName ? ' (' + d.clinicName + ')' : ''} · ${(d.sizeBytes / 1024).toFixed(0)} KB`)),
      h('div', { class: 'd-flex gap-1' }, h('button', { class: 'btn btn-sm btn-outline-primary', onclick: () => download(d), 'aria-label': `Descargar ${d.title}` }, icon('download')),
        d.canDelete ? h('button', { class: 'btn btn-sm btn-outline-danger', onclick: () => remove(d), 'aria-label': `Eliminar ${d.title}` }, icon('trash')) : null))))
      : h('p', { class: 'small text-secondary mb-0' }, 'Sin documentos.'));
}

// ---------------- Citas ----------------
async function appointmentsTab(pet) {
  let list;
  try { list = await api.get(`/pets/${pet.id}/appointments`); } catch (e) { return forbiddenOr(e, rerender); }
  const clinics = pet.mine ? await api.get('/clinics').catch(() => []) : [];
  const add = () => formModal({
    title: 'Agendar cita', spec: [
      { name: 'date', label: 'Fecha', type: 'date', min: isoToday(), required: true, col: 'col-6' },
      { name: 'time', label: 'Hora', type: 'time', required: true, col: 'col-6' },
      { name: 'reason', label: 'Motivo', required: true, maxlength: 255 },
      ...(pet.mine ? [{ name: 'clinicId', label: 'Clínica (si está en PetCare)', type: 'select', options: Object.fromEntries(clinics.map((c) => [c.id, c.name])) },
        { name: 'place', label: 'u otro lugar', maxlength: 150 }] : []),
    ],
    validate: (v) => (v.date && v.time && new Date(`${v.date}T${v.time}`) <= new Date() ? { time: 'La cita debe ser en el futuro' } : {}),
    submit: async (v) => {
      await api.post(`/pets/${pet.id}/appointments`, { scheduledAt: new Date(`${v.date}T${v.time}`).toISOString(), reason: v.reason,
        clinicId: v.clinicId ? Number(v.clinicId) : null, place: nullIfEmpty(v.place) });
      toast('Cita agendada; se creó un recordatorio'); rerender();
    },
  });
  const setStatus = async (a, status) => {
    try { await api.patch(`/appointments/${a.id}/status`, { status, version: a.version }); toast('Cita actualizada'); rerender(); } catch (e) { toast(e.message, e.status === 409 ? 'warning' : 'danger'); }
  };
  const label = { SCHEDULED: ['Programada', 'primary'], COMPLETED: ['Realizada', 'success'], CANCELLED: ['Cancelada', 'secondary'] };
  return sectionCard(null,
    h('div', { class: 'd-flex justify-content-between align-items-center mb-2' }, h('h2', { class: 'h6 mb-0' }, 'Citas'),
      h('button', { class: 'btn btn-sm btn-primary', onclick: add }, icon('plus', 'me-1'), 'Agendar')),
    list.length ? h('ul', { class: 'list-group list-group-flush' }, list.map((a) => h('li', { class: 'list-group-item px-0' },
      h('div', { class: 'd-flex justify-content-between flex-wrap gap-1' }, h('strong', {}, a.reason), h('span', { class: `badge text-bg-${label[a.status][1]}` }, label[a.status][0])),
      h('div', { class: 'small text-secondary' }, fmtDateTime(a.scheduledAt), a.clinicName ? ` · ${a.clinicName}` : a.place ? ` · ${a.place}` : ''),
      pet.mine && a.status === 'SCHEDULED' ? h('div', { class: 'mt-1 d-flex gap-2' },
        h('button', { class: 'btn btn-sm btn-outline-success', onclick: () => setStatus(a, 'COMPLETED') }, 'Marcar realizada'),
        h('button', { class: 'btn btn-sm btn-outline-secondary', onclick: () => setStatus(a, 'CANCELLED') }, 'Cancelar')) : null)))
      : h('p', { class: 'small text-secondary mb-0' }, 'Sin citas.'));
}

// ---------------- Compartir y QR ----------------
async function shareTab(pet) {
  const [grants, clinics, tag] = await Promise.all([api.get(`/pets/${pet.id}/grants`), api.get('/clinics'), api.get(`/pets/${pet.id}/tag`)]);
  const newGrant = () => formModal({
    title: 'Compartir expediente con una clínica', size: 'lg',
    spec: [
      { name: 'clinicId', label: 'Clínica', type: 'select', required: true, options: Object.fromEntries(clinics.map((c) => [c.id, `${c.name}${c.address ? ' · ' + c.address : ''}`])) },
      ...Object.entries(SECTIONS).map(([k, v]) => ({ name: `s_${k}`, label: v, type: 'checkbox', col: 'col-md-6' })),
      { name: 'canWrite', label: 'Permitir que registren consultas, vacunas, tratamientos y documentos', type: 'checkbox', hint: 'Si no lo marcas, solo podrán consultar.' },
      { name: 'days', label: 'Vigencia (días)', type: 'number', min: '1', max: '365', required: true, col: 'col-md-4' },
    ],
    values: { days: 7, s_VACCINES: true },
    validate: (v) => {
      const e = {};
      if (!Object.keys(SECTIONS).some((k) => v[`s_${k}`])) e.s_VACCINES = 'Elige al menos una sección';
      const d = Number(v.days);
      if (!Number.isInteger(d) || d < 1 || d > 365) e.days = 'Entre 1 y 365 días';
      return e;
    },
    submitText: 'Compartir',
    submit: async (v) => {
      await api.post(`/pets/${pet.id}/grants`, { clinicId: Number(v.clinicId), sections: Object.keys(SECTIONS).filter((k) => v[`s_${k}`]), canWrite: v.canWrite, days: Number(v.days) });
      toast('Acceso compartido'); rerender();
    },
  });
  const revoke = async (g) => {
    if (!await confirmDialog({ title: 'Revocar acceso', message: `${g.clinicName} dejará de ver la información de ${pet.name} de inmediato.`, confirmText: 'Revocar' })) return;
    await api.post(`/grants/${g.id}/revoke`); toast('Acceso revocado'); rerender();
  };

  const grantsCard = sectionCard(null,
    h('div', { class: 'd-flex justify-content-between align-items-center mb-2' }, h('h2', { class: 'h6 mb-0' }, 'Accesos de clínicas'),
      clinics.length ? h('button', { class: 'btn btn-sm btn-primary', onclick: newGrant }, icon('share', 'me-1'), 'Compartir') : null),
    h('p', { class: 'small text-secondary' }, 'Tú decides qué secciones ve cada clínica y por cuánto tiempo. Puedes revocar en cualquier momento.'),
    !clinics.length ? h('p', { class: 'small' }, 'Aún no hay clínicas registradas en PetCare.') : null,
    grants.length ? h('ul', { class: 'list-group list-group-flush' }, grants.map((g) => h('li', { class: 'list-group-item px-0' },
      h('div', { class: 'd-flex justify-content-between flex-wrap gap-1' }, h('strong', {}, g.clinicName),
        g.active ? h('span', { class: 'badge text-bg-success' }, 'Vigente') : h('span', { class: 'badge text-bg-secondary' }, g.revokedAt ? 'Revocado' : 'Vencido')),
      h('div', { class: 'small text-secondary' }, g.sections.map((s) => SECTIONS[s]).join(', '), ' · ', g.canWrite ? 'Puede registrar' : 'Solo lectura',
        ' · ', g.active ? `vence ${fmtDateTime(g.expiresAt)}` : g.revokedAt ? `revocado ${fmtDateTime(g.revokedAt)}` : `venció ${fmtDateTime(g.expiresAt)}`),
      g.active ? h('button', { class: 'btn btn-sm btn-outline-danger mt-1', onclick: () => revoke(g) }, 'Revocar') : null)))
      : h('p', { class: 'small text-secondary mb-0' }, 'No has compartido el expediente.'));

  const tagForm = (regenerate) => formModal({
    title: tag ? (regenerate ? 'Regenerar código QR' : 'Configurar QR') : 'Crear QR de identificación',
    spec: [
      { name: 'showSpecies', label: 'Mostrar especie', type: 'checkbox', col: 'col-md-6' },
      { name: 'showPhoto', label: 'Mostrar foto', type: 'checkbox', col: 'col-md-6' },
      { name: 'emergencyMessage', label: 'Mensaje para quien la encuentre', maxlength: 255, hint: 'Ej. "Estoy perdido, por favor llama a mi familia". No incluyas datos médicos.' },
      { name: 'contactPhone', label: 'Teléfono de contacto (opcional)', maxlength: 30, col: 'col-md-6', hint: 'Será visible para cualquiera que escanee el QR.' },
      { name: 'days', label: 'Vigencia en días (vacío = sin vencimiento)', type: 'number', min: '1', max: '3650', col: 'col-md-6' },
    ],
    values: tag || { showSpecies: true },
    validate: (v) => (v.contactPhone && !/^[0-9+()\-\s]*$/.test(v.contactPhone) ? { contactPhone: 'Teléfono inválido' } : {}),
    submit: async (v) => {
      await api.put(`/pets/${pet.id}/tag`, { showPhoto: v.showPhoto, showSpecies: v.showSpecies, emergencyMessage: nullIfEmpty(v.emergencyMessage), contactPhone: nullIfEmpty(v.contactPhone), days: v.days ? Number(v.days) : null }, { regenerate });
      toast(regenerate ? 'Código regenerado: el QR anterior dejó de funcionar' : 'QR guardado'); rerender();
    },
  });
  const qrBox = h('div', { class: 'qr-box text-center my-2' });
  if (tag) {
    const { default: qrcode } = await import('/vendor/qrcode.mjs');
    const qr = qrcode(0, 'M');
    qr.addData(tag.url);
    qr.make();
    const img = h('img', { src: qr.createDataURL(8, 2), alt: `Código QR de ${pet.name}` });
    qrBox.append(img);
  }
  const tagCard = sectionCard('QR de identificación',
    h('p', { class: 'small text-secondary' }, 'Para el collar o placa. Quien lo escanee verá solo el nombre y los datos que elijas; nunca el expediente médico.'),
    tag ? h('div', {}, qrBox,
      h('p', { class: 'small text-center text-break' }, h('a', { href: tag.url, target: '_blank', rel: 'noopener' }, 'Ver página pública')),
      tag.expiresAt ? h('p', { class: 'small text-center' }, `Vence ${fmtDateTime(tag.expiresAt)}`) : null,
      h('div', { class: 'd-flex flex-wrap gap-2 justify-content-center no-print' },
        h('button', { class: 'btn btn-sm btn-outline-primary', onclick: () => tagForm(false) }, 'Configurar'),
        h('button', { class: 'btn btn-sm btn-outline-primary', onclick: () => window.print() }, icon('printer', 'me-1'), 'Imprimir'),
        h('button', { class: 'btn btn-sm btn-outline-warning', onclick: () => tagForm(true) }, 'Regenerar'),
        h('button', { class: 'btn btn-sm btn-outline-danger', onclick: async () => {
          if (!await confirmDialog({ title: 'Desactivar QR', message: 'El código dejará de funcionar inmediatamente.', confirmText: 'Desactivar' })) return;
          await api.del(`/pets/${pet.id}/tag`); toast('QR desactivado'); rerender();
        } }, 'Desactivar')))
      : h('button', { class: 'btn btn-primary', onclick: () => tagForm(false) }, icon('qr-code', 'me-1'), 'Crear QR'));
  return h('div', { class: 'row g-3' }, h('div', { class: 'col-lg-7' }, grantsCard), h('div', { class: 'col-lg-5' }, tagCard));
}

// ---------------- Actividad ----------------
const ACTIONS = {
  RECORD_VIEWED: 'Consultó el expediente', CONSULTATION_CREATED: 'Registró una consulta', CONSULTATION_AMENDED: 'Corrigió una consulta',
  VACCINATION_CREATED: 'Registró una vacuna', VACCINATION_AMENDED: 'Corrigió una vacuna', DEWORMING_CREATED: 'Registró una desparasitación',
  DEWORMING_AMENDED: 'Corrigió una desparasitación', TREATMENT_CREATED: 'Registró un tratamiento', TREATMENT_AMENDED: 'Corrigió un tratamiento',
  DOCUMENT_UPLOADED: 'Subió un documento', DOCUMENT_DOWNLOADED: 'Descargó un documento', DOCUMENT_DELETED: 'Eliminó un documento',
  ACCESS_GRANTED: 'Compartió el expediente', ACCESS_REVOKED: 'Revocó un acceso', TAG_CREATED: 'Creó el QR', TAG_UPDATED: 'Actualizó el QR',
  TAG_REVOKED: 'Desactivó el QR', WEIGHT_RECORDED: 'Registró el peso',
};
async function activityTab(pet) {
  const page = await api.get(`/pets/${pet.id}/activity`);
  return sectionCard('Actividad del expediente',
    h('p', { class: 'small text-secondary' }, 'Quién consultó, registró o corrigió información de tu mascota.'),
    page.items.length ? h('ul', { class: 'list-group list-group-flush small' }, page.items.map((a) => h('li', { class: 'list-group-item px-0' },
      h('div', { class: 'd-flex justify-content-between flex-wrap gap-1' }, h('strong', {}, `${a.actorName}: ${ACTIONS[a.action] || a.action}`), h('span', { class: 'text-secondary' }, fmtDateTime(a.createdAt))),
      a.details ? h('div', { class: 'text-secondary text-break' }, a.details) : null)))
      : h('p', { class: 'small text-secondary mb-0' }, 'Sin actividad.'));
}

const TAB_VIEWS = { resumen: summaryTab, carnet: cardTab, historial: historyTab, documentos: documentsTab, citas: appointmentsTab, compartir: shareTab, actividad: activityTab };

export async function petView({ id, query, container }) {
  let pet;
  if (state.offlineMode) {
    const snap = await offlineSnapshot();
    pet = snap?.pets.find((p) => String(p.id) === id);
    if (!pet) return empty('wifi-off', 'Esta mascota no está guardada en el dispositivo');
    pet = { ...pet, mine: true, hasPhoto: false };
  } else {
    container.replaceChildren(loading());
    try { pet = await api.get(`/pets/${id}`); } catch (e) { return errorBox(e); }
  }
  const available = TABS.filter(([k]) => (state.offlineMode ? ['resumen', 'carnet'].includes(k) : pet.mine || !OWNER_ONLY.includes(k)));
  const current = available.some(([k]) => k === query.get('tab')) ? query.get('tab') : 'resumen';
  const body = h('div', { id: 'tab-panel', role: 'tabpanel' }, loading());
  const view = h('div', {},
    h('div', { class: 'd-flex align-items-center gap-3 mb-3' }, petAvatar(pet, 'lg'),
      h('div', {}, h('h1', { class: 'h3 mb-0' }, pet.name), h('div', { class: 'text-secondary' }, `${SPECIES[pet.species]}${pet.breed ? ' · ' + pet.breed : ''} · ${ageText(pet.birthDate, pet.birthDateEstimated)}`),
        !pet.mine ? h('span', { class: 'badge text-bg-info' }, icon('hospital', 'me-1'), 'Acceso compartido por el propietario') : null,
        pet.active === false ? h('span', { class: 'badge text-bg-secondary ms-1' }, 'Archivada') : null)),
    h('ul', { class: 'nav nav-pills tab-scroll mb-3 no-print', role: 'tablist' }, available.map(([k, label, ic]) => h('li', { class: 'nav-item', role: 'presentation' },
      h('a', { class: `nav-link ${k === current ? 'active' : ''}`, role: 'tab', 'aria-selected': String(k === current), href: `#/mascotas/${pet.id}?tab=${k}` }, icon(ic, 'me-1'), label)))),
    body);
  container.replaceChildren(view);
  try {
    body.replaceChildren(await TAB_VIEWS[current](pet));
  } catch (e) {
    body.replaceChildren(forbiddenOr(e, rerender));
  }
  return null;
}
