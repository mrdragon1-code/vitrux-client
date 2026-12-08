// Vitrux Discord bot: counts who brought whom, links Minecraft accounts, hands out reward codes, posts the info post.

import 'dotenv/config';
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import { Client, Events, GatewayIntentBits } from 'discord.js';
import { Store } from './db.js';
import { PendingLinks } from './links.js';
import { privateKeyFrom } from './rewards.js';
import { countsForInviter, diffInvites, toInfoMap } from './invites.js';
import { createHandlers, definitions, VERIFY_BUTTON } from './commands.js';

const root = new URL('..', import.meta.url);
const readJson = path => JSON.parse(readFileSync(new URL(path, root), 'utf8'));
const log = message => console.log(`[${new Date().toISOString()}] ${message}`);

for (const name of ['DISCORD_TOKEN', 'REWARD_PRIVATE_KEY']) {
  if (!process.env[name]) {
    console.error(`${name} is missing from .env (see .env.example; npm run keygen makes the reward keys).`);
    process.exit(1);
  }
}

const config = readJson('config/config.json');
const store = new Store(process.env.DATABASE_PATH || fileURLToPath(new URL('data/vitrux.db', root)));
const pending = new PendingLinks(config.linkCodeMinutes * 60_000);
const handlers = createHandlers({
  store, pending, config, log,
  privateKey: privateKeyFrom(process.env.REWARD_PRIVATE_KEY),
  // Read on every /announce, so an edit to the file needs no restart
  announcement: () => readJson('config/announcement.json'),
});

const client = new Client({ intents: [GatewayIntentBits.Guilds, GatewayIntentBits.GuildMembers, GatewayIntentBits.GuildInvites] });

/** Invite use counts per guild, as last seen. */
const inviteCache = new Map();

async function cacheInvites(guild) {
  try {
    inviteCache.set(guild.id, toInfoMap(await guild.invites.fetch()));
  } catch (error) {
    log(`Cannot read the invites of ${guild.name}: ${error.message}. The bot needs the Manage Server permission.`);
  }
}

async function setUp(guild) {
  await cacheInvites(guild);
  await guild.commands.set(definitions).catch(error => log(`Cannot register commands in ${guild.name}: ${error.message}`));
}

client.once(Events.ClientReady, async ready => {
  log(`Logged in as ${ready.user.tag}, in ${ready.guilds.cache.size} server(s).`);
  for (const guild of ready.guilds.cache.values()) await setUp(guild);
});

client.on(Events.GuildCreate, setUp);

client.on(Events.InviteCreate, invite => {
  inviteCache.get(invite.guild?.id)?.set(invite.code, { code: invite.code, uses: invite.uses ?? 0, maxUses: invite.maxUses ?? 0, inviterId: invite.inviterId ?? null });
});

client.on(Events.InviteDelete, invite => {
  // An invite used up by the join that is being handled must stay for the diff; it vanishes from the next fetch anyway
  const cached = inviteCache.get(invite.guild?.id)?.get(invite.code);
  if (!cached) return;
  if (cached.maxUses > 0 && cached.uses + 1 >= cached.maxUses) cached.deletedAt = Date.now();
  else inviteCache.get(invite.guild.id).delete(invite.code);
});

// Joins are handled one at a time per server, so two members joining together cannot read the same "before"
const queues = new Map();
function inOrder(guildId, task) {
  const next = (queues.get(guildId) ?? Promise.resolve()).then(task).catch(error => log(`Join handling failed: ${error.stack ?? error}`));
  queues.set(guildId, next);
  return next;
}

client.on(Events.GuildMemberAdd, member => inOrder(member.guild.id, async () => {
  const before = inviteCache.get(member.guild.id) ?? new Map();
  let after;
  try {
    after = toInfoMap(await member.guild.invites.fetch());
  } catch (error) {
    log(`Cannot read invites after ${member.user.tag} joined: ${error.message}`);
    store.joined(member.guild.id, member.id, null, null, false);
    return;
  }
  inviteCache.set(member.guild.id, after);

  const invite = diffInvites(before, after);
  const counted = countsForInviter({
    inviterId: invite?.inviterId ?? null,
    memberId: member.id,
    isBot: member.user.bot,
    accountCreated: member.user.createdTimestamp,
    now: Date.now(),
    minAccountAgeDays: config.minAccountAgeDays,
  });
  const isNew = store.joined(member.guild.id, member.id, invite?.inviterId ?? null, invite?.code ?? null, counted);
  log(`${member.user.tag} joined${invite ? ` with ${invite.code} from ${invite.inviterId}` : ', invite unknown'}${isNew ? (counted ? ', counted' : ', not counted') : ', rejoin'}.`);
  // A rejoin counts again for the first inviter, whose role may have gone when this member left
  const inviter = isNew ? (counted ? invite.inviterId : null) : store.inviterOf(member.guild.id, member.id);
  if (inviter) await handlers.syncRoles(member.guild, inviter);
}));

client.on(Events.GuildMemberRemove, member => inOrder(member.guild.id, async () => {
  store.left(member.guild.id, member.id);
  const inviter = store.inviterOf(member.guild.id, member.id);
  if (inviter) await handlers.syncRoles(member.guild, inviter);
}));

client.on(Events.InteractionCreate, async interaction => {
  try {
    if (!interaction.inGuild()) return;
    if (interaction.isChatInputCommand()) await handlers.commands[interaction.commandName]?.(interaction);
    else if (interaction.isButton() && interaction.customId === VERIFY_BUTTON) await handlers.verify(interaction);
  } catch (error) {
    log(`Interaction ${interaction.isCommand?.() ? interaction.commandName : interaction.customId} failed: ${error.stack ?? error}`);
    const reply = { content: 'Something went wrong. Try again in a moment.', flags: 64 };
    if (interaction.deferred || interaction.replied) await interaction.editReply(reply.content).catch(() => {});
    else await interaction.reply(reply).catch(() => {});
  }
});

process.on('SIGINT', () => {
  client.destroy().finally(() => process.exit(0));
});

client.login(process.env.DISCORD_TOKEN);
