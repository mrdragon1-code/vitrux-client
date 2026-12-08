// Runs the slash command handlers against stand-ins for Discord's objects.
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { generateKeyPairSync } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { ChannelType } from 'discord.js';
import { createHandlers, definitions } from '../src/commands.js';
import { Store } from '../src/db.js';
import { PendingLinks } from '../src/links.js';
import { verifyReward } from '../src/rewards.js';

const { privateKey, publicKey } = generateKeyPairSync('ed25519');
const announcement = JSON.parse(readFileSync(new URL('../config/announcement.json', import.meta.url), 'utf8'));
const config = { thresholds: { SUPPORTER: 1, BOOSTER: 2, CHAMPION: 3 }, rewardDays: 30, linkCodeMinutes: 5, roles: { SUPPORTER: 'r1', BOOSTER: 'r2', CHAMPION: 'r3' }, announcementChannelId: 'news' };

function setUp() {
  const store = new Store(':memory:');
  const pending = new PendingLinks(60_000);
  const handlers = createHandlers({ store, pending, config, privateKey, log: () => {}, announcement: () => announcement });

  const roles = new Set();
  const member = { roles: { cache: { has: id => roles.has(id) }, add: async id => roles.add(id), remove: async id => roles.delete(id) } };
  const posts = [];
  const channel = {
    id: 'news', type: ChannelType.GuildText, isTextBased: () => true, toString: () => '#news',
    send: async message => { const post = { id: `p${posts.length}`, ...message, edit: async next => Object.assign(post, next) }; posts.push(post); return post; },
    messages: { fetch: async id => posts.find(post => post.id === id) },
  };
  const guild = { id: 'G', members: { fetch: async () => member }, channels: { fetch: async () => channel } };

  const interaction = ({ options = {}, admin = false, dm = true } = {}) => {
    const sent = [];
    const direct = [];
    const say = async message => sent.push(typeof message === 'string' ? { content: message } : message);
    const it = {
      guildId: 'G', guild, sent, direct, deferred: false,
      user: { id: 'U', send: async text => { if (!dm) throw new Error('closed'); direct.push(text); } },
      memberPermissions: { has: () => admin },
      options: { getString: n => options[n] ?? null, getInteger: n => options[n] ?? null, getUser: n => options[n] ?? null, getChannel: n => options[n] ?? null, getBoolean: n => options[n] ?? null },
      reply: say,
      deferReply: async () => { it.deferred = true; },
      editReply: say,
      last: () => sent.at(-1).content,
    };
    return it;
  };
  return { store, pending, handlers, roles, posts, interaction };
}

test('every defined command has a handler', () => {
  const { handlers } = setUp();
  assert.deepEqual(definitions.map(d => d.name).sort(), Object.keys(handlers.commands).sort());
});

test('/link gives a code and a Verify button', async () => {
  const { handlers, pending, interaction } = setUp();
  const it = interaction({ options: { 'minecraft-name': 'Notch' } });
  await handlers.commands.link(it);
  assert.match(it.last(), new RegExp(`\\.link ${pending.get('U').code}`));
  assert.equal(it.sent[0].components.length, 1);

  const bad = interaction({ options: { 'minecraft-name': 'no spaces' } });
  await handlers.commands.link(bad);
  assert.match(bad.last(), /not a Minecraft name/);
});

test('/reward needs a link and invites, then sends a code that verifies and gives the roles', async () => {
  const { store, handlers, roles, interaction } = setUp();
  let it = interaction();
  await handlers.commands.reward(it);
  assert.match(it.last(), /Link your Minecraft account/);

  store.link('U', 'uuid-1', 'Notch');
  it = interaction();
  await handlers.commands.reward(it);
  assert.match(it.last(), /No reward yet/);

  store.joined('G', 'M1', 'U', 'c', true);
  store.joined('G', 'M2', 'U', 'c', true);
  it = interaction();
  await handlers.commands.reward(it);
  const code = it.direct[0].match(/\.reward (\S+?)`/)[1];
  assert.equal(verifyReward(code, publicKey).tier, 'BOOSTER');
  assert.deepEqual([...roles].sort(), ['r1', 'r2']);

  // A second account gets no code while the first one's is valid
  store.link('U', 'uuid-2', 'Friend');
  it = interaction();
  await handlers.commands.reward(it);
  assert.match(it.last(), /already have a code for \*\*Notch\*\*/);

  // With direct messages closed the code comes in the private reply
  store.link('U', 'uuid-1', 'Notch');
  it = interaction({ dm: false });
  await handlers.commands.reward(it);
  assert.match(it.last(), /\.reward /);
});

test('/invites and /leaderboard report the counts', async () => {
  const { store, handlers, interaction } = setUp();
  store.joined('G', 'M1', 'U', 'c', true);
  let it = interaction();
  await handlers.commands.invites(it);
  assert.match(it.last(), /\*\*1\*\* counted invites.*Supporter.*1 more for Booster/);
  it = interaction();
  await handlers.commands.leaderboard(it);
  assert.match(it.sent[0].embeds[0].data.description, /<@U>: 1/);
});

test('/rewards-config is for admins and moves the roles at once', async () => {
  const { store, handlers, roles, interaction } = setUp();
  store.joined('G', 'M1', 'U', 'c', true);
  await handlers.syncRoles({ id: 'G', members: { fetch: async () => null } }, 'U');
  let it = interaction({ options: { supporter: 1 } });
  await handlers.commands['rewards-config'](it);
  assert.match(it.last(), /Manage Server/);

  it = interaction({ admin: true });
  await handlers.commands['rewards-config'](it);
  assert.equal(roles.size, 0);
  it = interaction({ admin: true, options: { booster: 5, champion: 9, supporter: 2 } });
  await handlers.commands['rewards-config'](it);
  assert.match(it.last(), /Supporter 2, Booster 5, Champion 9/);
  assert.equal(store.setting('thresholds').BOOSTER, 5);
});

test('/announce posts once and then updates the same post', async () => {
  const { handlers, posts, interaction } = setUp();
  let it = interaction();
  await handlers.commands.announce(it);
  assert.equal(posts.length, 0);

  it = interaction({ admin: true });
  await handlers.commands.announce(it);
  assert.match(it.last(), /Posted/);
  it = interaction({ admin: true });
  await handlers.commands.announce(it);
  assert.match(it.last(), /Updated/);
  assert.equal(posts.length, 1);
  assert.equal(posts[0].embeds[0].title, 'Vitrux Client');
});

test('Verify without a pending code says so; Mojang saying no keeps the code', async () => {
  const { handlers, pending, interaction } = setUp();
  let it = interaction();
  await handlers.verify(it);
  assert.match(it.last(), /run out/);

  const realFetch = globalThis.fetch;
  globalThis.fetch = async () => ({ status: 204, ok: true });
  try {
    pending.create('U', 'Notch');
    it = interaction();
    await handlers.verify(it);
    assert.match(it.last(), /no record/);
    assert.ok(pending.get('U'));
  } finally {
    globalThis.fetch = realFetch;
  }
});
