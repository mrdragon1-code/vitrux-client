// Everything the bot keeps, in one SQLite file (Node's built-in driver). Only what members link or do in the server:
// Discord ids, the Minecraft account a member proved, and who invited whom.

import { DatabaseSync } from 'node:sqlite';
import { mkdirSync } from 'node:fs';
import { dirname } from 'node:path';

export class Store {
  /** @param {string} path a file, or ':memory:' for tests */
  constructor(path) {
    if (path !== ':memory:') mkdirSync(dirname(path), { recursive: true });
    this.db = new DatabaseSync(path);
    this.db.exec(`
      CREATE TABLE IF NOT EXISTS links (
        discord_id TEXT PRIMARY KEY,
        mc_uuid TEXT NOT NULL UNIQUE,
        mc_name TEXT NOT NULL,
        linked_at INTEGER NOT NULL
      );
      CREATE TABLE IF NOT EXISTS members (
        guild_id TEXT NOT NULL,
        member_id TEXT NOT NULL,
        inviter_id TEXT,
        code TEXT,
        counted INTEGER NOT NULL,
        joined_at INTEGER NOT NULL,
        left_at INTEGER,
        PRIMARY KEY (guild_id, member_id)
      );
      CREATE TABLE IF NOT EXISTS settings (
        key TEXT PRIMARY KEY,
        value TEXT NOT NULL
      );
    `);
  }

  // Links

  link(discordId, mcUuid, mcName, now = Date.now()) {
    this.db.prepare('INSERT INTO links (discord_id, mc_uuid, mc_name, linked_at) VALUES (?, ?, ?, ?) ON CONFLICT(discord_id) DO UPDATE SET mc_uuid = excluded.mc_uuid, mc_name = excluded.mc_name, linked_at = excluded.linked_at')
      .run(discordId, mcUuid, mcName, now);
  }

  unlink(discordId) {
    return this.db.prepare('DELETE FROM links WHERE discord_id = ?').run(discordId).changes > 0;
  }

  linkOf(discordId) {
    return this.db.prepare('SELECT mc_uuid AS mcUuid, mc_name AS mcName FROM links WHERE discord_id = ?').get(discordId) ?? null;
  }

  ownerOf(mcUuid) {
    return this.db.prepare('SELECT discord_id AS discordId FROM links WHERE mc_uuid = ?').get(mcUuid)?.discordId ?? null;
  }

  // Invites

  /** A member joined. Someone coming back keeps the inviter of their first join, so a rejoin never counts twice. */
  joined(guildId, memberId, inviterId, code, counted, now = Date.now()) {
    const known = this.db.prepare('SELECT 1 FROM members WHERE guild_id = ? AND member_id = ?').get(guildId, memberId);
    if (known) {
      this.db.prepare('UPDATE members SET left_at = NULL WHERE guild_id = ? AND member_id = ?').run(guildId, memberId);
      return false;
    }
    this.db.prepare('INSERT INTO members (guild_id, member_id, inviter_id, code, counted, joined_at) VALUES (?, ?, ?, ?, ?, ?)')
      .run(guildId, memberId, inviterId, code, counted ? 1 : 0, now);
    return true;
  }

  left(guildId, memberId, now = Date.now()) {
    this.db.prepare('UPDATE members SET left_at = ? WHERE guild_id = ? AND member_id = ?').run(now, guildId, memberId);
  }

  /** Who brought this member, when the join counted. */
  inviterOf(guildId, memberId) {
    return this.db.prepare('SELECT inviter_id AS id FROM members WHERE guild_id = ? AND member_id = ? AND counted = 1').get(guildId, memberId)?.id ?? null;
  }

  /** Everyone who ever brought someone to this server. */
  inviters(guildId) {
    return this.db.prepare('SELECT DISTINCT inviter_id AS id FROM members WHERE guild_id = ? AND inviter_id IS NOT NULL').all(guildId).map(row => row.id);
  }

  /** People this member brought who count and are still in the server. */
  inviteCount(guildId, inviterId) {
    return this.db.prepare('SELECT COUNT(*) AS n FROM members WHERE guild_id = ? AND inviter_id = ? AND counted = 1 AND left_at IS NULL').get(guildId, inviterId).n;
  }

  inviteStats(guildId, inviterId) {
    return this.db.prepare(`SELECT
        SUM(counted = 1 AND left_at IS NULL) AS valid,
        SUM(left_at IS NOT NULL) AS gone,
        SUM(counted = 0) AS notCounted
      FROM members WHERE guild_id = ? AND inviter_id = ?`).get(guildId, inviterId);
  }

  leaderboard(guildId, limit = 10) {
    return this.db.prepare(`SELECT inviter_id AS inviterId, COUNT(*) AS n FROM members
      WHERE guild_id = ? AND inviter_id IS NOT NULL AND counted = 1 AND left_at IS NULL
      GROUP BY inviter_id ORDER BY n DESC, MIN(joined_at) ASC LIMIT ?`).all(guildId, limit);
  }

  // Small settings the admins change from Discord

  setting(key, fallback = null) {
    const row = this.db.prepare('SELECT value FROM settings WHERE key = ?').get(key);
    return row ? JSON.parse(row.value) : fallback;
  }

  setSetting(key, value) {
    this.db.prepare('INSERT INTO settings (key, value) VALUES (?, ?) ON CONFLICT(key) DO UPDATE SET value = excluded.value').run(key, JSON.stringify(value));
  }
}
