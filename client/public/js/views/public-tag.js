import { SPECIES, h, icon } from '../ui.js';

/** Página pública del QR: no requiere sesión y solo muestra lo que el propietario eligió. */
export async function publicTagView({ token }) {
  const wrap = (...c) => h('div', { class: 'min-vh-100 d-flex align-items-center justify-content-center p-3' },
    h('div', { class: 'card p-4 text-center w-100', style: 'max-width:420px' }, ...c));
  let data;
  try {
    const res = await fetch(`/api/public/tags/${encodeURIComponent(token)}`, { cache: 'no-store' });
    const body = await res.json();
    if (!res.ok) return wrap(icon('question-circle', 'fs-1 text-secondary'), h('h1', { class: 'h5 mt-2' }, 'Código no activo'), h('p', { class: 'text-secondary mb-0' }, body.message || 'Este código QR ya no está vigente.'));
    data = body.data;
  } catch {
    return wrap(icon('wifi-off', 'fs-1 text-secondary'), h('p', { class: 'mt-2 mb-0' }, 'Se necesita conexión para consultar este código.'));
  }
  return wrap(
    data.hasPhoto ? h('img', { src: `/api/public/tags/${encodeURIComponent(token)}/photo`, alt: `Foto de ${data.name}`, class: 'pet-avatar lg mx-auto' })
      : h('span', { class: 'pet-avatar lg mx-auto' }, icon('heart')),
    h('h1', { class: 'h3 mt-3 mb-0' }, `Hola, soy ${data.name}`),
    data.species ? h('p', { class: 'text-secondary' }, SPECIES[data.species]) : null,
    data.emergencyMessage ? h('div', { class: 'alert alert-warning text-start mt-2' }, data.emergencyMessage) : null,
    data.contactPhone ? h('a', { class: 'btn btn-primary btn-lg w-100 mt-2', href: `tel:${data.contactPhone.replace(/[^0-9+]/g, '')}` }, icon('telephone', 'me-2'), `Llamar a mi familia: ${data.contactPhone}`) : null,
    h('p', { class: 'small text-secondary mt-3 mb-0' }, 'Identificación generada con PetCare. Esta página no muestra información médica.'));
}
