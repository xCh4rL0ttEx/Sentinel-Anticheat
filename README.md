<img src="images/banner.png" alt="Sentinel Anticheat: anti-cheat for Minecraft Java servers" width="100%">

# Sentinel-Anticheat

Sentinel-Anticheat is an anti-cheat plugin for Minecraft Java servers running Paper. It detects hacked clients and cheating behavior.

Cheating ruins the experience for everyone else on a server. Sentinel-Anticheat gives server owners a way to catch it, act on it, and share what they learn with the wider community.

---

## Overview

Sentinel-Anticheat watches for the signs of hacked clients and unfair play on your server. When something looks wrong it flags the player, and depending on how serious it is, it alerts staff, kicks them or bans them.

It also links up with [Sentinel-Database](https://sentinel-database.org), a community archive of known cheaters. Bans on your server are shared as reports, and players who were caught cheating elsewhere are flagged to your staff the moment they join. Together, the two projects make it harder for known cheaters to move from server to server unnoticed.

## Features

**Working now (version 0.26.0)**

**34 checks**

- **Combat:** Reach, Killaura (several targets at once, hitting things they aren't looking at, hitting through walls, snapping onto targets), Criticals, Auto clicker, Velocity, Fast bow, Auto totem, Impossible look, Damage, Illegal weapon
- **Movement:** Fly, Speed, Boat fly, Horse fly, No fall, Jesus, Step, No slow, Timer, Spider, High jump, Glide, Phase, Elytra fly, Fast ladder, Invalid movement
- **World:** Fast break, Fast place, Scaffold, Nuker, Ghost hand, X-ray, Fast eat
- **Chat:** Chat spam

<details>
<summary>What each check looks for</summary>

| Check | Flags players who... |
| --- | --- |
| Reach | hit things from too far away |
| Killaura | hit several targets at once, hit things they aren't looking at, hit through walls, or snap their view onto targets right before hitting |
| Criticals | land critical hits without really jumping or falling |
| Auto clicker | attack too many times in a second |
| Velocity | don't get knocked back when hit |
| Fast bow | shoot a bow too many times a second |
| Auto totem | get a new totem in their offhand straight after one pops |
| Damage | fake a long fall for a stronger mace hit, or fake speed for stronger arrows |
| Illegal weapon | use a weapon with enchantments or attack damage above the normal limit |
| Impossible look | look further up or down than the game allows |
| Fly | float in the air without falling |
| Speed | move much faster than they should (the Lunge spear enchantment is allowed for) |
| Boat fly | keep a boat up in the air instead of falling |
| Horse fly | keep a horse, donkey, llama, camel, pig or strider up in the air |
| No fall | say they're on the ground while falling, to skip fall damage |
| Jesus | walk, jump or stand on top of water or lava |
| Step | step straight up a full block or more without jumping |
| No slow | move at full speed while eating, blocking or drawing a bow |
| Timer | speed their game up, sending more than 20 movement updates a second |
| Spider | climb straight up walls with no ladder or vines |
| High jump | jump higher than a normal jump |
| Glide | fall slower than gravity |
| Phase | move into solid blocks |
| Elytra fly | hover with an elytra, or reach speeds no firework could give |
| Fast ladder | climb ladders and vines too fast |
| Invalid movement | get kicked by Paper for impossible movement, which hack clients often cause |
| Fast break | break too many blocks at once |
| Fast place | place too many blocks in a second |
| Scaffold | place blocks without looking at where they go |
| Nuker | break blocks they aren't looking at |
| Ghost hand | open chests and other blocks through walls |
| X-ray | find far more rare ores than mining would (alerts staff) |
| Fast eat | eat or drink faster than the game allows |
| Chat spam | flood the chat or repeat messages |

</details>

**Lag compensation**

- **Real ping:** times small ping packets to measure each player's actual delay
- **Waits for knockback to arrive:** movement checks wait until the player's game has received knockback or a teleport, instead of guessing
- **Reach rewind:** reach is measured against where the target was on the attacker's screen, not where the server has it now
- **Lag spikes:** when a connection freezes, checks pause until it recovers, so the catch-up isn't mistaken for cheating

**Anti-Xray**

- **Hides ores:** turns on Paper's built-in anti-xray in one click, so x-ray clients can't see ores through stone
- **Three strengths:** ores look like stone, hidden areas are filled with random fake ores, or with whole layers of them
- **Works with the X-ray check:** anyone who still mines suspiciously well is flagged

**Bedrock players (Geyser)**

- **Spots Bedrock players:** works with Geyser and Floodgate, and shows their device and controls in the staff menu
- **Goes easier on them:** skips the checks that misfire for Bedrock and gives a little extra leeway on the rest
- **Bedrock reports:** Bedrock cheaters are reported to Sentinel-Database by gamertag and XUID, like any other Bedrock report

**Punishments**

- **Setbacks:** movement cheats are pulled back to where the player last stood normally, so the cheat stops working straight away
- **Kicks and bans by severity:** each check alerts, kicks or bans depending on how sure it can be, and repeat offenders are banned
- **Coloured kick and ban screens:** players see why they were removed and when their ban ends, and the same screen shows if they try to rejoin

**Staff tools**

- **Staff menu:** `/sentinel` opens a menu to manage players, checks and punishments, no commands needed
- **Replays:** the 30 seconds before every flag are saved, and staff can watch them in first person, through the player's own eyes
- **Freeze and spectate:** lock a suspect in place, or watch them invisibly, from their page in the menu
- **Verbose mode:** see every single detection for one player live in chat, handy for testing
- **Update checker:** staff are told when a newer version is on GitHub
- **Staff alerts:** staff get a chat message whenever a player is flagged, kicked or banned
- **Discord alerts:** flags, kicks, bans and known cheaters joining can be posted in a Discord channel
- **Saved flags:** each player's flags are kept after they leave

**Sentinel-Database link**

- **Connects by itself:** no setup, the server signs itself up the first time it starts
- **Shares bans:** automatic bans are sent as reports, with a picture of the detection log as evidence
- **Blocks known cheaters:** anyone with a confirmed report, or on the Flagged Players list, can't join (or staff are just warned, if you prefer)

<img src="images/alerts.png" alt="Staff alerts in chat for reach, chat spam and fast break" width="100%">

This is a drawn preview with made-up players, so it may look slightly different in the game.

It looks at what players do in the world. It can't see inside someone's client, only what that client sends to the server.

## How It Works

1. A player joins or plays on your server.
2. The checks watch for things a normal player can't do.
3. Each suspicious action is a strike. Enough strikes in a short time make a flag, so one lag spike isn't enough. Lag compensation also allows for each player's real delay (see below).
4. Staff are alerted in chat and the flag is saved.
5. What happens next depends on the check:

| Check | What it does by default |
| --- | --- |
| Fly, Killaura, Boat fly, Impossible look | Ban |
| Reach, Fast break, Chat spam, Speed, Criticals, No fall, Jesus, Step, No slow, Fast place, Auto clicker, Timer, Spider, High jump, Glide, Fast ladder, Fast bow, Fast eat, Auto totem, Scaffold, Nuker, Ghost hand, Horse fly, Damage | Kick |
| Phase, Velocity, Elytra fly, X-ray, Invalid movement, Illegal weapon | Alert staff (newer or harder to prove, so watch them first) |

6. Repeat offenders are banned. By default, 3 flags from any checks within 30 minutes is a 7 day ban, even if each one was only a kick.
7. When Sentinel-AC bans someone by itself, it sends a report to Sentinel-Database (see [Sentinel-Database](#sentinel-database) below).

You can change what each check does in the staff menu or in `config.yml`, or turn punishments off so flags are only alerts. Staff are never punished unless you turn that on.

### Lag compensation

Players with high ping or a shaky connection can look like they're cheating. Sentinel-AC deals with this by sending each player a tiny ping packet a few times a second and timing the reply.

- **Knockback, teleports and effects:** after any of these, the movement checks wait until the player's game confirms it has received the change, then give it a moment to settle. A player on 30ms ping gets checked again almost straight away, and a player on 400ms isn't flagged for moving the old way. The Velocity check only starts measuring once the knockback has really arrived.
- **Slow Falling, Levitation and Jump Boost:** the movement checks still run with these effects, using limits that fit them. Only the checks an effect makes impossible to judge are skipped, such as Glide with Slow Falling, or Fly with Levitation.
- **Reach:** the plugin remembers where every player was over the last second and a half. When someone hits a player, reach is measured against where that player was on the attacker's screen, based on the attacker's real delay.
- **Lag spikes:** if a player stops answering, their connection has frozen. Checks pause, and stay paused for a second after it recovers, so the burst of catch-up movement isn't flagged as Timer or Speed.
- **Can't be abused:** a cheat that ignores the pings only gets a few seconds of leeway before the checks run anyway.

The console says which mode it's in when the first player joins:

```
Lag compensation is on, using ping packets.
```

If the server won't allow ping packets, it says `using ping estimates` instead, and works from Minecraft's own ping number.

### Anti-Xray

X-ray clients work because the server sends every block in a chunk, including ores buried deep in stone. Paper has a built-in anti-xray that hides those ores before the chunk is sent, but it's **off by default**. Sentinel-AC sets it up for you.

Open `/sentinel` and click **Anti-Xray**, then choose:

| Option | What x-ray users see | Server load |
| --- | --- | --- |
| **Off** | Every ore | None |
| **Hide ores** | Ores out of sight look like stone | Lightest |
| **Fake ores** | Hidden areas are full of random fake ores, so they can't tell what's real | A little more |
| **Layered fake ores** | Hidden areas are filled with whole layers of fake ores, so it looks like sheets of diamonds, gold and redstone | Between the two |

It's set for every Overworld and Nether world, with the right ores for each (diamonds, iron, gold and the rest in the Overworld, ancient debris, gold and quartz in the Nether). The End is left alone, since it has no ores. Ores still appear as normal the moment a player actually uncovers them.

> [!NOTE]
> Paper only loads anti-xray settings when the server starts, so **restart the server** after changing it. The menu shows what's running now and what will run after the restart.

If anti-xray is off when the server starts, the console warns you. The settings are saved in each world's `paper-world.yml`, so you can also fine-tune them there.

The X-ray check keeps running alongside it. Anti-xray stops x-ray users finding anything, and the check catches anyone who still finds far more rare ores than mining would.

### Bedrock players

If your server lets Bedrock players in through [Geyser](https://geysermc.org), Sentinel-AC spots them automatically using Floodgate or Geyser. Nothing needs installing or setting up.

Geyser translates Bedrock movement into Java movement, which isn't perfect, so some checks would flag innocent Bedrock players. By default (`bedrock.mode: loose`):

- **Skipped for Bedrock players:** Timer, Velocity, Phase, Step, No fall, Jesus, Spider, Glide, High jump, No slow, Fast ladder, Impossible look, Criticals, Invalid movement, Horse fly and Damage
- **Also skipped for touch players** (phones and tablets): Scaffold, Nuker, Ghost hand, and the parts of Killaura that check where they're looking, because touch players tap on things without looking at them
- **A bit more leeway:** half a block of extra reach and 20% extra speed
- **Still checked:** Fly, Speed, Reach, Killaura (too many targets), Boat fly, Elytra fly, Fast break, Fast place, Auto clicker, Fast bow, Fast eat, Auto totem, X-ray and Chat spam

Set `bedrock.mode` to `off` to not check Bedrock players at all, or `full` to check them like Java players.

Bedrock players banned by Sentinel-AC are sent to Sentinel-Database as **Bedrock reports**, using their Xbox gamertag and XUID, so they line up with reports from Bedrock realms. When they join, they're looked up the same way, including the Flagged Players list. The staff menu shows each player's edition, device and controls, like "Bedrock, Android, Touch".

### Setbacks

When a movement check catches someone (Fly, Speed, Step, Phase, Spider, High jump, Glide, Jesus, Elytra fly, Fast ladder, Timer or No slow), Sentinel-AC pulls them back to where they were standing normally about a second earlier. The cheat stops working the moment it starts, and an innocent player caught by a false flag just gets nudged back. Flags, kicks and bans still happen as normal on top of this.

Turn it off with `setbacks.enabled: false`.

### Kick and ban screens

Kicked and banned players get a coloured screen instead of plain white text. It shows the Sentinel-AC tag, a red "You have been banned" or gold "You have been kicked", the reason, and when the ban ends. Banned players see the same screen if they try to rejoin.

<img src="images/ban-screen.png" alt="The Sentinel-AC ban screen, showing the reason and when the ban ends" width="100%">

This is a drawn preview. The last line comes from `config.yml` and can be changed, with colours.

## Sentinel-Database

[Sentinel-Database](https://sentinel-database.org) is a community archive of Minecraft cheaters, run by the Sentinel-Database staff team. Sentinel-AC links each server to it, so a cheater caught on one server is known on the others.

### Setting it up

There's nothing to set up. The first time Sentinel-AC starts, it signs your server up, saves its own key in `config.yml`, and logs this in the console:

```
Connected to Sentinel-Database as Your Server Name. The key has been saved in config.yml.
```

Your server shows up under its MOTD. To use a different name, set `database.server-name` and run `/sentinel reload`. Open `/sentinel` and right-click **Sentinel-Database** to check it's connected.

> [!WARNING]
> Don't change, delete or share `database.api-key` in `config.yml`. It links your server to Sentinel-Database. If it's removed, your server signs up again as a brand new server and loses its history, and anyone who has it can send reports as your server.

### Reporting bans

When Sentinel-AC bans someone by itself, it sends Sentinel-Database a Java report. The report includes:

- the player's name and UUID, the check that banned them, how many flags they had and how long the ban is
- a **detection log** of their last 30 minutes: every detection with the time, the check, what was measured (like "4.80 blocks" for reach), and the ping and server TPS at that moment
- the player's client brand (vanilla, fabric, forge and so on) and their all-time flags on your server

The log is drawn as a picture and attached to the report as evidence, so Sentinel-Database staff can see exactly what was caught:

<img src="images/evidence.png" alt="An example detection log, with flags in red and laggy readings in orange" width="100%">

This example uses made-up data. Flags are shown in red, and ping or TPS turns orange when lag could be involved.

Reports arrive as **pending**. Nothing is made public until Sentinel-Database staff have reviewed the report and confirmed it. Each player is reported at most once a day per server, and bans made by staff from the menu are not reported.

### Blocking known cheaters

Before someone finishes joining, Sentinel-AC looks them up. If they have a confirmed report, or they're on the Flagged Players list, they're stopped with a screen telling them they're listed on Sentinel-Database and how to appeal. Staff online are told, along with a Discord alert if those are on.

- Operators are never blocked, so you can't lock yourself out.
- If Sentinel-Database can't be reached within 5 seconds, the player is let in rather than kept waiting.
- Set `database.block-known` to `false` to only warn staff instead, or raise `database.block-at` to only block players with more confirmed reports.

### Checking players when they join

Players who get in are looked up too. If they have confirmed reports (for example when blocking is off), staff get a chat message like this:

```
[Sentinel-AC] ExamplePlayer has 3 confirmed reports on Sentinel-Database (Killaura, Reach). Threat: HIGH [View]
```

Clicking **[View]** opens their Sentinel-Database profile. If Discord alerts are on, an alert is posted there too. Lookups are remembered for 2 minutes.

### What's shared

| Sent to Sentinel-Database | When |
| --- | --- |
| Your server's name, plugin version and (if you set it) address | When the server signs up and while connected |
| The banned player's name, UUID, client brand, detection log and flags (for Bedrock players, their gamertag, XUID, device and controls) | When Sentinel-AC bans someone by itself |
| A joining player's name and UUID (or gamertag and XUID) | When someone joins, to look them up |

Player coordinates are never sent, so nobody can find bases from a report.

Players who think they were reported by mistake can appeal on the [Sentinel-Database Appeals page](https://sentinel-database.org/Appeals).

### Turning it off

Set `database.enabled` to `false` in `config.yml`, or left-click **Sentinel-Database** in `/sentinel`. You can also keep the link but turn off just one part with `database.report-bans`, `database.check-on-join` or `database.block-known`.

## Getting Started

### Requirements

- A [Paper](https://papermc.io) 26.3 server
- Java 25

Players don't need to install anything. The server needs an internet connection the first time, so it can download Kotlin's library, and to reach Sentinel-Database.

### Installation

1. Download the `.jar` from [Releases](https://github.com/xCh4rL0ttEx/Sentinel-Anticheat/releases).
2. Put it in your server's `plugins` folder.
3. Restart the server. It connects to Sentinel-Database by itself.
4. Join. Operators will see "Sentinel-Anticheat is running" in chat the first time they join.

### Staff

Operators get alerts automatically. To give them to someone else:

```
/tag PlayerName add sentinel_staff
```

To stop a player being checked:

```
/tag PlayerName add sentinel_bypass
```

If you use a permissions plugin, `sentinel.staff` and `sentinel.bypass` do the same.

### Staff menu

Staff type `/sentinel` to open a menu:

- **Players:** everyone online, most flagged first. Click someone to see their flags, spectate, teleport to them, freeze them, turn on verbose mode, see their replays, kick, ban (click twice to confirm) or clear their flags
- **Checks:** left-click a check to turn it on or off, right-click to change what it does (alert, kick or ban)
- **Punishments:** left-click to turn automatic kicks and bans on or off, right-click to choose whether staff can be punished too (handy for testing)
- **Anti-Xray:** turn Paper's anti-xray off, to hidden ores, fake ores or layered fake ores for every Overworld and Nether world
- **Sentinel-Database:** left-click to turn the link on or off, right-click to check it's connected
- **Replays:** watch the saved replays
- **Reload config:** load changes made to `config.yml`
- **Discord alerts:** turn them on or off, or right-click to send a test message

Every change made in the menu is saved to `config.yml`.

### Replays

Sentinel-AC keeps the last 30 seconds of every player's movement, where they were looking, their swings and hits, block breaks and placements, plus any mobs they attacked. Whenever someone is flagged, that's saved as a replay (one every 20 seconds per player at most).

Open `/sentinel` and click **Replays**, or open a player and click **Replays** to see just theirs. Click one to watch it:

- **First person:** the camera follows the reported player's eyes, looking exactly where they looked, every tick. You see what they saw, including when they swing and hit.
- **Free camera:** fly around and watch from anywhere. The reported player shows as a figure with their own skin and a red name.
- Other players nearby, and any mobs they hit, show up as figures only you can see. Every detection and flag appears in chat at the moment it happened.
- **Hotbar controls:** right-click the items in your hotbar to restart, slow down, play or pause, speed up (x0.25 to x4), switch camera, or stop.
- While you watch, other players can't see you, nothing can hurt you, and your inventory and game mode are saved. You get them back when you stop, even if the server restarts mid-replay.

Replays are kept for 7 days, up to 200 of them. Shift + right-click one in the menu to delete it.

When Sentinel-AC bans someone, a map of their last 30 seconds is also sent to Sentinel-Database with the report, so staff there can see the path, height and speed for themselves:

<img src="images/replay-map.png" alt="A replay map: the path from above, height over time and speed over time, with flags marked" width="100%">

This example uses made-up data.

### Freeze, spectate and verbose

Open a player in `/sentinel` to find these:

- **Spectate:** puts you in spectator mode next to them. Run `/sentinel back` (or click **Stop** in chat) to go back to where you were, in the game mode you were in. If the server restarts while you're spectating, you're put back when you rejoin.
- **Freeze:** they can't move, hit, build, use items or open chests, and nothing can hurt them. They see a message telling them not to log out, and staff (and Discord) are told if they do.
- **Verbose:** every detection for them appears in your chat as it happens, not just flags, with their ping. Great for testing a hack or tuning a check.

### Discord alerts

Sentinel-AC can post flags, kicks, bans and known cheaters joining in a Discord channel, with the player's head next to each one.

1. In Discord, open the channel's settings, then **Integrations**, **Webhooks**, **New Webhook**, and **Copy Webhook URL**.
2. In `config.yml`, paste it into `discord.webhook-url` and set `discord.enabled` to `true`.
3. Run `/sentinel reload`, then open `/sentinel` and right-click **Discord alerts** to send a test message.

You can choose which of flags, kicks and bans get sent, and change the name and picture the messages come from. Keep the webhook URL private, because anyone with it can post in that channel.

### Commands

The menu does everything, but these still work, including from the console.

| Command | What it does | Who can use it |
| --- | --- | --- |
| `/sentinel` | Opens the staff menu | Staff |
| `/sentinel flags <player>` | Shows a player's flags, even if they've left | Staff |
| `/sentinel kick <player> [reason]` | Kicks a player and tells staff | Operators, or `sentinel.kick` |
| `/sentinel check <check> <on or off>` | Turns a check on or off | Operators, or `sentinel.checks` |
| `/sentinel reload` | Reloads the config | Operators, or `sentinel.reload` |
| `/sentinel freeze <player>` | Freezes or unfreezes a player | Operators, or `sentinel.freeze` |
| `/sentinel spectate <player>` | Watches a player in spectator mode | Staff |
| `/sentinel back` | Stops spectating or watching a replay | Staff |
| `/sentinel verbose <player or off>` | Shows every detection for a player | Staff |
| `/sentinel replays [player]` | Opens the saved replays | Staff |

Banning from the menu needs operator or `sentinel.ban`.

### Configuration

All the settings are in `plugins/Sentinel-Anticheat/config.yml`. Run `/sentinel reload` after changing them.

| Setting | What it does |
| --- | --- |
| `enabled` | Turns a check on or off |
| `max-distance`, `max-per-second`, `max-messages`, `max-air-seconds`, `max-times-normal`, `max-targets`, `max-angle`, `max-snap`, `through-walls`, `min-height`, `max-cps` | How strict each check is |
| `strikes` and `strike-window` | How many strikes make a flag, and over how many seconds |
| `action` | What a check does when it flags someone: `alert`, `kick` or `ban` |
| `tag` and `highlight` | The name and colors used in chat messages |
| `alert-cooldown` | Seconds between alerts for the same player |
| `punishments.enabled` | Turns automatic kicks and bans on or off |
| `punishments.ban-at` and `punishments.window-minutes` | How many flags from any checks, within how many minutes, get a ban. 0 turns this off |
| `punishments.ban-length` | How long bans last, like `30m`, `12h`, `7d`, `2w` or `forever` |
| `punishments.punish-staff` | Whether staff can be kicked or banned too |
| `punishments.kick-message` and `punishments.ban-message` | The last line of the kick and ban screens. Supports colours like `<gray>` or `<#577BFF>`, and `{check}` becomes the check's name |
| `discord.enabled` and `discord.webhook-url` | Sends alerts to a Discord channel |
| `discord.flags`, `discord.kicks`, `discord.bans` | Which alerts get sent to Discord. Known cheater alerts follow `discord.flags` |
| `setbacks.enabled` | Pulls movement cheats back to where they last stood normally |
| `replays.enabled`, `replays.keep-days` and `replays.max-files` | Saves replays, and how long and how many to keep |
| `update-checker` | Tells staff when a newer version is out |
| `bedrock.mode` | How Bedrock players are checked: `loose`, `off` or `full` |
| `bedrock.extra-reach` and `bedrock.speed-leeway` | Extra reach in blocks, and how much faster Bedrock players can move, in loose mode |
| `database.enabled` | Links the server to Sentinel-Database (on by default) |
| `database.server-name` and `database.server-address` | How your server shows up to Sentinel-Database staff. A blank name uses the MOTD |
| `database.api-key` | Filled in by itself. Don't change, delete or share it |
| `database.report-bans` and `database.check-on-join` | Report automatic bans, and look players up when they join |
| `database.block-known` and `database.block-at` | Stop players with this many confirmed reports (or on the Flagged Players list) from joining. On by default |
| `database.alert-at` and `database.alert-pending` | How many confirmed reports before staff are warned, and whether reports still waiting for review count too |

### Good to know

- Tree chopping and vein mining plugins can set off the fast break check. Raise `max-per-second` or turn it off if you use one.
- Plugins that let players hit from further away can set off the reach check.
- Plugins that give flight or change walking speed are allowed for. Plugins that launch players, like jump pads, may set off fly or speed.
- Very fast bridging can reach the fast place limit. Raise `fast-place.max-per-second` if it flags real players.
- Boats on ice, in bubble columns and on slime are allowed for by boat fly.
- New settings are added to your `config.yml` automatically when you update, and your comments are kept.
- Bans use the server's normal ban list, so `/pardon PlayerName` lifts one early.
- Test hack clients in plain modes. Teleport or packet reach often makes Paper kick you straight away, which counts as an Invalid movement flag.
- To test punishments on yourself, right-click **Punishments** in `/sentinel` so staff can be punished too. Remember that test bans are reported to Sentinel-Database as well.
- If the console says it couldn't reach Sentinel-Database, check the server can make outgoing connections to `sentinel-database.org`. It tries again on the next restart or reload.
- Some hosts have no fonts installed and can't draw pictures. The detection log is sent as text instead.
- The ping shown in the staff menu and in detection logs is the measured one, so it can differ a little from the tab list.

## Feedback

Sentinel-Anticheat is made and maintained by xCh4rL0ttEx, so code changes and pull requests aren't accepted. Bug reports, detection ideas and false positive reports are very welcome though. Please open an issue with as much detail as you can.

For problems with a report on Sentinel-Database itself, use the [Sentinel-Database Support Centre](https://sentinel-database.org/Support) or the [Appeals page](https://sentinel-database.org/Appeals).

## Reporting False Positives

No anti-cheat is perfect. If a legitimate player is flagged, open an issue with the check that triggered, what the player was doing, and any logs you have. This helps keep detections accurate and fair.

## Community

Join the community on [Discord](https://discord.com/invite/ETujuybCGW) for support, discussion and updates.

## License

Copyright (c) 2026 xCh4rL0ttEx. All rights reserved.

You can download the official releases and run them on your own servers for free, including servers that make money. You can't copy, edit, reupload, sell or make anything based on the code without permission. See the [LICENSE](LICENSE) for the full terms.

## Disclaimer

Sentinel-Anticheat is not affiliated with or endorsed by Mojang Studios or Microsoft. Minecraft is a trademark of Mojang Studios.
