# Kinemote Core — Developer API Guide

Kinemote Core exposes a clean, Folia-safe Java API in `com.suebern.kinemote.emote.api` so other Paper and Folia plugins can trigger emotes, register Emotecraft `.json` animations dynamically, manage player access, and react to lifecycle events.

---

## 1. Declaring the Dependency

Add `Kinemote` as an optional or required dependency in your `paper-plugin.yml`:

```yaml
dependencies:
  server:
    Kinemote:
      load: BEFORE
      required: false
```

---

## 2. Thread Safety (Paper & Folia)

On Folia, player state belongs to the player's owning region thread. Calling `EmoteApi.play(...)`, `EmoteApi.playCopy(...)`, or `EmoteApi.stop(...)` from another thread throws `IllegalStateException`.

Always wrap player-bound calls with `EmoteApi.run(player, ...)`:

```java
import com.suebern.kinemote.emote.api.EmoteApi;
import com.suebern.kinemote.emote.api.EmoteOptions;
import com.suebern.kinemote.emote.api.EmoteResult;
import org.bukkit.entity.Player;

public void playGreeting(Player player) {
    EmoteApi.run(player, () -> {
        if (!EmoteApi.exists("wave")) return;

        EmoteOptions options = EmoteOptions.builder()
            .cancelOnMove(true)
            .cancelOnSneak(true)
            .cancelOnDamage(true)
            .build();

        EmoteResult result = EmoteApi.play(player, "wave", options, "my-rpg-plugin");
        if (!result.started() && result.error() != null) {
            player.sendMessage(result.error());
        }
    });
}
```

---

## 3. Core `EmoteApi` Methods

| Method | Description |
| --- | --- |
| `EmoteApi.run(Player, Runnable)` | Executes a task on the player's owning thread (safe on both Paper and Folia). |
| `EmoteApi.play(Player, String emote, String source)` | Plays an emote with default settings. Returns `EmoteResult(started, error)`. |
| `EmoteApi.play(Player, String emote, EmoteOptions, String source)` | Plays an emote with custom per-call overrides. |
| `EmoteApi.playCopy(Player, Location, String emote)` | Plays a standalone visual copy of the player's figure at any world location. |
| `EmoteApi.stop(Player)` | Stops the player's currently running emote. |
| `EmoteApi.isPlaying(Player)` / `EmoteApi.current(Player)` | Inspects whether a player is currently emoting and which emote ID is active. |
| `EmoteApi.exists(String)` / `EmoteApi.emotes()` | Queries loaded emote IDs. |
| `EmoteApi.register(String id, String emotecraftJson)` | Registers an Emotecraft `.json` animation dynamically at runtime. Returns `null` on success or an error message on invalid JSON. |
| `EmoteApi.canUse(Player, String)` / `EmoteApi.hasAccess(Player, String)` | Checks rules/permissions or unlocked ownership. |
| `EmoteApi.give(UUID, String, String origin)` / `EmoteApi.take(UUID, String)` | Grants or revokes persistent emote ownership asynchronously (`CompletableFuture<Boolean>`). |
| `EmoteApi.giveCategory(...)` / `EmoteApi.takeCategory(...)` | Grants or revokes persistent category ownership asynchronously. |

---

## 4. Registering Emotes Dynamically

Plugins can bundle Emotecraft `.json` files in their own resources and register them at startup:

```java
String error = EmoteApi.register("guild_salute", jsonText);
if (error != null) {
    getLogger().warning("Could not register guild_salute: " + error);
}
```

---

## 5. Listening to Bukkit Events

All events live in `com.suebern.kinemote.emote.api`:

- **`EmoteStartEvent`** *(Cancellable)* — Fired before an emote begins. Provides `emote()` and `source()`.
- **`EmoteEndEvent`** — Fired when an emote ends. Provides `emote()` and `reason()` (`EmoteEndReason`: `FINISHED`, `SNEAK`, `MOVE`, `DAMAGE`, `TIMEOUT`, `REPLACED`, `STOPPED`, `TELEPORT`, `DEATH`, `QUIT`, `RELOAD`).
- **`EmoteFinalTeleportEvent`** *(Cancellable)* — Fired before moving a player to an emote's final displacement spot.
- **`EmoteOwnHeadEvent`** — Fired when own-head visibility toggles.
- **`EmoteRedeemEvent`** — Fired when a player redeems an emote/category item.

```java
import com.suebern.kinemote.emote.api.EmoteStartEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;

public final class CombatEmoteGuard implements Listener {
    @EventHandler
    public void onEmoteStart(EmoteStartEvent event) {
        if (isInDuel(event.getPlayer())) {
            event.setCancelled(true);
        }
    }
}
```
