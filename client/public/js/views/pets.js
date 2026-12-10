import { api } from '../api.js';
import { rerender, state } from '../session.js';
import { offlineSnapshot, syncOffline } from '../offline-sync.js';
import { SEX, SPECIES, ageText, busyButton, empty, errorBox, field, fmtDateTime, formValues, h, icon, isoToday, loading, toast } from '../ui.js';
import { pageHeader, petAvatar } from './common.js';

function petCard(p, offlineMode) {
  return h('div', { class: 'col' }, h('div', { class: 'card h-100' }, h('div', { class: 'card-body d-flex gap-3 align-items-center' },
    offlineMode ? petAvatar({ ...p, hasPhoto: false }) : petAvatar(p),
    h('div', { class: 'flex-grow-1' },
      h('a', { href: `#/mascotas/${p.id}`, class: 'stretched-link text-decoration-none text-reset' }, h('h2', { class: 'h6 mb-0' }, p.name)),
      h('div', { class: 'small text-secondary' }, `${SPECIES[p.species]}${p.breed ? ' · ' + p.breed : ''} · ${SEX[p.sex]}`),
      h('div', { class: 'small text-secondary' }, ageText(p.birthDate, p.birthDateEstimated), p.currentWeightKg ? ` · ${p.currentWeightKg} kg` : '')))));
}

export async function petsView({ container, query }) {
  if (state.offlineMode) {
    const snap = await offlineSnapshot();
    if (!snap) return empty('wifi-off', 'No hay mascotas guardadas en este dispositivo');
    return h('div', {}, pageHeader('Mis mascotas', `Copia guardada el ${fmtDateTime(snap.savedAt)}`),
      h('div', { class: 'row row-cols-1 row-cols-md-2 row-cols-xl-3 g-3' }, snap.pets.map((p) => petCard(p, true))));
  }
  const archived = query.get('archivadas') === '1';
  container.replaceChildren(loading());
  try {
    const pets = await api.get('/pets', { archived });
    return h('div', {},
      pageHeader('Mis mascotas', archived ? 'Mascotas archivadas (su historial se conserva)' : null,
        h('a', { class: 'btn btn-outline-secondary', href: archived ? '#/mascotas' : '#/mascotas?archivadas=1' }, archived ? 'Ver activas' : 'Ver archivadas'),
        archived ? null : h('a', { class: 'btn btn-primary', href: '#/mascotas/nueva' }, icon('plus-lg', 'me-1'), 'Agregar')),
      pets.length ? h('div', { class: 'row row-cols-1 row-cols-md-2 row-cols-xl-3 g-3' }, pets.map((p) => petCard(p, false)))
        : empty('heart', archived ? 'No hay mascotas archivadas' : 'Aún no registras mascotas',
          archived ? null : h('a', { href: '#/mascotas/nueva', class: 'btn btn-primary mt-2' }, 'Agregar mascota')));
  } catch (e) {
    return errorBox(e, rerender);
  }
}

export async function petFormView({ id, container }) {
  let pet = null;
  if (id) {
    container.replaceChildren(loading());
    try { pet = await api.get(`/pets/${id}`); } catch (e) { return errorBox(e); }
    if (!pet.mine) return errorBox(new Error('Solo el propietario puede editar la ficha'));
  }
  const alertBox = h('div');
  const build = (v, errors = {}) => {
    const opt = (map, sel) => Object.entries(map).map(([k, label]) => h('option', { value: k, selected: k === sel }, label));
    return [
      alertBox,
      h('div', { class: 'row' },
        field({ id: 'name', col: 'col-md-6 mb-3', label: 'Nombre *', error: errors.name, input: h('input', { id: 'name', name: 'name', class: 'form-control', maxlength: 80, value: v.name || '' }) }),
        field({ id: 'species', col: 'col-md-3 mb-3', label: 'Especie *', error: errors.species, input: h('select', { id: 'species', name: 'species', class: 'form-select' }, h('option', { value: '' }, 'Selecciona…'), opt(SPECIES, v.species)) }),
        field({ id: 'sex', col: 'col-md-3 mb-3', label: 'Sexo *', error: errors.sex, input: h('select', { id: 'sex', name: 'sex', class: 'form-select' }, h('option', { value: '' }, 'Selecciona…'), opt(SEX, v.sex)) }),
        field({ id: 'breed', col: 'col-md-6 mb-3', label: 'Raza (si se conoce)', error: errors.breed, input: h('input', { id: 'breed', name: 'breed', class: 'form-control', maxlength: 80, value: v.breed || '' }) }),
        field({ id: 'birthDate', col: 'col-md-3 mb-3', label: 'Fecha de nacimiento', error: errors.birthDate, input: h('input', { id: 'birthDate', name: 'birthDate', type: 'date', max: isoToday(), class: 'form-control', value: v.birthDate || '' }) }),
        h('div', { class: 'col-md-3 mb-3 d-flex align-items-end' }, h('div', { class: 'form-check' },
          h('input', { class: 'form-check-input', type: 'checkbox', id: 'birthDateEstimated', name: 'birthDateEstimated', checked: v.birthDateEstimated }),
          h('label', { class: 'form-check-label', for: 'birthDateEstimated' }, 'Fecha aproximada'))),
        field({ id: 'color', col: 'col-md-6 mb-3', label: 'Color', input: h('input', { id: 'color', name: 'color', class: 'form-control', maxlength: 80, value: v.color || '' }) }),
        field({ id: 'microchip', col: 'col-md-6 mb-3', label: 'Microchip / identificación', error: errors.microchip, input: h('input', { id: 'microchip', name: 'microchip', class: 'form-control', maxlength: 40, value: v.microchip || '' }) }),
        field({ id: 'distinguishingMarks', col: 'col-12 mb-3', label: 'Características relevantes', hint: 'Señas particulares, alergias conocidas, comportamiento', input: h('textarea', { id: 'distinguishingMarks', name: 'distinguishingMarks', rows: 2, class: 'form-control', maxlength: 500 }, v.distinguishingMarks || '') })),
    ];
  };
  const btn = h('button', { type: 'submit', class: 'btn btn-primary' }, pet ? 'Guardar cambios' : 'Registrar mascota');
  const form = h('form', { class: 'card card-body', novalidate: true }, ...build(pet || {}),
    h('div', { class: 'd-flex justify-content-end gap-2' }, h('a', { class: 'btn btn-outline-secondary', href: pet ? `#/mascotas/${pet.id}` : '#/mascotas' }, 'Cancelar'), btn));
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const v = formValues(form);
    const errors = {};
    if (!v.name) errors.name = 'El nombre es obligatorio';
    if (!v.species) errors.species = 'Selecciona la especie';
    if (!v.sex) errors.sex = 'Selecciona el sexo';
    if (v.birthDate && v.birthDate > isoToday()) errors.birthDate = 'No puede ser futura';
    if (v.microchip && !/^[A-Za-z0-9-]*$/.test(v.microchip)) errors.microchip = 'Solo letras, números y guiones';
    if (Object.keys(errors).length) {
      form.replaceChildren(...build(v, errors), form.lastChild);
      return;
    }
    busyButton(btn, true);
    alertBox.replaceChildren();
    const body = { ...v, birthDate: v.birthDate || null, version: pet?.version };
    try {
      const saved = pet ? await api.put(`/pets/${pet.id}`, body) : await api.post('/pets', body);
      toast(pet ? 'Ficha actualizada' : 'Mascota registrada');
      syncOffline().catch(() => {});
      location.hash = `#/mascotas/${saved.id}`;
    } catch (err) {
      alertBox.replaceChildren(errorBox(err));
      if (err.fields) form.replaceChildren(...build(v, err.fields), form.lastChild);
    } finally {
      busyButton(btn, false);
    }
  });
  return h('div', {}, pageHeader(pet ? `Editar a ${pet.name}` : 'Nueva mascota'), h('div', { class: 'row justify-content-center' }, h('div', { class: 'col-lg-9' }, form)));
}
