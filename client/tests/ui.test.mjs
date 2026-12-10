import { test } from 'node:test';
import assert from 'node:assert/strict';
import { ageText, isoToday, fmtDate } from '../public/js/ui.js';

test('isoToday devuelve fecha local YYYY-MM-DD', () => {
  assert.match(isoToday(), /^\d{4}-\d{2}-\d{2}$/);
});

test('ageText calcula meses o años y marca la fecha aproximada', () => {
  const d = new Date();
  d.setMonth(d.getMonth() - 5);
  const iso = `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(Math.min(d.getDate(), 28)).padStart(2, '0')}`;
  assert.match(ageText(iso, false), /mes/);
  assert.match(ageText('2015-01-01', true), /año\(s\) \(aprox\.\)/);
  assert.equal(ageText(null), 'Edad desconocida');
});

test('fmtDate no se desfasa por zona horaria', () => {
  assert.match(fmtDate('2026-01-05'), /5/);
});
