import { busyButton, errorBox, field, formValues, h, modal, toast } from '../ui.js';

/**
 * Formulario en modal a partir de una especificación de campos.
 * spec: [{ name, label, type, required, options, max, min, step, hint, col, maxlength }]
 * validate(values) → { campo: mensaje }   submit(values) → Promise
 */
export function formModal({ title, spec, values = {}, validate = () => ({}), submit, submitText = 'Guardar', size }) {
  const alertBox = h('div');
  const build = (v, errors = {}) => h('div', { class: 'row' }, spec.map((f) => {
    const id = `f-${f.name}`;
    const common = { id, name: f.name, class: f.type === 'select' ? 'form-select' : 'form-control' };
    let input;
    if (f.type === 'textarea') input = h('textarea', { ...common, rows: f.rows || 3, maxlength: f.maxlength }, v[f.name] ?? '');
    else if (f.type === 'select') input = h('select', common, f.required ? h('option', { value: '' }, 'Selecciona…') : h('option', { value: '' }, '—'),
      Object.entries(f.options).map(([k, label]) => h('option', { value: k, selected: String(v[f.name] ?? '') === String(k) }, label)));
    else if (f.type === 'checkbox') {
      return h('div', { class: (f.col || 'col-12') + ' mb-3' }, h('div', { class: 'form-check' },
        h('input', { class: 'form-check-input', type: 'checkbox', id, name: f.name, checked: Boolean(v[f.name]) }),
        h('label', { class: 'form-check-label', for: id }, f.label)), f.hint ? h('div', { class: 'form-text' }, f.hint) : null);
    } else input = h('input', { ...common, type: f.type || 'text', value: v[f.name] ?? '', max: f.max, min: f.min, step: f.step, maxlength: f.maxlength });
    return field({ id, label: f.label + (f.required ? ' *' : ''), input, hint: f.hint, error: errors[f.name], col: (f.col || 'col-12') + ' mb-3' });
  }));
  let body = build(values);
  const form = h('form', { novalidate: true }, alertBox, body);
  const btn = h('button', { type: 'submit', class: 'btn btn-primary' }, submitText);
  btn.setAttribute('form', 'modal-form');
  form.id = 'modal-form';
  const m = modal({ title, size, body: form, footer: (close) => [h('button', { type: 'button', class: 'btn btn-outline-secondary', onclick: close }, 'Cancelar'), btn] });
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    const v = formValues(form);
    const errors = {};
    spec.forEach((f) => { if (f.required && !v[f.name] && f.type !== 'checkbox') errors[f.name] = 'Este campo es obligatorio'; });
    Object.assign(errors, validate(v));
    if (Object.keys(errors).length) {
      const fresh = build(v, errors);
      body.replaceWith(fresh);
      body = fresh;
      return;
    }
    busyButton(btn, true);
    alertBox.replaceChildren();
    try {
      await submit(v);
      m.close();
    } catch (err) {
      alertBox.replaceChildren(errorBox(err));
      if (err.fields) { const fresh = build(v, err.fields); body.replaceWith(fresh); body = fresh; }
      if (err.status === 409) toast(err.message, 'warning');
    } finally {
      busyButton(btn, false);
    }
  });
  return m;
}

export const nullIfEmpty = (v) => (v === '' || v === undefined ? null : v);
