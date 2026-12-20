# Kinemote Core

[![Build](https://github.com/suebern21/kinemote-core/actions/workflows/build.yml/badge.svg)](https://github.com/suebern21/kinemote-core/actions/workflows/build.yml)
[![License: GPL v3](https://img.shields.io/badge/License-GPLv3-blue.svg)](LICENSE)
[![Java 21](https://img.shields.io/badge/Java-21-orange.svg)](https://adoptium.net/)
[![Paper & Folia 1.21.5](https://img.shields.io/badge/Paper%20%26%20Folia-1.21.5-green.svg)](https://papermc.io/)

**Open-source player body emote engine for Paper 1.21.5 and Folia**, written in Java 21.

Kinemote Core plays standard **Emotecraft (`.json`)** player animations using **packet-only `ItemDisplay` rigs** — zero world entities are spawned, zero client mods are required, and every tick update is dispatched in a single `ClientboundBundlePacket` per viewer for synchronized interpolation.

> **Open-Core Edition:** Kinemote Core is free and open-source under **GPL-3.0**, featuring the full Emotecraft animation engine, Folia-safe scheduler, public Developer API, and automatic Resource Pack rendering pipeline. See [Core vs Pro](#core-vs-pro) for details.

---

## Features

- **Packet-Only `ItemDisplay` Rigging:** Renders articulated player limbs (with elbow/knee bends and slim/wide skin variants) exclusively via network packets (`Wire` + `DisplayRig`). No real entities are added to or saved in the world.
- **Emotecraft `.json` Compatibility:** Drop standard Emotecraft animation files into `plugins/Kinemote/emotes/` — supports easing curves, loops, limb bends, and head/body gaze tracking.
- **Native Folia & Paper 1.21.5 Support:** Every task, viewer update, and API call runs through a region-safe scheduler (`Sched`) compatible with both Paper and Folia.
- **Automated Resource Pack Pipeline (Default) + Basic No-Pack Fallback:** Builds per-pixel limb models using `dynamicuv` (MIT), bakes worn vanilla and custom armor onto the player's skin, optionally bundles a 1.21.5 depth shader (`entity.vsh`) to prevent limb z-fighting, and delivers the pack automatically via Nexo, ItemsAdder, Oraxen, LobFile, built-in HTTP self-host, URL, or folder. For quick local testing without a resource pack, an experimental `renderer: basic` mode is also available in `config.yml` (uses the player's native head + plain rigid blocks, without elbow/knee bends).
- **Server-Ready Management:** In-game player & admin GUIs, categories, permissions, cooldowns, WorldGuard zone support, SQLite / remote database storage, multi-language (`en` / `es`), and SkinsRestorer integration.
- **Public Developer API:** Trigger emotes, register emotes dynamically from JSON, listen to lifecycle events, and integrate seamlessly with other plugins.

---

## Core vs Pro

| Capability | Kinemote Core (Open Source · GPL-3.0) | Kinemote Pro (Commercial) |
| --- | :---: | :---: |
| Emotecraft `.json` engine & bend solver | Yes | Yes |
| Packet-only `ItemDisplay` renderer (`ClientboundBundlePacket`) | Yes | Yes |
| Paper 1.21.5 & Folia region-safe scheduling | Yes | Yes |
| Resource Pack mode (`dynamicuv` + optional 1.21.5 depth shader) | Yes | Yes |
| Auto pack delivery (Nexo / ItemsAdder / Oraxen / LobFile / self-host / URL) | Yes | Yes |
| Player & Admin GUIs, categories, permissions, WorldGuard, storage | Yes | Yes |
| Public Developer API (`com.suebern.kinemote.emote.api`) | Yes | Yes |
| **Zero-Resource-Pack mode** (MineSkin player-head rigging, no pack required) | — | Yes |
| **Cinematic & Fixed Camera System + Camera Studio** | — | Yes |
| **Kinemote Studio** web animation editor integration | — | Planned |

---

## Requirements

- **Server:** Paper or Folia **1.21.5**
- **Java:** **Java 21** (e.g., Eclipse Temurin 21)
- **Optional Integrations:** SkinsRestorer, Nexo, ItemsAdder, Oraxen, LuckPerms, WorldGuard

---

## Building from Source

The Gradle wrapper (`9.3.1`) is included — no local Gradle installation is required.

```bash
# Linux / macOS
./gradlew build

# Windows (PowerShell / CMD)
.\gradlew.bat build
```

The compiled plugin JAR is written to:

```text
build/libs/Kinemote.jar
```

### Running Tests

Unit tests cover the Emotecraft `.json` parser (`EmoteData`), easing curves (`EmoteEase`), and rig/pose transformations (`Rig` & `Pose`):

```bash
./gradlew test
# Windows:
.\gradlew.bat test
```

---

## Quick Start

1. Place `Kinemote.jar` in your server's `plugins/` folder and start the server.
2. Drop your `.json` Emotecraft animation files into `plugins/Kinemote/emotes/` (subfolders are supported).
3. Configure how the generated resource pack is delivered in `plugins/Kinemote/pack.yml` (`auto` detects Nexo, ItemsAdder, or Oraxen automatically, or falls back to self-hosting).
4. Run `/kinemote reload` (and `/kinemote pack` if you edited `pack.yml`).
5. Play an emote with `/emote <name>` or open the admin menu with `/kinemote menu`.

---

## Commands & Permissions

### Commands (`/kinemote`, aliases: `/kine`, `/k`, `/emote`)

| Command | Description | Permission |
| --- | --- | --- |
| `/emote <name>` | Play an emote you have access to | `kinemote.use.<id>` / `kinemote.use.*` |
| `/kinemote stop` | Stop your active emote | Everyone |
| `/kinemote menu` | Open the admin management GUI | `kinemote.admin` |
| `/kinemote play <emote> [player]` | Play an emote on yourself or another player | `kinemote.admin` |
| `/kinemote stop [player]` | Stop a player's active emote | `kinemote.admin` |
| `/kinemote give access <player> emote\|category <id>` | Grant emote or category access | `kinemote.admin` |
| `/kinemote revoke access <player> emote\|category <id>` | Revoke emote or category access | `kinemote.admin` |
| `/kinemote inspect <player>` | Inspect a player's emote access | `kinemote.admin` |
| `/kinemote status` | View figure cache and pack delivery status | `kinemote.admin` |
| `/kinemote pack` | Rebuild and redeliver the resource pack | `kinemote.admin` |
| `/kinemote reload` | Reload emotes, settings, and language files | `kinemote.admin` |

### Permissions

- `kinemote.admin` *(default: `op`)* — Full admin access
- `kinemote.bypass.cooldown` *(default: `op`)* — Bypass emote cooldowns
- `kinemote.use.*` / `kinemote.use.<id>` *(default: `false`)* — Permission to use emotes
- `kinemote.category.*` / `kinemote.category.<id>` *(default: `false`)* — Permission to own emote categories

---

## Developer API

All public API classes live in `com.suebern.kinemote.emote.api`. See the full [Developer API Guide (docs/API.md)](docs/API.md) for Folia threading rules, method reference, and event listener examples.

```java
import com.suebern.kinemote.emote.api.EmoteApi;
import com.suebern.kinemote.emote.api.EmoteOptions;
import com.suebern.kinemote.emote.api.EmoteResult;
import org.bukkit.entity.Player;

// Folia-safe execution on the player's owning thread
EmoteApi.run(player, () -> {
    if (EmoteApi.exists("wave")) {
        EmoteResult result = EmoteApi.play(
            player,
            "wave",
            EmoteOptions.builder().cancelOnMove(true).build(),
            "my-plugin"
        );
    }
});

// Register an Emotecraft JSON emote dynamically at runtime
String error = EmoteApi.register("custom_wave", emotecraftJsonString);
```

### Bukkit Events

- `EmoteStartEvent` *(cancellable)* — Fired before a player starts an emote
- `EmoteEndEvent` — Fired when an emote ends (with `EmoteEndReason`)
- `EmoteFinalTeleportEvent` *(cancellable)* — Fired when an emote moves the player to its final position
- `EmoteOwnHeadEvent` — Fired when own-head visibility changes
- `EmoteRedeemEvent` — Fired when a redeemable emote/category item is used

---

## Architecture Overview

```text
src/main/java/com/suebern/kinemote/
├── command/        # /kinemote command & tab completion
├── emote/          # Emotecraft JSON parser, easing, pose solver, menus, rules & settings
│   └── api/        # Public Developer API & Bukkit events
├── lang/           # Multi-language localization loader (en / es)
├── pack/           # DynamicUV limb models, zip builder, 1.21.5 depth shader, pack delivery
├── render/         # Packet-only DisplayRig, NMS Wire wrapper, Audience, BodyHider, PacketGuard
├── rig/            # Player limb skeleton & pose math
├── sched/          # Paper & Folia region-safe scheduler abstraction
├── skin/           # Skin sheet downloader, SkinsRestorer hook, armor baking, PackFigures
└── storage/        # SQLite & remote database persistence (HikariCP)
```

---

## Roadmap

See [docs/ROADMAP.md](docs/ROADMAP.md) for upcoming engine milestones, including the planned **LuckPerms-style Web Editor** session workflow (`/kinemote editor` → browser editor → `/kinemote apply <code>`).

---

## Contributing

Contributions, bug reports, and pull requests are welcome! See [CONTRIBUTING.md](CONTRIBUTING.md) for build setup and coding conventions (including Folia thread-safety rules).

---

## Credits & Third-Party Notices

- **[dynamicuv](https://github.com/toxicity188/BetterModel)** by `toxicity188` (MIT License) — Per-pixel player limb UV model generation.
- **Emotecraft** animation `.json` format compatibility.
- Built for **PaperMC** and **Folia**.

---

## License

Kinemote Core is licensed under the **GNU General Public License v3.0 (GPL-3.0)**. See [LICENSE](LICENSE) for the full license text.
