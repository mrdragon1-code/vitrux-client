import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createHash } from 'node:crypto';
import { ALPHABET, CODE_LENGTH, PendingLinks, checkJoined, dashed, isMinecraftName, newCode, serverId } from '../src/links.js';

// Known values of the game's signed SHA-1 hex format (wiki.vg)
const minecraftDigest = text => {
  const digest = createHash('sha1').update(text).digest();
  let value = BigInt('0x' + digest.toString('hex'));
  if (digest[0] & 0x80) value -= 1n << 160n;
  return value.toString(16);
};

test('signed hex digest matches the known examples', () => {
  assert.equal(minecraftDigest('Notch'), '4ed1f46bbe04bc756bcb17c0c7ce3e4632f06a48');
  assert.equal(minecraftDigest('jeb_'), '-7c9d5b0044c130109a5d7b5fb5c317c02b4e28c1');
  assert.equal(minecraftDigest('simon'), '88e16a1019277b15d58faf0541e11910eb756f6');
});

test('serverId is that digest of the prefixed code', () => {
  assert.equal(serverId('ABCDEFGH'), minecraftDigest('vitrux-link:ABCDEFGH'));
});

test('codes use only the unambiguous alphabet', () => {
  for (let i = 0; i < 200; i++) {
    const code = newCode();
    assert.equal(code.length, CODE_LENGTH);
    for (const c of code) assert.ok(ALPHABET.includes(c));
  }
});

test('Minecraft names', () => {
  assert.ok(isMinecraftName('Notch'));
  assert.ok(isMinecraftName('a_b'));
  assert.ok(!isMinecraftName('ab'));
  assert.ok(!isMinecraftName('has space'));
  assert.ok(!isMinecraftName('x'.repeat(17)));
});

test('pending codes expire and are used once', () => {
  let now = 0;
  const pending = new PendingLinks(1000, () => now);
  const entry = pending.create('U', 'Notch');
  assert.equal(pending.get('U').code, entry.code);
  now = 1001;
  assert.equal(pending.get('U'), null);
  pending.create('U', 'Notch');
  pending.use('U');
  assert.equal(pending.get('U'), null);
});

test('checkJoined reads Mojang answers', async () => {
  const ok = async () => ({ status: 200, ok: true, json: async () => ({ id: '069a79f444e94726a5befca90e38aaf5', name: 'Notch' }) });
  assert.deepEqual(await checkJoined('Notch', 'ABCDEFGH', ok), { uuid: '069a79f4-44e9-4726-a5be-fca90e38aaf5', name: 'Notch' });
  assert.equal(await checkJoined('Notch', 'ABCDEFGH', async () => ({ status: 204, ok: true })), null);
  await assert.rejects(checkJoined('Notch', 'ABCDEFGH', async () => ({ status: 500, ok: false })));
  assert.equal(dashed('069a79f444e94726a5befca90e38aaf5'), '069a79f4-44e9-4726-a5be-fca90e38aaf5');
});
