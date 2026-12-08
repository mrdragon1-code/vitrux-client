# Vitrux Discord bot

Counts who brought whom to the server, links Discord accounts to Minecraft accounts, hands out signed reward codes
for the Vitrux client, and keeps the info post in the announcements channel up to date.

## Setup

1. Node.js 22.5 or newer.
2. Create an application at https://discord.com/developers/applications. In the **Bot** tab copy the token and turn on
   the **Server Members** intent.
3. Invite the bot with the `bot` and `applications.commands` scopes and these permissions: **Manage Server** (to read
   invite counts), **Manage Roles** (for reward roles), **Send Messages** and **Embed Links** in the announcements channel.
   Put the bot's role above the reward roles.
4. In this folder:

   ```
   npm install
   copy .env.example .env
   npm run keygen
   ```

   Put the token in `.env`. `keygen` adds the reward signing key to `.env` and prints the public key, which goes in
   `PUBLIC_KEY` of `src/main/java/dev/vitrux/client/systems/rewards/RewardKeys.java`. A new key makes every code given
   so far stop working.
5. Fill in `config/config.json`: the role ids for each reward (empty means no role) and the announcements channel id.
6. `npm start`. Slash commands are registered in every server the bot is in.

## Commands

| Command | Who | What |
|---|---|---|
| `/link minecraft-name` | everyone | Gives a code to type in the game as `.link CODE`, then press **Verify** |
| `/unlink` | everyone | Removes the link |
| `/invites [member]` | everyone | Counted invites and the next reward |
| `/leaderboard` | everyone | Top 10 inviters |
| `/reward` | everyone | Sends a signed code for the reward reached, to type in the game as `.reward CODE` |
| `/rewards-config` | Manage Server | Shows or changes how many invites each reward needs |
| `/announce [channel] [new-post]` | Manage Server | Posts `config/announcement.json` in the announcements channel, or updates the last post |

Edit `config/announcement.json` and run `/announce` again to update the post; no restart is needed. A post that does
not fit Discord's limits is refused with the reason.

## How the account link works

The client joins a "server" whose id is made from the one-time code, the same way the game joins a real server. The
bot then asks Mojang's session server (`hasJoined`) whether that account did. The bot never sees a password or a login
token. A Minecraft account can be linked to one Discord account at a time, and while a reward code is valid `/reward`
gives no code for a different account.

## What counts as an invite

A member counts for the person whose invite they used when they are not a bot, not the inviter, and their Discord
account is at least `minAccountAgeDays` old. Someone who leaves stops counting; someone who comes back keeps their
first inviter and never counts twice. When the invite used cannot be told (vanity link, two joins at the same moment
on different invites), the join counts for nobody.

## Data kept

`data/vitrux.db` (SQLite) holds Discord ids, the Minecraft name and UUID of linked accounts, who invited whom with
join and leave times, and the settings changed with `/rewards-config`. Nothing else is stored.

## Reward codes

A code is `base64url(JSON) . base64url(Ed25519 signature)` with the Minecraft UUID, the tier and an expiry
(`rewardDays`). The client checks it offline with the public key and only for the account it was made for. Vitrux is
open source, so a determined user can build the client without the check: rewards are a thank-you, not protection.

## Tests

`npm test` runs the unit tests. `npm run vector` rewrites `test/fixtures/reward-vector.json` with a fixed test key;
the client's `verifyRewardCode` Gradle task checks that Java reads the same codes and server ids.
