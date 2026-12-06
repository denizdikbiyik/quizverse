// Unit tests for the app's TR/EN dictionaries — plain Node, no extra packages:
//   node --experimental-strip-types --test tests/        (npm run test:unit)
// The badge test is a small cross-service contract test: it reads the badge catalog from the
// engagement-service source and checks that the app can show every badge in both languages.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { tr, en, lookup, formatText } from '../src/locales.ts';

const placeholders = (s) => [...s.matchAll(/\{(\w+)\}/g)].map((m) => m[1]).sort();

test('both languages define exactly the same keys', () => {
  const missingInEn = Object.keys(tr).filter((k) => !(k in en));
  const extraInEn = Object.keys(en).filter((k) => !(k in tr));
  assert.deepEqual(missingInEn, [], 'keys missing in English');
  assert.deepEqual(extraInEn, [], 'keys only in English');
});

test('no text is empty', () => {
  for (const [lang, dict] of [['tr', tr], ['en', en]]) {
    for (const [k, v] of Object.entries(dict)) assert.ok(v.trim().length > 0, `${lang}:${k} is empty`);
  }
});

test('placeholders such as {n} are the same in both languages', () => {
  for (const k of Object.keys(tr)) {
    assert.deepEqual(placeholders(en[k]), placeholders(tr[k]), `placeholder mismatch in "${k}"`);
  }
});

test('formatText fills variables and blanks missing ones', () => {
  assert.equal(formatText('{n} günlük seri', { n: 3 }), '3 günlük seri');
  assert.equal(formatText('{a}-{b}', { a: 1 }), '1-');
  assert.equal(formatText('sabit metin'), 'sabit metin');
});

test('lookup falls back to the key for unknown keys (visible, never a crash)', () => {
  assert.equal(lookup('en', 'no.such.key'), 'no.such.key');
  assert.equal(lookup('tr', 'common.retry'), tr['common.retry']);
  assert.notEqual(lookup('en', 'common.retry'), lookup('tr', 'common.retry'));
});

test('every backend error code the app shows has a text', () => {
  for (const code of ['NETWORK', 'UNAUTHORIZED', 'ALREADY_TAKEN', 'NOT_COMPLETED', 'ALREADY_REPORTED', 'TOO_MANY_REPORTS', 'SERVICE_UNAVAILABLE']) {
    assert.ok(`err.${code}` in tr, `err.${code} missing`);
  }
});

test('contract: every badge of engagement-service has a name and a description in both languages', () => {
  const rules = readFileSync(fileURLToPath(new URL('../../../services/engagement-service/src/main/java/com/quizverse/engagement/domain/Rules.java', import.meta.url)), 'utf8');
  const body = rules.match(/enum Badge\s*\{([^}]*)\}/)[1];
  const badges = body.split(',').map((s) => s.trim()).filter(Boolean);
  assert.equal(badges.length, 12);
  for (const b of badges) {
    for (const [lang, dict] of [['tr', tr], ['en', en]]) {
      assert.ok(`badge.${b}` in dict, `${lang}: badge.${b} missing`);
      assert.ok(`badge.${b}.d` in dict, `${lang}: badge.${b}.d missing`);
    }
  }
});
