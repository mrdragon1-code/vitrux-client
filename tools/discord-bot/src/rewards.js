// Reward codes: base64url(payload JSON) + "." + base64url(Ed25519 signature of the first part).
// The client checks them offline with the public key built into it (RewardKeys.java).

import { createPrivateKey, createPublicKey, sign, verify } from 'node:crypto';

export const VERSION = 1;
export const TIERS = ['NONE', 'SUPPORTER', 'BOOSTER', 'CHAMPION'];

/** @typedef {{mcUuid: string, mcName: string, tier: string, issuedAt: number, expiresAt: number}} RewardPayload */

/** @param {string} pkcs8Base64 */
export function privateKeyFrom(pkcs8Base64) {
  return createPrivateKey({ key: Buffer.from(pkcs8Base64, 'base64'), format: 'der', type: 'pkcs8' });
}

/** @param {string} spkiBase64 */
export function publicKeyFrom(spkiBase64) {
  return createPublicKey({ key: Buffer.from(spkiBase64, 'base64'), format: 'der', type: 'spki' });
}

/**
 * @param {RewardPayload} payload
 * @param {import('node:crypto').KeyObject} privateKey
 */
export function signReward(payload, privateKey) {
  if (!TIERS.includes(payload.tier) || payload.tier === 'NONE') throw new Error(`No reward for tier ${payload.tier}`);
  const json = JSON.stringify({
    v: VERSION,
    mcUuid: payload.mcUuid,
    mcName: payload.mcName,
    tier: payload.tier,
    issuedAt: payload.issuedAt,
    expiresAt: payload.expiresAt,
  });
  const body = Buffer.from(json, 'utf8').toString('base64url');
  const signature = sign(null, Buffer.from(body, 'ascii'), privateKey).toString('base64url');
  return `${body}.${signature}`;
}

/**
 * The bot's own check, the same as the client's except for the account.
 * @returns {RewardPayload | null}
 */
export function verifyReward(code, publicKey, now = Date.now()) {
  const parts = code.trim().split('.');
  if (parts.length !== 2) return null;
  let valid;
  try {
    valid = verify(null, Buffer.from(parts[0], 'ascii'), publicKey, Buffer.from(parts[1], 'base64url'));
  } catch {
    return null;
  }
  if (!valid) return null;
  const payload = JSON.parse(Buffer.from(parts[0], 'base64url').toString('utf8'));
  if (payload.v !== VERSION || now >= payload.expiresAt) return null;
  return payload;
}

/**
 * The highest tier the count reaches.
 * @param {number} count
 * @param {{SUPPORTER: number, BOOSTER: number, CHAMPION: number}} thresholds
 */
export function tierFor(count, thresholds) {
  let tier = 'NONE';
  for (const name of ['SUPPORTER', 'BOOSTER', 'CHAMPION']) {
    if (count >= thresholds[name]) tier = name;
  }
  return tier;
}
