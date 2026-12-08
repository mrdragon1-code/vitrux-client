// Minecraft account links, proven the way a server checks a joining player: the client joins a "server" whose id comes
// from a one-time code, and the bot asks Mojang's session server whether that account did. No password or token ever
// reaches the bot.

import { createHash, randomInt } from 'node:crypto';

/** No 0, 1, I or O: they are easy to mistype. Must match DiscordLink.java. */
export const ALPHABET = 'ABCDEFGHJKLMNPQRSTUVWXYZ23456789';
export const CODE_LENGTH = 8;
const PREFIX = 'vitrux-link:';
const NAME = /^[A-Za-z0-9_]{3,16}$/;

export function isMinecraftName(name) {
  return NAME.test(name);
}

export function newCode() {
  let code = '';
  for (let i = 0; i < CODE_LENGTH; i++) code += ALPHABET[randomInt(ALPHABET.length)];
  return code;
}

/** The game's server id format: SHA-1 read as a signed (two's complement) number, in hexadecimal. */
export function serverId(code) {
  const digest = createHash('sha1').update(PREFIX + code, 'utf8').digest();
  let value = BigInt('0x' + digest.toString('hex'));
  if (digest[0] & 0x80) value -= 1n << 160n;
  return value.toString(16);
}

/** Codes waiting for the player to type them in the client and press Verify. */
export class PendingLinks {
  /** @param {number} ttlMs how long a code stays usable */
  constructor(ttlMs, now = () => Date.now()) {
    this.ttlMs = ttlMs;
    this.now = now;
    /** @type {Map<string, {code: string, mcName: string, created: number}>} by Discord id */
    this.byUser = new Map();
  }

  /** A new code for this Discord user, replacing any earlier one. */
  create(discordId, mcName) {
    const entry = { code: newCode(), mcName, created: this.now() };
    this.byUser.set(discordId, entry);
    return entry;
  }

  /** The user's code if it is still valid; it stays until used or expired, so Verify can be pressed again. */
  get(discordId) {
    const entry = this.byUser.get(discordId);
    if (!entry) return null;
    if (this.now() - entry.created > this.ttlMs) {
      this.byUser.delete(discordId);
      return null;
    }
    return entry;
  }

  use(discordId) {
    this.byUser.delete(discordId);
  }
}

/**
 * Asks Mojang whether this account just joined the code's server.
 * @returns {Promise<{uuid: string, name: string} | null>} null when it has not (yet)
 */
export async function checkJoined(mcName, code, fetchImpl = fetch) {
  const url = `https://sessionserver.mojang.com/session/minecraft/hasJoined?username=${encodeURIComponent(mcName)}&serverId=${encodeURIComponent(serverId(code))}`;
  const response = await fetchImpl(url, { signal: AbortSignal.timeout(10_000) });
  if (response.status === 204 || response.status === 404) return null;
  if (!response.ok) throw new Error(`Mojang answered ${response.status}`);
  const body = await response.json();
  return { uuid: dashed(body.id), name: body.name };
}

export function dashed(hex) {
  return `${hex.slice(0, 8)}-${hex.slice(8, 12)}-${hex.slice(12, 16)}-${hex.slice(16, 20)}-${hex.slice(20)}`;
}
