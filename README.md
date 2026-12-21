<img src="images/banner.png" alt="Sentinel Anticheat: anti-cheat for Minecraft Java servers" width="100%">

# Sentinel-Anticheat

Sentinel-Anticheat is an anti-cheat plugin for Minecraft Java servers running Paper. It detects hacked clients and cheating behavior.

Cheating ruins the experience for everyone else on a server. Sentinel-Anticheat gives server owners a way to catch it, act on it, and share what they learn with the wider community.

---

## Overview

Sentinel-Anticheat watches for the signs of hacked clients and unfair play on your server. When something looks wrong, it flags the player so you can review and respond.

Together, the two projects aim to make it harder for known cheaters to move from server to server unnoticed.

## Features

**Working now (version 0.11.0)**

- **Reach:** flags players who hit things from too far away
- **Fast break:** flags players who break too many blocks at once
- **Chat spam:** flags flooding and repeated messages
- **Fly:** flags players who float in the air without falling
- **Speed:** flags players who move much faster than they should
- **Killaura:** flags players who hit several targets at once, hit things they aren't looking at, hit through walls, or snap their view onto targets right before hitting
- **Criticals:** flags players who land critical hits without really jumping or falling
- **Boat fly:** flags boats that stay up in the air instead of falling
- **No fall:** flags players who say they're on the ground while falling, to skip fall damage
- **Jesus:** flags players walking on top of water or lava
- **Step:** flags players who step straight up a full block or more without jumping
- **No slow:** flags players moving at full speed while eating, blocking or drawing a bow
- **Fast place:** flags players who place too many blocks in a second
- **Auto clicker:** flags players who attack too many times in a second
- **Timer:** flags sped-up games sending more than 20 movement updates a second
- **Spider:** flags climbing straight up walls with no ladder or vines
- **High jump:** flags jumping higher than a normal jump
- **Glide:** flags falling slower than gravity
- **Phase:** flags moving into solid blocks
- **Velocity:** flags players who don't get knocked back when hit
- **Elytra fly:** flags hovering with an elytra, or speeds no firework could give
- **Fast ladder:** flags climbing ladders and vines too fast
- **Fast bow:** flags shooting a bow too many times a second
- **Fast eat:** flags eating or drinking faster than the game allows
- **Auto totem:** flags a new totem going in the offhand straight after one pops
- **Scaffold:** flags placing blocks without looking at where they go
- **Nuker:** flags breaking blocks they aren't looking at
- **Ghost hand:** flags opening chests and other blocks through walls
- **X-ray:** alerts staff when someone finds far more rare ores than mining would
- **Impossible look:** flags looking further up or down than the game allows
- **Invalid movement:** flags players Paper kicks for impossible movement, which hack clients often cause
- **Kicks and bans:** each check kicks or bans by itself depending on how serious it is, and repeat offenders are banned
- **Discord alerts:** flags, kicks and bans can be sent to a Discord channel through a webhook
- **Sentinel-Database:** automatic bans are sent to [Sentinel-Database](https://sentinel-database.org) as Java reports for staff to review, and players are checked when they join
- **Staff menu:** `/sentinel` opens a menu to manage players, checks and punishments, no commands needed
- **Staff alerts:** staff get a chat message whenever a player is flagged, kicked or banned
- **Saved flags:** each player's flags are kept after they leave


<img src="images/alerts.png" alt="Staff alerts in chat for reach, chat spam and fast break" width="100%">

This is a drawn preview with made-up players, so it may look slightly different in the game.

It looks at what players do in the world. It can't see which client someone is using.

## How It Works

1. A player joins or plays on your server.
2. The checks watch for things a normal player can't do.
3. Each suspicious action is a strike. Enough strikes in a short time make a flag, so one lag spike isn't enough.
4. Staff are alerted in chat and the flag is saved.
5. What happens next depends on the check:

| Check | What it does by default |
| --- | --- |
| Fly, Killaura, Boat fly, Impossible look | Ban |
| Reach, Fast break, Chat spam, Speed, Criticals, No fall, Jesus, Step, No slow, Fast place, Auto clicker, Timer, Spider, High jump, Glide, Fast ladder, Fast bow, Fast eat, Auto totem, Scaffold, Nuker, Ghost hand | Kick |
| Phase, Velocity, Elytra fly, X-ray, Invalid movement | Alert staff (newer or harder to prove, so watch them first) |

6. Repeat offenders are banned. By default, 3 flags from any checks within 30 minutes is a 7 day ban, even if each one was only a kick.

You can change what each check does in the staff menu or in `config.yml`, or turn punishments off so flags are only alerts. Staff are never punished unless you turn that on.

## Getting Started

### Requirements

- A [Paper](https://papermc.io) 26.3 server
- Java 25

Players don't need to install anything. The server needs an internet connection the first time, so it can download Kotlin's library.

### Installation

1. Download the `.jar` from [Releases](https://github.com/xCh4rL0ttEx/Sentinel-Anticheat/releases), or the newest build from the [Actions tab](https://github.com/xCh4rL0ttEx/Sentinel-Anticheat/actions).
2. Put it in your server's `plugins` folder.
3. Restart the server.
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

- **Players:** everyone online, most flagged first. Click someone to see their flags, teleport to them, kick, ban (click twice to confirm) or clear their flags
- **Checks:** left-click a check to turn it on or off, right-click to change what it does (alert, kick or ban)
- **Punishments:** left-click to turn automatic kicks and bans on or off, right-click to choose whether staff can be punished too (handy for testing)
- **Reload config:** load changes made to `config.yml`
- **Discord alerts:** turn them on or off, or right-click to send a test message
- **Sentinel-Database:** turn it on or off, or right-click to test the server key

Every change made in the menu is saved to `config.yml`.

### Discord alerts

Sentinel-AC can post flags, kicks and bans in a Discord channel, with the player's head next to each one.

1. In Discord, open the channel's settings, then **Integrations**, **Webhooks**, **New Webhook**, and **Copy Webhook URL**.
2. In `config.yml`, paste it into `discord.webhook-url` and set `discord.enabled` to `true`.
3. Run `/sentinel reload`, then open `/sentinel` and right-click **Discord alerts** to send a test message.

You can choose which of flags, kicks and bans get sent, and change the name and picture the messages come from. Keep the webhook URL private, because anyone with it can post in that channel.

### Sentinel-Database

Sentinel-AC can link up with [Sentinel-Database](https://sentinel-database.org), so cheaters caught on one server are known on the others.

- **Reporting bans:** when Sentinel-AC bans someone automatically, it sends a Java report with the check, flag count and ban length, plus a detection log of the last 30 minutes (each detection's measured values, ping and server TPS, and the player's client brand) so staff have proof to review. The log is sent as a picture that shows up as evidence on the report. No coordinates are sent. Reports wait as pending until Sentinel-Database staff review them, so nothing goes public on its own. Each player is only reported once a day per server.
- **Checking players:** when someone joins, Sentinel-AC looks them up. If they have confirmed reports, staff get a message with their threat level and a link to their profile (and a Discord alert if those are on).

There's nothing to set up. The first time Sentinel-AC starts, it signs the server up with Sentinel-Database and saves its own key in `config.yml` under `database.api-key`. Don't change, delete or share that key: if it's removed, the server signs up again as a new server.

- Set `database.server-name` to choose the name your server shows up as (it uses the MOTD otherwise).
- Open `/sentinel` and right-click **Sentinel-Database** to check it's connected.
- Don't want to share bans or check players? Set `database.enabled` to `false`.

### Commands

The menu does everything, but these still work, including from the console.

| Command | What it does | Who can use it |
| --- | --- | --- |
| `/sentinel` | Opens the staff menu | Staff |
| `/sentinel flags <player>` | Shows a player's flags, even if they've left | Staff |
| `/sentinel kick <player> [reason]` | Kicks a player and tells staff | Operators, or `sentinel.kick` |
| `/sentinel check <check> <on or off>` | Turns a check on or off | Operators, or `sentinel.checks` |
| `/sentinel reload` | Reloads the config | Operators, or `sentinel.reload` |

### Configuration

All the settings are in `plugins/Sentinel-Anticheat/config.yml`. Run `/sentinel reload` after changing them.

| Setting | What it does |
| --- | --- |
| `enabled` | Turns a check on or off |
| `max-distance`, `max-per-second`, `max-messages`, `max-air-seconds`, `max-times-normal`, `max-targets`, `max-angle`, `max-snap`, `through-walls`, `min-height`, `max-cps` | How strict each check is |
| `strikes` and `strike-window` | How many strikes make a flag, and over how many seconds |
| `tag` and `highlight` | The name and colors used in chat messages |
| `alert-cooldown` | Seconds between alerts for the same player |
| `punishments.enabled` | Turns automatic kicks and bans on or off |
| `action` | What a check does when it flags someone: `alert`, `kick` or `ban` |
| `punishments.ban-at` and `punishments.window-minutes` | How many flags from any checks, within how many minutes, get a ban. 0 turns this off |
| `punishments.ban-length` | How long bans last, like `30m`, `12h`, `7d`, `2w` or `forever` |
| `punishments.punish-staff` | Whether staff can be kicked or banned too |
| `punishments.kick-message` and `punishments.ban-message` | The last line of the coloured kick and ban screens, under the title, reason and ban end time. Supports colours like `<gray>` or `<#577BFF>`, and `{check}` becomes the check's name |
| `discord.enabled` and `discord.webhook-url` | Sends alerts to a Discord channel |
| `discord.flags`, `discord.kicks`, `discord.bans` | Which alerts get sent to Discord |
| `database.enabled` | Links the server to Sentinel-Database (on by default) |
| `database.server-name` and `database.server-address` | How your server shows up to Sentinel-Database staff |
| `database.api-key` | Filled in by itself. Don't change or delete it |
| `database.report-bans` and `database.check-on-join` | Report automatic bans, and look players up when they join |
| `database.alert-at` and `database.alert-pending` | How many confirmed reports before staff are warned, and whether pending ones count |

### Good to know

- Tree chopping and vein mining plugins can set off the fast break check. Raise `max-per-second` or turn it off if you use one.
- Plugins that let players hit from further away can set off the reach check.
- Plugins that give flight or change walking speed are allowed for. Plugins that launch players, like jump pads, may set off fly or speed.
- Very fast bridging can reach the fast place limit. Raise `fast-place.max-per-second` if it flags real players.
- Boats on ice, in bubble columns and on slime are allowed for by boat fly.
- New settings are added to your `config.yml` automatically when you update.
- Bans use the server's normal ban list, so `/pardon PlayerName` lifts one early.
- Test hack clients in plain modes. Teleport or packet reach often makes Paper kick you straight away, which now counts as an Invalid movement flag.

### Building it

The plugin is written in Java and Kotlin. You need Java 25.

```
./gradlew build
```

The `.jar` will be in `build/libs`.

## Contributing

Contributions are welcome. If you want to help:

1. Fork the repository
2. Create a branch for your change
3. Commit your work with a clear message
4. Open a pull request describing what you changed and why

Bug reports, detection ideas and false positive reports are especially useful. Please open an issue with as much detail as you can.

## Reporting False Positives

No anti-cheat is perfect. If a legitimate player is flagged, open an issue with the check that triggered, what the player was doing, and any logs you have. This helps keep detections accurate and fair.

## Community

Join the community on [Discord](https://discord.com/invite/ETujuybCGW) for support, discussion and updates.

## License

Released under the [GNU General Public License v3.0](LICENSE).

## Disclaimer

Sentinel-Anticheat is not affiliated with or endorsed by Mojang Studios or Microsoft. Minecraft is a trademark of Mojang Studios.
