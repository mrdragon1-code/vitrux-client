// Writes test/fixtures/reward-vector.json: codes and link server ids made by the bot, for the client's own test
// (RewardCodeHarness.java) to check that both sides agree. Uses a fixed test key, never the real one.

import { createPrivateKey, createPublicKey } from 'node:crypto';
import { writeFileSync } from 'node:fs';
import { signReward } from '../src/rewards.js';
import { serverId } from '../src/links.js';

const TEST_SEED = Buffer.alloc(32, 7);
const privateKey = createPrivateKey({ key: Buffer.concat([Buffer.from('302e020100300506032b657004220420', 'hex'), TEST_SEED]), format: 'der', type: 'pkcs8' });
const publicKey = createPublicKey(privateKey).export({ format: 'der', type: 'spki' }).toString('base64');

const account = { mcUuid: '069a79f4-44e9-4726-a5be-fca90e38aaf5', mcName: 'Notch' };
const issuedAt = Date.UTC(2026, 11, 1);
const valid = signReward({ ...account, tier: 'BOOSTER', issuedAt, expiresAt: Date.UTC(2100, 0, 1) }, privateKey);
const expired = signReward({ ...account, tier: 'SUPPORTER', issuedAt, expiresAt: Date.UTC(2026, 11, 2) }, privateKey);
const [body, signature] = valid.split('.');
const otherBody = Buffer.from(Buffer.from(body, 'base64url').toString('utf8').replace('BOOSTER', 'CHAMPION')).toString('base64url');

const vector = {
  publicKey,
  account,
  valid: { code: valid, tier: 'BOOSTER' },
  expired: { code: expired },
  tampered: { code: `${otherBody}.${signature}` },
  serverIds: Object.fromEntries(['ABCDEFGH', 'ZZZZ2222', 'K7M9P3QX', 'HJKLMNPQ'].map(code => [code, serverId(code)])),
};

const out = new URL('../test/fixtures/reward-vector.json', import.meta.url);
writeFileSync(out, JSON.stringify(vector, null, 2) + '\n');
console.log(`Wrote ${out.pathname}`);
