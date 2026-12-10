import { api } from '../api.js';
import { SPECIES, SPECIES_ICON, h, icon } from '../ui.js';

/** Foto protegida de la mascota (descargada con el token; nunca queda en la caché del Service Worker). */
export function petAvatar(pet, size = '') {
  const fallback = h('span', { class: `pet-avatar ${size}`, role: 'img', 'aria-label': `${SPECIES[pet.species]} ${pet.name}` }, icon(SPECIES_ICON[pet.species] || 'heart'));
  if (!pet.hasPhoto || !navigator.onLine) return fallback;
  const img = h('img', { class: `pet-avatar ${size}`, alt: `Foto de ${pet.name}` });
  api.blob(`/pets/${pet.id}/photo`).then((b) => {
    const url = URL.createObjectURL(b);
    img.src = url;
    img.addEventListener('load', () => URL.revokeObjectURL(url), { once: true });
    fallback.replaceWith(img);
  }).catch(() => {});
  return fallback;
}

export function sectionCard(title, ...content) {
  return h('div', { class: 'card mb-3' }, h('div', { class: 'card-body' }, title ? h('h2', { class: 'h6' }, title) : null, ...content));
}

export function pageHeader(title, subtitle, ...actions) {
  return h('div', { class: 'd-flex flex-wrap justify-content-between align-items-center gap-2 mb-3' },
    h('div', {}, h('h1', { class: 'h3 mb-0' }, title), subtitle ? h('p', { class: 'text-secondary small mb-0' }, subtitle) : null),
    actions.length ? h('div', { class: 'd-flex flex-wrap gap-2' }, ...actions) : null);
}

export function sourceBadge(confirmed) {
  return confirmed
    ? h('span', { class: 'badge text-bg-success' }, icon('patch-check', 'me-1'), 'Confirmado por veterinario')
    : h('span', { class: 'badge text-bg-warning' }, icon('person', 'me-1'), 'Reportado por el propietario');
}
