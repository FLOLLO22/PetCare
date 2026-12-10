// Descarga y guarda en el dispositivo la copia de consulta offline (solo si el propietario la autorizó).
import { api } from './api.js';
import { offline } from './offline-store.js';
import { state } from './session.js';

const MAX_PETS = 30;

export async function syncOffline() {
  const u = state.user;
  if (!u || !offline.enabledFor(u.id) || !navigator.onLine) return false;
  const pets = (await api.get('/pets')).slice(0, MAX_PETS);
  const cards = {};
  for (const p of pets) {
    const [vaccinations, dewormings] = await Promise.all([api.get(`/pets/${p.id}/vaccinations`), api.get(`/pets/${p.id}/dewormings`)]);
    // Solo lo necesario para el carnet; sin notas libres.
    cards[p.id] = {
      vaccinations: vaccinations.map(({ id, vaccine, appliedOn, nextDueOn, confirmed, vetName, clinicName }) => ({ id, vaccine, appliedOn, nextDueOn, confirmed, vetName, clinicName })),
      dewormings: dewormings.map(({ id, product, kind, appliedOn, nextDueOn, confirmed, vetName, clinicName }) => ({ id, product, kind, appliedOn, nextDueOn, confirmed, vetName, clinicName })),
    };
  }
  const reminders = await api.get('/reminders', { status: 'PENDING', days: 60 });
  const basic = pets.map(({ id, name, species, breed, birthDate, birthDateEstimated, sex, color, distinguishingMarks, microchip, currentWeightKg, currentWeightOn }) =>
    ({ id, name, species, breed, birthDate, birthDateEstimated, sex, color, distinguishingMarks, microchip, currentWeightKg, currentWeightOn }));
  await offline.save(u.id, { pets: basic, cards, reminders });
  return true;
}

export async function offlineSnapshot() {
  const o = offline.owner();
  return o ? offline.load(o.id) : null;
}
