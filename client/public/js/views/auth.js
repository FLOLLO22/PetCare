import { api } from '../api.js';
import { startSession, state } from '../session.js';
import { syncOffline } from '../offline-sync.js';
import { busyButton, errorBox, field, formValues, h, icon } from '../ui.js';

const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const PASSWORD = /^(?=.*[A-Za-z])(?=.*\d).{8,72}$/;

function card(title, subtitle, ...content) {
  return h('div', { class: 'min-vh-100 d-flex align-items-center justify-content-center p-3' },
    h('div', { class: 'card p-4 w-100', style: 'max-width:440px' },
      h('div', { class: 'text-center mb-3' }, h('img', { src: '/icons/icon-192.png', alt: '', width: 64, height: 64 }),
        h('h1', { class: 'h4 mt-2 mb-0' }, title), h('p', { class: 'text-secondary small mb-0' }, subtitle)),
      ...content));
}

function authForm(fields, submitText, onSubmit) {
  const alertBox = h('div');
  const btn = h('button', { type: 'submit', class: 'btn btn-primary w-100' }, submitText);
  const form = h('form', { novalidate: true }, alertBox, ...fields(), btn);
  form.addEventListener('submit', async (e) => {
    e.preventDefault();
    busyButton(btn, true);
    alertBox.replaceChildren();
    try {
      await onSubmit(formValues(form), (errors) => {
        const fresh = fields(errors);
        form.replaceChildren(alertBox, ...fresh, btn);
      });
    } catch (err) {
      alertBox.replaceChildren(errorBox(err));
    } finally {
      busyButton(btn, false);
    }
  });
  return form;
}

export function loginView() {
  if (state.user) { location.hash = '#/'; return h('div'); }
  let values = { email: '', password: '' };
  const fields = (errors = {}) => [
    field({ id: 'email', label: 'Correo', error: errors.email, input: h('input', { id: 'email', name: 'email', type: 'email', autocomplete: 'email', class: 'form-control', value: values.email }) }),
    field({ id: 'password', label: 'Contraseña', error: errors.password, input: h('input', { id: 'password', name: 'password', type: 'password', autocomplete: 'current-password', class: 'form-control' }) }),
  ];
  return card('Bienvenido a PetCare', 'Carnet digital y expediente de tus mascotas',
    authForm(fields, 'Entrar', async (v, showErrors) => {
      values = v;
      const errors = {};
      if (!EMAIL.test(v.email)) errors.email = 'Escribe un correo válido';
      if (!v.password) errors.password = 'Escribe tu contraseña';
      if (Object.keys(errors).length) return showErrors(errors);
      startSession(await api.post('/auth/login', { email: v.email, password: v.password }));
      syncOffline().catch(() => {});
      location.hash = '#/';
    }),
    h('p', { class: 'text-center small mt-3 mb-0' }, '¿No tienes cuenta? ', h('a', { href: '#/registro' }, 'Regístrate')),
    h('p', { class: 'text-center small text-secondary mt-2 mb-0' }, icon('info-circle', 'me-1'), 'Los veterinarios también se registran aquí y luego solicitan validar su cédula.'));
}

export function registerView() {
  if (state.user) { location.hash = '#/'; return h('div'); }
  let values = { name: '', email: '' };
  const fields = (errors = {}) => [
    field({ id: 'name', label: 'Nombre completo', error: errors.name, input: h('input', { id: 'name', name: 'name', autocomplete: 'name', class: 'form-control', maxlength: 120, value: values.name }) }),
    field({ id: 'email', label: 'Correo', error: errors.email, input: h('input', { id: 'email', name: 'email', type: 'email', autocomplete: 'email', class: 'form-control', value: values.email }) }),
    field({ id: 'password', label: 'Contraseña', hint: 'Mínimo 8 caracteres, con letras y números', error: errors.password, input: h('input', { id: 'password', name: 'password', type: 'password', autocomplete: 'new-password', class: 'form-control' }) }),
    field({ id: 'confirm', label: 'Confirmar contraseña', error: errors.confirm, input: h('input', { id: 'confirm', name: 'confirm', type: 'password', autocomplete: 'new-password', class: 'form-control' }) }),
  ];
  return card('Crear cuenta', 'Gratis para propietarios de mascotas',
    authForm(fields, 'Crear cuenta', async (v, showErrors) => {
      values = v;
      const errors = {};
      if (!v.name) errors.name = 'Tu nombre es obligatorio';
      if (!EMAIL.test(v.email)) errors.email = 'Escribe un correo válido';
      if (!PASSWORD.test(v.password)) errors.password = 'Mínimo 8 caracteres, con letras y números';
      if (v.password !== v.confirm) errors.confirm = 'Las contraseñas no coinciden';
      if (Object.keys(errors).length) return showErrors(errors);
      startSession(await api.post('/auth/register', { name: v.name, email: v.email, password: v.password }));
      location.hash = '#/';
    }),
    h('p', { class: 'text-center small mt-3 mb-0' }, h('a', { href: '#/login' }, 'Ya tengo cuenta')));
}
