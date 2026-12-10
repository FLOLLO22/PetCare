import { loginView, registerView } from './views/auth.js';
import { homeView } from './views/home.js';
import { petFormView, petsView } from './views/pets.js';
import { petView } from './views/pet.js';
import { remindersView } from './views/reminders.js';
import { patientsView } from './views/vet.js';
import { clinicView } from './views/clinic.js';
import { adminView } from './views/admin.js';
import { profileView } from './views/profile.js';
import { publicTagView } from './views/public-tag.js';

// offline: true → disponible sin conexión con los datos guardados en el dispositivo.
export const routes = [
  { pattern: /^\/login$/, view: loginView, public: true },
  { pattern: /^\/registro$/, view: registerView, public: true },
  { pattern: /^\/p\/(?<token>[A-Za-z0-9_-]{1,64})$/, view: publicTagView, public: true },
  { pattern: /^\/$/, view: homeView, offline: true },
  { pattern: /^\/mascotas$/, view: petsView, offline: true },
  { pattern: /^\/mascotas\/nueva$/, view: petFormView },
  { pattern: /^\/mascotas\/(?<id>\d+)\/editar$/, view: petFormView },
  { pattern: /^\/mascotas\/(?<id>\d+)$/, view: petView, offline: true },
  { pattern: /^\/recordatorios$/, view: remindersView, offline: true },
  { pattern: /^\/pacientes$/, view: patientsView },
  { pattern: /^\/clinica$/, view: clinicView },
  { pattern: /^\/admin$/, view: adminView },
  { pattern: /^\/perfil$/, view: profileView },
];
