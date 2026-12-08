import { test } from 'node:test';
import assert from 'node:assert/strict';
import { countsForInviter, diffInvites } from '../src/invites.js';

const inv = (code, uses, inviterId = 'A', maxUses = 0) => [code, { code, uses, maxUses, inviterId }];
const DAY = 86_400_000;

test('finds the one invite whose uses went up', () => {
  const before = new Map([inv('aaa', 2), inv('bbb', 5, 'B')]);
  const after = new Map([inv('aaa', 2), inv('bbb', 6, 'B')]);
  assert.equal(diffInvites(before, after).inviterId, 'B');
});

test('a brand new invite used at once counts', () => {
  assert.equal(diffInvites(new Map(), new Map([inv('new', 1, 'C')])).code, 'new');
});

test('two invites going up at once cannot be told apart', () => {
  const before = new Map([inv('aaa', 1), inv('bbb', 1)]);
  const after = new Map([inv('aaa', 2), inv('bbb', 2)]);
  assert.equal(diffInvites(before, after), null);
});

test('an invite that reached its last use and vanished is the one', () => {
  const before = new Map([inv('one', 0, 'D', 1), inv('aaa', 3)]);
  const after = new Map([inv('aaa', 3)]);
  assert.equal(diffInvites(before, after).inviterId, 'D');
});

test('a vanished invite with uses left is not taken as used', () => {
  const before = new Map([inv('many', 1, 'D', 10)]);
  assert.equal(diffInvites(before, new Map()), null);
});

test('a one-use-short invite deleted long before the join is not taken as used', () => {
  const before = new Map([['one', { code: 'one', uses: 0, maxUses: 1, inviterId: 'D', deletedAt: 1000 }]]);
  assert.equal(diffInvites(before, new Map(), 2000).inviterId, 'D');
  assert.equal(diffInvites(before, new Map(), 60_000), null);
});

test('nothing changed means unknown (vanity link)', () => {
  const before = new Map([inv('aaa', 1)]);
  assert.equal(diffInvites(before, new Map([inv('aaa', 1)])), null);
});

test('counts only real people with older accounts, not self or bots', () => {
  const base = { inviterId: 'A', memberId: 'M', isBot: false, accountCreated: 0, now: 30 * DAY, minAccountAgeDays: 7 };
  assert.equal(countsForInviter(base), true);
  assert.equal(countsForInviter({ ...base, accountCreated: 25 * DAY }), false);
  assert.equal(countsForInviter({ ...base, isBot: true }), false);
  assert.equal(countsForInviter({ ...base, memberId: 'A' }), false);
  assert.equal(countsForInviter({ ...base, inviterId: null }), false);
});
