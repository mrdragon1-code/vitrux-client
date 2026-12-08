import { test } from 'node:test';
import assert from 'node:assert/strict';
import { generateKeyPairSync } from 'node:crypto';
import { signReward, tierFor, verifyReward } from '../src/rewards.js';

const { privateKey, publicKey } = generateKeyPairSync('ed25519');
const payload = { mcUuid: '069a79f4-44e9-4726-a5be-fca90e38aaf5', mcName: 'Notch', tier: 'BOOSTER', issuedAt: 1000, expiresAt: 5000 };

test('a signed code verifies and carries the payload', () => {
  const result = verifyReward(signReward(payload, privateKey), publicKey, 2000);
  assert.equal(result.tier, 'BOOSTER');
  assert.equal(result.mcUuid, payload.mcUuid);
});

test('expired, tampered or foreign codes fail', () => {
  const code = signReward(payload, privateKey);
  assert.equal(verifyReward(code, publicKey, 5000), null);
  const [body, signature] = code.split('.');
  const forged = Buffer.from(Buffer.from(body, 'base64url').toString().replace('BOOSTER', 'CHAMPION')).toString('base64url');
  assert.equal(verifyReward(`${forged}.${signature}`, publicKey, 2000), null);
  assert.equal(verifyReward(code, generateKeyPairSync('ed25519').publicKey, 2000), null);
  assert.equal(verifyReward('garbage', publicKey, 2000), null);
});

test('no code for tier NONE', () => {
  assert.throws(() => signReward({ ...payload, tier: 'NONE' }, privateKey));
});

test('tier follows the thresholds', () => {
  const t = { SUPPORTER: 3, BOOSTER: 10, CHAMPION: 25 };
  assert.deepEqual([0, 2, 3, 9, 10, 24, 25, 99].map(n => tierFor(n, t)),
    ['NONE', 'NONE', 'SUPPORTER', 'SUPPORTER', 'BOOSTER', 'BOOSTER', 'CHAMPION', 'CHAMPION']);
});
