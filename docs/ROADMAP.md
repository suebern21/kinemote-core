# Kinemote Core — Technical Roadmap

This document outlines planned architectural work and upcoming improvements for **Kinemote Core**.

---

## 1. Planned Web Editor Integration (LuckPerms-Style Workflow)

A key long-term goal is allowing server administrators and creators to build, preview, and edit animations directly in the browser without manually juggling `.json` files — following a familiar **LuckPerms-style session flow**:

```text
In-game admin (/kinemote editor)
        │
        ▼  Creates a short-lived signed session payload (emote catalog + metadata)
Temporary Relay / Session Endpoint
        │
        ▼  Returns a one-time browser link (expires automatically)
Browser Animation Editor (keyframe timeline & rig preview)
        │
        ▼  Exports validated Emotecraft JSON changes + short apply code
In-game admin (/kinemote apply <code>)
        │
        ▼  Plugin fetches, validates JSON schema, saves & reloads safely on Folia
```

### Planned Design Principles
- **Zero open ports required on the Minecraft server:** Uses a pull-based session relay instead of requiring server owners to expose an HTTP port.
- **Strict schema validation:** Every animation returned by `/kinemote apply <code>` is validated through `EmoteData.read(...)` before writing to `plugins/Kinemote/emotes/`.
- **Permission-gated & ephemeral:** Only `kinemote.admin` can start sessions or apply changes; session tokens expire automatically after a short TTL.
- **Standard Emotecraft `.json` interchange:** Animations created in the web editor remain portable standard `.json` files.

---

## 2. Core Engine & Compatibility Milestones

- **Expanded Automated Test Coverage:** Add unit and simulation tests for `EmoteRun` (loop transitions, keyframe optimization), `PoseSolver` (bend angles and joint transforms), and `EmoteRegistry.slug(...)`.
- **Upcoming Minecraft / Paper / Folia Releases:** Track Mojang packet and shader changes beyond 1.21.5 and isolate NMS reflection mappings in `Wire` for easier multi-version maintenance.
- **Experimental `basic` No-Pack Mode Improvements:** Keep the zero-pack `renderer: basic` fallback lightweight and documented for quick local testing (while full articulated resource-pack rendering remains the default in Core).
- **Developer Documentation:** Add a dedicated `docs/API.md` with complete integration recipes for RPG, cosmetic, and dialogue plugins.
