import { test } from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import { buildAnnouncement } from '../src/announcement.js';

const real = JSON.parse(readFileSync(new URL('../config/announcement.json', import.meta.url), 'utf8'));

test('the shipped announcement fits Discord', () => {
  const { embed, problems } = buildAnnouncement(real);
  assert.deepEqual(problems, []);
  assert.equal(embed.color, 0x2bb3a3);
  assert.equal(embed.fields.length, real.fields.length);
});

test('too long or empty parts are reported', () => {
  const { problems } = buildAnnouncement({ title: '', description: 'x'.repeat(4097), fields: [{ name: 'a', value: 'y'.repeat(1025) }] });
  assert.equal(problems.length, 3);
});
