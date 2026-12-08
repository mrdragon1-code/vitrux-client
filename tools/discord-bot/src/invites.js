// Works out which invite a new member used: Discord does not say, so the bot compares each invite's use count before
// and after the join.

/** @typedef {{code: string, uses: number, maxUses: number, inviterId: string | null, deletedAt?: number}} InviteInfo */

/** How long before a join is handled Discord may report the invite it used up as deleted. */
const USED_UP_WINDOW_MS = 10_000;

/**
 * @param {Map<string, InviteInfo>} before invites by code, as cached before the join
 * @param {Map<string, InviteInfo>} after invites by code, fetched right after the join
 * @param {number} now when the join is handled
 * @returns {InviteInfo | null} the invite used, or null when it cannot be told (vanity link, several at once, unknown)
 */
export function diffInvites(before, after, now = Date.now()) {
  const used = [];
  for (const [code, invite] of after) {
    const old = before.get(code);
    if ((old ? old.uses : 0) < invite.uses) used.push(invite);
  }
  if (used.length === 1) return used[0];
  if (used.length > 1) return null;

  // An invite that reached its last use disappears instead of counting up. One deleted by hand one use short of its
  // limit looks the same, except that its deletion was not just now
  const gone = [...before.values()].filter(old => !after.has(old.code) && old.maxUses > 0 && old.uses + 1 >= old.maxUses
    && (old.deletedAt === undefined || now - old.deletedAt <= USED_UP_WINDOW_MS));
  return gone.length === 1 ? gone[0] : null;
}

/** @param {import('discord.js').Collection<string, import('discord.js').Invite>} invites */
export function toInfoMap(invites) {
  const map = new Map();
  for (const invite of invites.values()) map.set(invite.code, { code: invite.code, uses: invite.uses ?? 0, maxUses: invite.maxUses ?? 0, inviterId: invite.inviterId ?? null });
  return map;
}

/**
 * Whether a join counts for the inviter: not themself, not a bot, not a fresh account (often an alt made to farm invites).
 * @param {{inviterId: string | null, memberId: string, isBot: boolean, accountCreated: number, now: number, minAccountAgeDays: number}} join
 */
export function countsForInviter(join) {
  if (!join.inviterId || join.inviterId === join.memberId || join.isBot) return false;
  return join.now - join.accountCreated >= join.minAccountAgeDays * 86_400_000;
}
