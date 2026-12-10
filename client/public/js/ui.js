// Utilidades de interfaz. h() crea nodos DOM; el texto SIEMPRE se inserta como textContent (nunca innerHTML),
// lo que evita XSS aunque los datos vengan de otros usuarios.
export function h(tag, props = {}, ...children) {
  const el = document.createElement(tag);
  for (const [k, v] of Object.entries(props || {})) {
    if (v === undefined || v === null || v === false) continue;
    if (k === 'class') el.className = v;
    else if (k === 'style') el.setAttribute('style', v);
    else if (k.startsWith('on') && typeof v === 'function') el.addEventListener(k.slice(2).toLowerCase(), v);
    else if (k === 'dataset') Object.assign(el.dataset, v);
    else if (k === 'value') el.value = v;
    else if (k === 'checked' || k === 'disabled' || k === 'selected' || k === 'hidden' || k === 'required' || k === 'multiple') el[k] = Boolean(v);
    else el.setAttribute(k, v === true ? '' : v);
  }
  append(el, children);
  return el;
}

function append(el, children) {
  for (const c of children.flat(Infinity)) {
    if (c === null || c === undefined || c === false) continue;
    el.append(c instanceof Node ? c : document.createTextNode(String(c)));
  }
}

export const icon = (name, extra = '') => h('i', { class: `bi bi-${name} ${extra}`, 'aria-hidden': 'true' });

export function mount(container, ...nodes) {
  container.replaceChildren();
  append(container, nodes);
}

export function loading(text = 'Cargando…') {
  return h('div', { class: 'd-flex align-items-center justify-content-center gap-2 text-secondary py-4', role: 'status' },
    h('span', { class: 'spinner-border spinner-border-sm', 'aria-hidden': 'true' }), text);
}

export function empty(iconName, title, ...extra) {
  return h('div', { class: 'text-center text-secondary py-5' }, icon(iconName, 'fs-1 d-block mb-2'), h('p', { class: 'fw-semibold mb-1' }, title), ...extra);
}

export function errorBox(err, onRetry) {
  return h('div', { class: 'alert alert-danger d-flex justify-content-between align-items-center gap-2', role: 'alert' },
    h('span', {}, icon('exclamation-triangle', 'me-2'), err?.message || String(err)),
    onRetry ? h('button', { type: 'button', class: 'btn btn-sm btn-outline-danger', onclick: onRetry }, 'Reintentar') : null);
}

export function toast(message, variant = 'success') {
  const box = document.getElementById('toasts');
  const t = h('div', { class: `toast show align-items-center text-bg-${variant} border-0`, role: 'status' },
    h('div', { class: 'd-flex' }, h('div', { class: 'toast-body' }, message),
      h('button', { type: 'button', class: 'btn-close btn-close-white me-2 m-auto', 'aria-label': 'Cerrar', onclick: () => t.remove() })));
  box.append(t);
  setTimeout(() => t.remove(), 4500);
}

/** Modal accesible sin el JavaScript de Bootstrap. Devuelve {close}. */
export function modal({ title, body, footer, size, onClose }) {
  const previous = document.activeElement;
  let closed = false;
  const close = () => {
    if (closed) return;
    closed = true;
    onClose?.();
    wrap.remove();
    backdrop.remove();
    document.body.classList.remove('modal-open');
    document.removeEventListener('keydown', onKey);
    previous?.focus?.();
  };
  const onKey = (e) => e.key === 'Escape' && close();
  const titleId = `m-${Math.random().toString(36).slice(2)}`;
  const wrap = h('div', { class: 'modal d-block', tabindex: '-1', role: 'dialog', 'aria-modal': 'true', 'aria-labelledby': titleId,
    onmousedown: (e) => e.target === wrap && close() },
  h('div', { class: `modal-dialog modal-dialog-scrollable ${size ? 'modal-' + size : ''}` },
    h('div', { class: 'modal-content' },
      h('div', { class: 'modal-header' }, h('h2', { class: 'modal-title fs-5', id: titleId }, title),
        h('button', { type: 'button', class: 'btn-close', 'aria-label': 'Cerrar', onclick: close })),
      h('div', { class: 'modal-body' }, body),
      footer ? h('div', { class: 'modal-footer' }, typeof footer === 'function' ? footer(close) : footer) : null)));
  const backdrop = h('div', { class: 'modal-backdrop show' });
  document.body.append(wrap, backdrop);
  document.body.classList.add('modal-open');
  document.addEventListener('keydown', onKey);
  setTimeout(() => wrap.querySelector('input, select, textarea, button.btn-primary')?.focus(), 30);
  return { close };
}

export function confirmDialog({ title, message, confirmText = 'Confirmar', variant = 'danger' }) {
  return new Promise((resolve) => {
    let answer = false;
    modal({
      title, body: h('p', { class: 'mb-0' }, message), onClose: () => resolve(answer),
      footer: (close) => [
        h('button', { type: 'button', class: 'btn btn-outline-secondary', onclick: close }, 'Cancelar'),
        h('button', { type: 'button', class: `btn btn-${variant}`, onclick: () => { answer = true; close(); } }, confirmText),
      ],
    });
  });
}

/** Campo con etiqueta, ayuda y error asociados (accesibilidad). */
export function field({ id, label, input, hint, error, col }) {
  if (error) { input.classList.add('is-invalid'); input.setAttribute('aria-describedby', `${id}-err`); }
  return h('div', { class: col || 'mb-3' },
    h('label', { class: 'form-label', for: id }, label), input,
    hint && !error ? h('div', { class: 'form-text' }, hint) : null,
    error ? h('div', { class: 'invalid-feedback d-block', id: `${id}-err` }, error) : null);
}

export function busyButton(btn, busy) {
  btn.disabled = busy;
  btn.querySelector('.spinner-border')?.remove();
  if (busy) btn.prepend(h('span', { class: 'spinner-border spinner-border-sm me-2', 'aria-hidden': 'true' }));
}

/** Lee los valores de un formulario como objeto (cadenas recortadas, checkbox → boolean). */
export function formValues(form) {
  const out = {};
  for (const el of form.elements) {
    if (!el.name) continue;
    if (el.type === 'checkbox') {
      if (el.dataset.group) (out[el.dataset.group] ||= []).push(...(el.checked ? [el.value] : []));
      else out[el.name] = el.checked;
    } else if (el.type === 'radio') { if (el.checked) out[el.name] = el.value; } else out[el.name] = el.value.trim();
  }
  return out;
}

const dt = new Intl.DateTimeFormat('es-MX', { dateStyle: 'medium', timeStyle: 'short' });
const d = new Intl.DateTimeFormat('es-MX', { dateStyle: 'medium' });
export const fmtDateTime = (v) => (v ? dt.format(new Date(v)) : '');
export const fmtDate = (v) => (v ? d.format(new Date(`${String(v).slice(0, 10)}T00:00:00`)) : '');
export function isoToday(offsetDays = 0) {
  const x = new Date();
  x.setDate(x.getDate() + offsetDays);
  return `${x.getFullYear()}-${String(x.getMonth() + 1).padStart(2, '0')}-${String(x.getDate()).padStart(2, '0')}`;
}

export function ageText(birthDate, estimated) {
  if (!birthDate) return 'Edad desconocida';
  const b = new Date(`${birthDate}T00:00:00`);
  const now = new Date();
  let months = (now.getFullYear() - b.getFullYear()) * 12 + now.getMonth() - b.getMonth();
  if (now.getDate() < b.getDate()) months -= 1;
  const text = months < 12 ? `${Math.max(months, 0)} mes(es)` : `${Math.floor(months / 12)} año(s)`;
  return estimated ? `${text} (aprox.)` : text;
}

export const SPECIES = { DOG: 'Perro', CAT: 'Gato', BIRD: 'Ave', RABBIT: 'Conejo', RODENT: 'Roedor', REPTILE: 'Reptil', OTHER: 'Otra' };
export const SPECIES_ICON = { DOG: 'heart-pulse', CAT: 'heart', BIRD: 'feather', RABBIT: 'flower1', RODENT: 'circle', REPTILE: 'tree', OTHER: 'stars' };
export const SEX = { MALE: 'Macho', FEMALE: 'Hembra', UNKNOWN: 'Desconocido' };
export const SECTIONS = { VACCINES: 'Carnet (vacunas y desparasitaciones)', CONSULTATIONS: 'Consultas', TREATMENTS: 'Tratamientos', DOCUMENTS: 'Documentos' };
export const DOC_TYPES = { PRESCRIPTION: 'Receta', CERTIFICATE: 'Certificado', LAB_RESULT: 'Resultado de laboratorio', IMAGE: 'Imagen', OTHER: 'Otro' };
export const REMINDER_TYPES = { VACCINE: 'Vacuna', DEWORMING: 'Desparasitación', APPOINTMENT: 'Cita', TREATMENT: 'Tratamiento', OTHER: 'Otro' };
export const DEWORM_KIND = { INTERNAL: 'Interna', EXTERNAL: 'Externa', BOTH: 'Interna y externa' };
