import { test } from 'node:test';
import assert from 'node:assert/strict';
import { Store } from '../src/db.js';

test('links: one account per Discord user, one owner per account', () => {
  const store = new Store(':memory:');
  store.link('D1', 'uuid-1', 'Notch');
  assert.deepEqual({ ...store.linkOf('D1') }, { mcUuid: 'uuid-1', mcName: 'Notch' });
  assert.equal(store.ownerOf('uuid-1'), 'D1');
  assert.throws(() => store.link('D2', 'uuid-1', 'Notch'));
  assert.equal(store.unlink('D1'), true);
  assert.equal(store.unlink('D1'), false);
  assert.equal(store.ownerOf('uuid-1'), null);
});

test('invites: counted, left and rejoined members', () => {
  const store = new Store(':memory:');
  assert.equal(store.joined('G', 'M1', 'A', 'c', true), true);
  store.joined('G', 'M2', 'A', 'c', true);
  store.joined('G', 'M3', 'A', 'c', false);
  store.joined('G', 'M4', 'B', 'd', true);
  assert.equal(store.inviteCount('G', 'A'), 2);
  assert.equal(store.inviterOf('G', 'M1'), 'A');
  assert.equal(store.inviterOf('G', 'M3'), null);

  store.left('G', 'M1');
  assert.equal(store.inviteCount('G', 'A'), 1);
  assert.deepEqual({ ...store.inviteStats('G', 'A') }, { valid: 1, gone: 1, notCounted: 1 });

  // Coming back through someone else's invite keeps the first inviter
  assert.equal(store.joined('G', 'M1', 'B', 'd', true), false);
  assert.equal(store.inviteCount('G', 'A'), 2);
  assert.equal(store.inviteCount('G', 'B'), 1);

  assert.deepEqual(store.leaderboard('G').map(r => [r.inviterId, r.n]), [['A', 2], ['B', 1]]);
  assert.equal(store.inviteCount('OTHER', 'A'), 0);
  assert.deepEqual(store.inviters('G').sort(), ['A', 'B']);
});

test('settings round-trip as JSON', () => {
  const store = new Store(':memory:');
  assert.deepEqual(store.setting('thresholds', { SUPPORTER: 3 }), { SUPPORTER: 3 });
  store.setSetting('thresholds', { SUPPORTER: 5, BOOSTER: 12, CHAMPION: 30 });
  assert.equal(store.setting('thresholds').BOOSTER, 12);
});
