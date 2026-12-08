// Slash commands and the Verify button.

import {
  ActionRowBuilder, ButtonBuilder, ButtonStyle, ChannelType, EmbedBuilder, MessageFlags, PermissionFlagsBits, SlashCommandBuilder,
} from 'discord.js';
import { checkJoined, isMinecraftName } from './links.js';
import { signReward, tierFor } from './rewards.js';
import { buildAnnouncement } from './announcement.js';

const NOT_ADMIN = 'Only members with Manage Server can use this.';
const isAdmin = interaction => interaction.memberPermissions?.has(PermissionFlagsBits.ManageGuild) ?? false;
export const VERIFY_BUTTON = 'vitrux-link-verify';
const TIER_TITLES = { NONE: 'None', SUPPORTER: 'Supporter', BOOSTER: 'Booster', CHAMPION: 'Champion' };
const EPHEMERAL = MessageFlags.Ephemeral;

export const definitions = [
  new SlashCommandBuilder().setName('link').setDescription('Link your Minecraft account to your Discord account.')
    .addStringOption(o => o.setName('minecraft-name').setDescription('Your Minecraft name').setRequired(true).setMinLength(3).setMaxLength(16)),
  new SlashCommandBuilder().setName('unlink').setDescription('Remove the link to your Minecraft account.'),
  new SlashCommandBuilder().setName('invites').setDescription('How many people you brought to the server.')
    .addUserOption(o => o.setName('member').setDescription('Someone else')),
  new SlashCommandBuilder().setName('leaderboard').setDescription('Who brought the most people.'),
  new SlashCommandBuilder().setName('reward').setDescription('Get your reward code for the Vitrux client.'),
  new SlashCommandBuilder().setName('rewards-config').setDescription('Show or change how many invites each reward needs.')
    .setDefaultMemberPermissions(PermissionFlagsBits.ManageGuild)
    .addIntegerOption(o => o.setName('supporter').setDescription('Invites for Supporter').setMinValue(1))
    .addIntegerOption(o => o.setName('booster').setDescription('Invites for Booster').setMinValue(1))
    .addIntegerOption(o => o.setName('champion').setDescription('Invites for Champion').setMinValue(1)),
  new SlashCommandBuilder().setName('announce').setDescription('Post or update the Vitrux info post in the announcements channel.')
    .setDefaultMemberPermissions(PermissionFlagsBits.ManageGuild)
    .addChannelOption(o => o.setName('channel').setDescription('Where to post (default: the configured announcements channel)')
      .addChannelTypes(ChannelType.GuildText, ChannelType.GuildAnnouncement))
    .addBooleanOption(o => o.setName('new-post').setDescription('Post a new message instead of updating the last one')),
].map(command => command.toJSON());

/**
 * @param {{store: import('./db.js').Store, pending: import('./links.js').PendingLinks, config: object,
 *          announcement: () => object, privateKey: import('node:crypto').KeyObject, log: (message: string) => void}} deps
 */
export function createHandlers(deps) {
  const { store, pending, config, privateKey, log } = deps;

  const thresholds = () => store.setting('thresholds', config.thresholds);

  async function syncRoles(guild, memberId) {
    const tier = tierFor(store.inviteCount(guild.id, memberId), thresholds());
    const member = await guild.members.fetch(memberId).catch(() => null);
    if (!member) return tier;
    for (const [name, roleId] of Object.entries(config.roles ?? {})) {
      if (!roleId) continue;
      const wanted = tier !== 'NONE' && ['SUPPORTER', 'BOOSTER', 'CHAMPION'].indexOf(name) <= ['SUPPORTER', 'BOOSTER', 'CHAMPION'].indexOf(tier);
      const has = member.roles.cache.has(roleId);
      try {
        if (wanted && !has) await member.roles.add(roleId, 'Vitrux invite reward');
        else if (!wanted && has) await member.roles.remove(roleId, 'Vitrux invite reward no longer reached');
      } catch (error) {
        log(`Could not change role ${roleId} of ${memberId}: ${error.message}. Give the bot Manage Roles and put its role above the reward roles.`);
      }
    }
    return tier;
  }

  const commands = {
    async link(interaction) {
      const name = interaction.options.getString('minecraft-name', true);
      if (!isMinecraftName(name)) return interaction.reply({ content: 'That is not a Minecraft name: 3 to 16 letters, digits or _.', flags: EPHEMERAL });
      const entry = pending.create(interaction.user.id, name);
      const row = new ActionRowBuilder().addComponents(new ButtonBuilder().setCustomId(VERIFY_BUTTON).setLabel('Verify').setStyle(ButtonStyle.Success));
      return interaction.reply({
        content: `In Minecraft, with the Vitrux client, logged in as **${name}**, type:\n\`.link ${entry.code}\`\nConfirm in the game, then press **Verify** here within 30 seconds. The code works for ${config.linkCodeMinutes} minutes.`,
        components: [row],
        flags: EPHEMERAL,
      });
    },

    async unlink(interaction) {
      const removed = store.unlink(interaction.user.id);
      return interaction.reply({ content: removed ? 'Your Minecraft account is no longer linked.' : 'You have no linked Minecraft account.', flags: EPHEMERAL });
    },

    async invites(interaction) {
      const user = interaction.options.getUser('member') ?? interaction.user;
      const stats = store.inviteStats(interaction.guildId, user.id);
      const valid = stats.valid ?? 0;
      const tier = tierFor(valid, thresholds());
      const next = ['SUPPORTER', 'BOOSTER', 'CHAMPION'].find(name => valid < thresholds()[name]);
      const nextText = next ? ` ${thresholds()[next] - valid} more for ${TIER_TITLES[next]}.` : '';
      return interaction.reply({
        content: `${user.id === interaction.user.id ? 'You have' : `${user} has`} **${valid}** counted invites (left again: ${stats.gone ?? 0}, too new or not counted: ${stats.notCounted ?? 0}). Reward: **${TIER_TITLES[tier]}**.${nextText}`,
        flags: EPHEMERAL,
        allowedMentions: { parse: [] },
      });
    },

    async leaderboard(interaction) {
      const rows = store.leaderboard(interaction.guildId);
      const text = rows.length === 0 ? 'Nobody has brought anyone yet.' : rows.map((row, i) => `${i + 1}. <@${row.inviterId}>: ${row.n}`).join('\n');
      return interaction.reply({ embeds: [new EmbedBuilder().setTitle('Top inviters').setDescription(text).setColor(0x2bb3a3)], allowedMentions: { parse: [] } });
    },

    async reward(interaction) {
      const link = store.linkOf(interaction.user.id);
      if (!link) return interaction.reply({ content: 'Link your Minecraft account first, with /link.', flags: EPHEMERAL });
      await interaction.deferReply({ flags: EPHEMERAL });
      const tier = await syncRoles(interaction.guild, interaction.user.id);
      if (tier === 'NONE') {
        const needed = thresholds().SUPPORTER - store.inviteCount(interaction.guildId, interaction.user.id);
        return interaction.editReply(`No reward yet: bring ${needed} more people with your invite link. /invites shows your count.`);
      }
      const now = Date.now();
      // One account at a time: otherwise unlink and link would hand the same invites' reward to one friend after another
      const given = store.setting(`reward:${interaction.user.id}`);
      if (given && given.mcUuid !== link.mcUuid && now < given.expiresAt) {
        return interaction.editReply(`You already have a code for **${given.mcName}** that is valid until <t:${Math.floor(given.expiresAt / 1000)}:D>. Link that account again, or wait for it to end.`);
      }
      store.setSetting(`reward:${interaction.user.id}`, { mcUuid: link.mcUuid, mcName: link.mcName, expiresAt: now + config.rewardDays * 86_400_000 });
      const code = signReward({ mcUuid: link.mcUuid, mcName: link.mcName, tier, issuedAt: now, expiresAt: now + config.rewardDays * 86_400_000 }, privateKey);
      const text = `Your **${TIER_TITLES[tier]}** reward for **${link.mcName}**, valid ${config.rewardDays} days (use /reward again for a fresh one). In the game type:\n\`.reward ${code}\``;
      const sent = await interaction.user.send(text).then(() => true).catch(() => false);
      return interaction.editReply(sent ? 'Sent you the code in a direct message.' : text);
    },

    async 'rewards-config'(interaction) {
      // The default permission can be changed in the server's settings, so it is checked here too
      if (!isAdmin(interaction)) return interaction.reply({ content: NOT_ADMIN, flags: EPHEMERAL });
      const current = { ...thresholds() };
      for (const name of ['supporter', 'booster', 'champion']) {
        const value = interaction.options.getInteger(name);
        if (value !== null) current[name.toUpperCase()] = value;
      }
      if (!(current.SUPPORTER < current.BOOSTER && current.BOOSTER < current.CHAMPION)) {
        return interaction.reply({ content: 'Each reward must need more invites than the one before.', flags: EPHEMERAL });
      }
      await interaction.deferReply({ flags: EPHEMERAL });
      const before = JSON.stringify(thresholds());
      store.setSetting('thresholds', current);
      if (JSON.stringify(current) !== before) {
        for (const inviterId of store.inviters(interaction.guildId)) await syncRoles(interaction.guild, inviterId);
      }
      return interaction.editReply(`Invites needed: Supporter ${current.SUPPORTER}, Booster ${current.BOOSTER}, Champion ${current.CHAMPION}.`);
    },

    async announce(interaction) {
      if (!isAdmin(interaction)) return interaction.reply({ content: NOT_ADMIN, flags: EPHEMERAL });
      const { embed, problems } = buildAnnouncement(deps.announcement());
      if (problems.length) return interaction.reply({ content: `config/announcement.json does not fit Discord: ${problems.join('; ')}.`, flags: EPHEMERAL });
      await interaction.deferReply({ flags: EPHEMERAL });

      const channel = interaction.options.getChannel('channel')
        ?? (config.announcementChannelId ? await interaction.guild.channels.fetch(config.announcementChannelId).catch(() => null) : null);
      if (!channel?.isTextBased()) return interaction.editReply('No announcements channel: pick one with the channel option, or set announcementChannelId in config/config.json.');

      const last = store.setting(`announcement:${channel.id}`);
      if (last && !interaction.options.getBoolean('new-post')) {
        const message = await channel.messages.fetch(last).catch(() => null);
        if (message) {
          await message.edit({ embeds: [embed] });
          return interaction.editReply(`Updated the info post in ${channel}.`);
        }
      }
      const message = await channel.send({ embeds: [embed] });
      store.setSetting(`announcement:${channel.id}`, message.id);
      if (channel.type === ChannelType.GuildAnnouncement) await message.crosspost().catch(() => {});
      return interaction.editReply(`Posted the info post in ${channel}.`);
    },
  };

  async function verify(interaction) {
    const entry = pending.get(interaction.user.id);
    if (!entry) return interaction.reply({ content: 'Your code has run out. Use /link again.', flags: EPHEMERAL });
    await interaction.deferReply({ flags: EPHEMERAL });

    let account;
    try {
      account = await checkJoined(entry.mcName, entry.code);
    } catch (error) {
      log(`Mojang check failed: ${error.message}`);
      return interaction.editReply('Mojang\'s session server did not answer. Wait a moment and press Verify again.');
    }
    if (!account) {
      return interaction.editReply(`Mojang has no record of **${entry.mcName}** using the code yet. Type \`.link ${entry.code}\` in the game, confirm, then press Verify within 30 seconds.`);
    }

    const owner = store.ownerOf(account.uuid);
    if (owner && owner !== interaction.user.id) {
      return interaction.editReply(`**${account.name}** is linked to another Discord account. That account has to use /unlink first.`);
    }
    store.link(interaction.user.id, account.uuid, account.name);
    pending.use(interaction.user.id);
    return interaction.editReply(`Linked: your Discord account is now **${account.name}** in Minecraft. Use /reward once you have enough invites.`);
  }

  return { commands, verify, syncRoles };
}
