// Makes the bot's reward signing key. The private key goes into .env (never share or commit it);
// the public key goes into the client, in RewardKeys.java.

import { generateKeyPairSync } from 'node:crypto';
import { existsSync, readFileSync, writeFileSync } from 'node:fs';

const envPath = new URL('../.env', import.meta.url);
const existing = existsSync(envPath) ? readFileSync(envPath, 'utf8') : '';
if (/^REWARD_PRIVATE_KEY=.+/m.test(existing)) {
  console.error('.env already has a REWARD_PRIVATE_KEY. Remove it first to make a new one: every code given so far stops working.');
  process.exit(1);
}

const { privateKey, publicKey } = generateKeyPairSync('ed25519');
const privateBase64 = privateKey.export({ format: 'der', type: 'pkcs8' }).toString('base64');
const publicBase64 = publicKey.export({ format: 'der', type: 'spki' }).toString('base64');

const lines = existing.split(/\r?\n/).filter(line => line && !line.startsWith('REWARD_PUBLIC_KEY='));
lines.push(`REWARD_PRIVATE_KEY=${privateBase64}`, `REWARD_PUBLIC_KEY=${publicBase64}`);
writeFileSync(envPath, lines.join('\n') + '\n', { mode: 0o600 });

console.log('Private key written to .env.');
console.log('Public key, for PUBLIC_KEY in src/main/java/dev/vitrux/client/systems/rewards/RewardKeys.java:');
console.log(publicBase64);
