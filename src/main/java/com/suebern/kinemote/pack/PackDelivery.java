package com.suebern.kinemote.pack;

import com.sun.net.httpserver.HttpServer;
import com.suebern.kinemote.sched.Sched;
import net.kyori.adventure.resource.ResourcePackInfo;
import net.kyori.adventure.resource.ResourcePackRequest;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Stream;

/**
 * Builds Kinemote's resource pack and gets it to the players. With Nexo, ItemsAdder or Oraxen the pack goes into theirs (they send
 * it); otherwise Kinemote sends it itself, from LobFile, from its own small web server or from any address the owner gives.
 * {@link #disable} takes every trace away again: the copies in other plugins, the pack on the players and its own folder.
 */
public final class PackDelivery implements Listener {
    public enum Method {
        AUTO, NEXO, ITEMSADDER, ORAXEN, FOLDER, LOBFILE, SELF_HOST, URL;

        static @NotNull Method of(@Nullable String key) {
            if (key == null) return AUTO;
            try {
                return valueOf(key.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
            } catch (IllegalArgumentException e) {
                return AUTO;
            }
        }
    }

    private static final String FILE_NAME = "pack.yml";
    private static final String ZIP = "Kinemote.zip";
    /** The id the pack is sent with, so it can be taken off the players again without touching other packs. */
    private static final UUID PACK_ID = UUID.nameUUIDFromBytes("kinemote:resource-pack".getBytes(StandardCharsets.UTF_8));

    private final Plugin plugin;
    private final Path folder;
    private final Path placedList;
    private volatile Method used;
    private volatile @Nullable ResourcePackInfo info;
    private volatile @Nullable HttpServer server;
    private volatile boolean closed;
    private boolean required;
    private Component prompt = Component.empty();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).build();

    public PackDelivery(@NotNull Plugin plugin) {
        this.plugin = plugin;
        this.folder = plugin.getDataFolder().toPath().resolve("pack");
        this.placedList = folder.resolve("placed.txt");
    }

    /** Builds the pack and delivers it the configured way. Runs its slow part off the main thread. */
    public void enable() {
        var config = loadConfig();
        required = config.getBoolean("required", false);
        var text = config.getString("prompt", "");
        prompt = text == null || text.isBlank() ? Component.empty() : MiniMessage.miniMessage().deserialize(text);
        Bukkit.getPluginManager().registerEvents(this, plugin);
        DepthShader.debug = config.getBoolean("depth-shader-debug", false);
        Sched.async(() -> {
            try {
                var built = PackBuilder.build(folder.resolve(ZIP), config.getBoolean("depth-shader", true));
                if (closed) return;
                deliver(config, built);
            } catch (Exception e) {
                plugin.getLogger().warning("Resource pack: could not be built or delivered: " + e);
            }
        });
    }

    private @NotNull YamlConfiguration loadConfig() {
        var file = new File(plugin.getDataFolder(), FILE_NAME);
        if (!file.isFile()) {
            try {
                plugin.saveResource(FILE_NAME, false);
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Resource pack: the default pack.yml is missing from the jar.");
            }
        }
        return YamlConfiguration.loadConfiguration(file);
    }

    private void deliver(@NotNull YamlConfiguration config, @NotNull PackBuilder.Built built) throws IOException, InterruptedException {
        var method = Method.of(config.getString("delivery"));
        if (method == Method.AUTO) method = detect(config);
        used = method;
        // The shader travels inside the zip Kinemote builds; plugins that take loose assets (ItemsAdder, Oraxen, a folder) do not get it.
        boolean zip = method == Method.NEXO || method == Method.LOBFILE || method == Method.SELF_HOST || method == Method.URL;
        com.suebern.kinemote.render.Seams.packSameWidth(zip && config.getBoolean("depth-shader", true));
        var plugins = plugin.getDataFolder().getParentFile().toPath();
        var stamp = folder.resolve("delivered.txt");
        var signature = method.name() + ":" + built.sha1();
        boolean unchanged = Files.isRegularFile(stamp) && Files.readString(stamp).trim().equals(signature);
        if (unchanged && (method == Method.NEXO || method == Method.ITEMSADDER || method == Method.ORAXEN || method == Method.FOLDER)) {
            plugin.getLogger().info("Resource pack: unchanged, already inside " + method.name().toLowerCase(Locale.ROOT) + ".");
            return;
        }
        Files.writeString(stamp, signature);
        switch (method) {
            case NEXO -> {
                var target = plugins.resolve("Nexo/pack/external_packs/" + ZIP);
                Files.createDirectories(target.getParent());
                Files.copy(built.file(), target, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
                remember(List.of(target));
                console("nexo reload pack");
                plugin.getLogger().info("Resource pack: added to Nexo (pack/external_packs). Nexo sends it.");
            }
            case ITEMSADDER -> {
                remember(place(plugins.resolve("ItemsAdder/contents/kinemote/resourcepack"), true));
                console("iazip");
                plugin.getLogger().info("Resource pack: added to ItemsAdder (contents/kinemote). ItemsAdder sends it.");
            }
            case ORAXEN -> {
                remember(place(plugins.resolve("Oraxen/pack"), false));
                console("oraxen reload pack");
                plugin.getLogger().info("Resource pack: added to Oraxen (pack/assets). Oraxen sends it.");
            }
            case FOLDER -> {
                var path = config.getString("folder", "");
                if (path == null || path.isBlank()) {
                    plugin.getLogger().warning("Resource pack: delivery is 'folder' but 'folder' is empty in pack.yml.");
                    return;
                }
                remember(place(plugins.resolve(path), false));
                plugin.getLogger().info("Resource pack: assets copied to plugins/" + path + ". Rebuild that plugin's pack to include them.");
            }
            case LOBFILE -> {
                var key = config.getString("lobfile.api-key", "");
                if (key == null || key.isBlank()) {
                    plugin.getLogger().warning("Resource pack: delivery is LobFile but 'lobfile.api-key' is empty in pack.yml.");
                    return;
                }
                send(uploadToLobFile(key.trim(), built), built.sha1());
            }
            case SELF_HOST -> send(selfHost(config, built), built.sha1());
            case URL -> {
                var url = config.getString("url", "");
                if (url == null || url.isBlank()) {
                    plugin.getLogger().warning("Resource pack: delivery is 'url' but 'url' is empty in pack.yml.");
                    return;
                }
                plugin.getLogger().info("Resource pack: upload plugins/Kinemote/pack/" + ZIP + " to " + url + " (its SHA-1 is " + built.sha1() + ").");
                send(url.trim(), built.sha1());
            }
            default -> {
            }
        }
    }

    private @NotNull Method detect(@NotNull YamlConfiguration config) {
        var manager = Bukkit.getPluginManager();
        if (manager.getPlugin("Nexo") != null) return Method.NEXO;
        if (manager.getPlugin("ItemsAdder") != null) return Method.ITEMSADDER;
        if (manager.getPlugin("Oraxen") != null) return Method.ORAXEN;
        var key = config.getString("lobfile.api-key", "");
        return key != null && !key.isBlank() ? Method.LOBFILE : Method.SELF_HOST;
    }

    /** Copies the assets under {@code root}, keeping the {@code assets/...} layout. Returns every file written. */
    private @NotNull List<Path> place(@NotNull Path root, boolean wholeFolder) throws IOException {
        var written = new ArrayList<Path>();
        if (wholeFolder) written.add(root.getParent());
        for (var entry : PackBuilder.assets().entrySet()) {
            var target = root.resolve(entry.getKey());
            Files.createDirectories(target.getParent());
            Files.write(target, entry.getValue());
            if (!wholeFolder) written.add(target);
        }
        if (!wholeFolder) written.add(root.resolve("assets/" + LimbModels.NAMESPACE));
        return written;
    }

    private void remember(@NotNull List<Path> paths) throws IOException {
        Files.createDirectories(folder);
        var lines = new ArrayList<String>();
        if (Files.isRegularFile(placedList)) lines.addAll(Files.readAllLines(placedList));
        for (var path : paths) lines.add(path.toAbsolutePath().toString());
        Files.write(placedList, lines);
    }

    private @NotNull String uploadToLobFile(@NotNull String key, @NotNull PackBuilder.Built built) throws IOException, InterruptedException {
        var boundary = "----Kinemote" + UUID.randomUUID().toString().replace("-", "");
        var head = ("--" + boundary + "\r\nContent-Disposition: form-data; name=\"sha_1\"\r\n\r\n" + built.sha1() + "\r\n"
            + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + ZIP + "\"\r\n"
            + "Content-Type: application/zip\r\n\r\n").getBytes(StandardCharsets.UTF_8);
        var tail = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
        var body = HttpRequest.BodyPublishers.concat(HttpRequest.BodyPublishers.ofByteArray(head),
            HttpRequest.BodyPublishers.ofFile(built.file()), HttpRequest.BodyPublishers.ofByteArray(tail));
        var request = HttpRequest.newBuilder(URI.create("https://lobfile.com/api/v3/upload"))
            .timeout(Duration.ofMinutes(2))
            .header("X-API-Key", key)
            .header("Content-Type", "multipart/form-data; boundary=" + boundary)
            .POST(body).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        var json = com.google.gson.JsonParser.parseString(response.body()).getAsJsonObject();
        if (!json.has("success") || !json.get("success").getAsBoolean() || !json.has("url")) {
            throw new IOException("LobFile refused the upload: " + (json.has("error") ? json.get("error").getAsString() : "HTTP " + response.statusCode()));
        }
        var url = json.get("url").getAsString();
        plugin.getLogger().info("Resource pack: uploaded to LobFile (" + url + ").");
        return url;
    }

    private @NotNull String selfHost(@NotNull YamlConfiguration config, @NotNull PackBuilder.Built built) throws IOException {
        int port = config.getInt("self-host.port", 8164);
        var address = config.getString("self-host.public-address", "");
        if (address == null || address.isBlank()) {
            address = Bukkit.getIp();
            if (address == null || address.isBlank()) address = "localhost";
            plugin.getLogger().warning("Resource pack: 'self-host.public-address' is empty in pack.yml; using " + address
                + ". Set it to the address players use to join, or they will not be able to download the pack.");
        }
        var web = HttpServer.create(new InetSocketAddress(port), 0);
        var file = built.file();
        web.createContext("/" + ZIP, exchange -> {
            try (exchange) {
                var data = Files.readAllBytes(file);
                exchange.getResponseHeaders().add("Content-Type", "application/zip");
                exchange.sendResponseHeaders(200, data.length);
                exchange.getResponseBody().write(data);
            }
        });
        web.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(2, runnable -> {
            var thread = new Thread(runnable, "Kinemote-Pack-Web");
            thread.setDaemon(true);
            return thread;
        }));
        web.start();
        server = web;
        var url = "http://" + address.trim() + ":" + port + "/" + ZIP + "?h=" + built.sha1();
        plugin.getLogger().info("Resource pack: served on port " + port + " (" + url + "). The port must be open to players.");
        return url;
    }

    private void send(@NotNull String url, @NotNull String sha1) {
        info = ResourcePackInfo.resourcePackInfo(PACK_ID, URI.create(url), sha1);
        Sched.global(() -> Bukkit.getOnlinePlayers().forEach(this::send));
    }

    private void send(@NotNull Player player) {
        var pack = info;
        if (pack == null || closed) return;
        player.sendResourcePacks(ResourcePackRequest.resourcePackRequest().packs(pack).required(required).prompt(prompt).replace(false));
    }

    @EventHandler
    public void onJoin(@NotNull PlayerJoinEvent event) {
        var player = event.getPlayer();
        Sched.entityLater(player, () -> {
            if (player.isOnline()) send(player);
        }, 20L);
    }

    private void console(@NotNull String command) {
        Sched.global(() -> {
            try {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Resource pack: '/" + command + "' failed: " + e.getMessage());
            }
        });
    }

    /** The server is stopping: stop serving and listening, but leave everything in place for the next start. */
    public void close() {
        closed = true;
        HandlerList.unregisterAll(this);
        var web = server;
        if (web != null) web.stop(0);
        server = null;
    }

    /** What the pack uses now, for the status command. */
    public @NotNull String describe() {
        var method = used;
        return method == null ? "being prepared" : method.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /**
     * Turns the pack off: players lose it at once, the copies placed in other plugins are deleted (and those plugins rebuild their
     * pack), the web server stops, and Kinemote's own pack folder is deleted so it takes no space.
     */
    public void disable() {
        closed = true;
        HandlerList.unregisterAll(this);
        var web = server;
        if (web != null) web.stop(0);
        server = null;
        if (info != null) Sched.global(() -> Bukkit.getOnlinePlayers().forEach(p -> p.removeResourcePacks(PACK_ID)));
        info = null;
        boolean nexo = false, itemsAdder = false, oraxen = false;
        try {
            if (Files.isRegularFile(placedList)) {
                for (var line : Files.readAllLines(placedList)) {
                    if (line.isBlank()) continue;
                    var path = Path.of(line);
                    nexo |= line.contains("Nexo");
                    itemsAdder |= line.contains("ItemsAdder");
                    oraxen |= line.contains("Oraxen");
                    delete(path);
                }
            }
            delete(folder);
        } catch (IOException e) {
            plugin.getLogger().warning("Resource pack: could not delete every file: " + e.getMessage());
        }
        if (nexo) console("nexo reload pack");
        if (itemsAdder) console("iazip");
        if (oraxen) console("oraxen reload pack");
    }

    private static void delete(@NotNull Path path) throws IOException {
        if (!Files.exists(path)) return;
        if (Files.isDirectory(path)) {
            try (Stream<Path> walk = Files.walk(path)) {
                for (var p : walk.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(p);
            }
        } else {
            Files.deleteIfExists(path);
        }
    }
}
