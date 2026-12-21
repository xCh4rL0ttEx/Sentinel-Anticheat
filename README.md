<img src="images/banner.png" alt="Sentinel Anticheat: anti-cheat for Minecraft Java servers" width="100%">

# Sentinel-Anticheat

Sentinel-Anticheat is an anti-cheat plugin for Minecraft Java servers running Paper. It detects hacked clients and cheating behavior.

Cheating ruins the experience for everyone else on a server. Sentinel-Anticheat gives server owners a way to catch it, act on it, and share what they learn with the wider community.

---

## Overview

Sentinel-Anticheat watches for the signs of hacked clients and unfair play on your server. When something looks wrong, it flags the player so you can review and respond.

Together, the two projects aim to make it harder for known cheaters to move from server to server unnoticed.

## Features

**Working now (version 0.7.0)**

- **Reach:** flags players who hit things from too far away
- **Fast break:** flags players who break too many blocks at once
- **Chat spam:** flags flooding and repeated messages
- **Fly:** flags players who float in the air without falling
- **Speed:** flags players who move much faster than they should
- **Killaura:** flags players who hit lots of targets at once, or hit things they aren't looking at
- **Criticals:** flags players who land critical hits without really jumping or falling
- **Boat fly:** flags boats that stay up in the air instead of falling
- **No fall:** flags players who say they're on the ground while falling, to skip fall damage
- **Jesus:** flags players walking on top of water or lava
- **Step:** flags players who step straight up a full block or more without jumping
- **No slow:** flags players moving at full speed while eating, blocking or drawing a bow
- **Fast place:** flags players who place too many blocks in a second
- **Auto clicker:** flags players who attack too many times in a second
- **Invalid movement:** flags players Paper kicks for impossible movement, which hack clients often cause
- **Kicks and bans:** players with too many flags in a short time are kicked, then banned
- **Staff alerts:** staff get a chat message when a player is flagged
- **Saved flags:** each player's flags are kept after they leave
- **Staff commands:** view flags, kick players and turn checks on or off

<img src="images/alerts.png" alt="Staff alerts in chat for reach, chat spam and fast break" width="100%">

This is a drawn preview with made-up players, so it may look slightly different in the game.

It looks at what players do in the world. It can't see which client someone is using.

## How It Works

1. A player joins or plays on your server.
2. The checks watch for things a normal player can't do.
3. Each suspicious action is a strike. Enough strikes in a short time make a flag, so one lag spike isn't enough.
4. Staff are alerted in chat and the flag is saved.
5. Flags from every check add up. By default, 3 flags within 30 minutes gets a kick, and 5 gets a 7 day ban. Staff are told each time.

You can change the numbers, the ban length and the messages, or turn punishments off so flags are only alerts. Staff are never punished unless you turn that on.

## Getting Started

### Requirements

- A [Paper](https://papermc.io) 26.3 server
- Java 25

Players don't need to install anything. The server needs an internet connection the first time, so it can download Kotlin's library.

### Installation

1. Download the `.jar` from [Releases](https://github.com/xCh4rL0ttEx/xCh4rL0ttEx-Sentinel-Anticheat/releases), or the newest build from the [Actions tab](https://github.com/xCh4rL0ttEx/xCh4rL0ttEx-Sentinel-Anticheat/actions).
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

### Commands

| Command | What it does | Who can use it |
| --- | --- | --- |
| `/sentinel flags <player>` | Shows a player's flags, even if they've left | Staff |
| `/sentinel kick <player> [reason]` | Kicks a player and tells staff | Operators, or `sentinel.kick` |
| `/sentinel check <check> <on or off>` | Turns a check on or off | Operators, or `sentinel.checks` |
| `/sentinel reload` | Reloads the config | Operators, or `sentinel.reload` |

### Configuration

All the settings are in `plugins/Sentinel-Anticheat/config.yml`. Run `/sentinel reload` after changing them.

| Setting | What it does |
| --- | --- |
| `enabled` | Turns a check on or off |
| `max-distance`, `max-per-second`, `max-messages`, `max-air-seconds`, `max-times-normal`, `max-targets`, `max-angle`, `min-height`, `max-cps` | How strict each check is |
| `strikes` and `strike-window` | How many strikes make a flag, and over how many seconds |
| `tag` and `highlight` | The name and colors used in chat messages |
| `alert-cooldown` | Seconds between alerts for the same player |
| `punishments.enabled` | Turns automatic kicks and bans on or off |
| `punishments.window-minutes` | Flags only add up if they happen within this many minutes |
| `punishments.kick-at` and `punishments.ban-at` | How many flags get a kick or a ban. 0 turns that step off |
| `punishments.ban-length` | How long bans last, like `30m`, `12h`, `7d`, `2w` or `forever` |
| `punishments.punish-staff` | Whether staff can be kicked or banned too |
| `punishments.kick-message` and `punishments.ban-message` | What the player sees |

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
