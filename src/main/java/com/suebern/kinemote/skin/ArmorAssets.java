package com.suebern.kinemote.skin;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;

final class ArmorAssets {
    private static final String MANIFEST = "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json";
    private static final String HUMANOID = "humanoid";
    private static final String LEGGINGS = "humanoid_leggings";

    private interface Source {
        @Nullable byte[] read(@NotNull String path);
    }

    private record Folder(@NotNull Path root) implements Source {
        @Override
        public byte[] read(@NotNull String path) {
            var file = root.resolve(path).normalize();
            if (!file.startsWith(root) || !Files.isRegularFile(file)) return null;
            try {
                return Files.readAllBytes(file);
            } catch (IOException e) {
                return null;
            }
        }
    }

    private static final class Archive implements Source {
        private final Path file;
        private ZipFile zip;
        private long stamp = -1;

        Archive(@NotNull Path file) {
            this.file = file;
        }

        @Override
        public synchronized byte[] read(@NotNull String path) {
            try {
                long modified = Files.getLastModifiedTime(file).toMillis();
                if (zip == null || modified != stamp) {
                    if (zip != null) zip.close();
                    zip = new ZipFile(file.toFile());
                    stamp = modified;
                }
                ZipEntry entry = zip.getEntry(path);
                if (entry == null) return null;
                try (InputStream in = zip.getInputStream(entry)) {
                    return in.readAllBytes();
                }
            } catch (IOException e) {
                return null;
            }
        }
    }

    private final Plugin plugin;
    private final Path vanilla;
    private final List<Source> sources = new CopyOnWriteArrayList<>();
    private final AtomicBoolean downloading = new AtomicBoolean();

    ArmorAssets(@NotNull Plugin plugin) {
        this.plugin = plugin;
        this.vanilla = plugin.getDataFolder().toPath().resolve("internal").resolve("vanilla");
    }

    void prepare() {
        sources.clear();
        var plugins = plugin.getDataFolder().toPath().toAbsolutePath().getParent();
        var found = new ArrayList<Path>();
        for (var guess : List.of("Nexo/pack/pack.zip", "Nexo/pack", "Oraxen/pack/pack.zip", "Oraxen/pack", "ItemsAdder/output/generated.zip"))
            found.add(plugins.resolve(guess));
        for (var path : found) {
            if (Files.isDirectory(path)) sources.add(new Folder(path.toAbsolutePath().normalize()));
            else if (Files.isRegularFile(path)) sources.add(new Archive(path));
        }
        sources.add(new Folder(vanilla.toAbsolutePath().normalize()));
        if (!Files.isRegularFile(vanilla.resolve(".version"))) download();
    }

    private void download() {
        if (!downloading.compareAndSet(false, true)) return;
        var thread = new Thread(() -> {
            try {
                fetchVanilla();
            } catch (IOException | RuntimeException e) {
                plugin.getLogger().log(Level.WARNING, "Armor textures could not be downloaded: " + e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            } finally {
                downloading.set(false);
            }
        }, "Kinemote-Armor");
        thread.setDaemon(true);
        thread.start();
    }

    private void fetchVanilla() throws IOException, InterruptedException {
        var version = Bukkit.getMinecraftVersion();
        var manifest = json(MANIFEST);
        String versionUrl = null;
        for (var element : manifest.getAsJsonArray("versions")) {
            var entry = element.getAsJsonObject();
            if (entry.get("id").getAsString().equals(version)) versionUrl = entry.get("url").getAsString();
        }
        if (versionUrl == null) throw new IOException("Unknown version " + version);
        var clientUrl = json(versionUrl).getAsJsonObject("downloads").getAsJsonObject("client").get("url").getAsString();
        var request = HttpRequest.newBuilder(URI.create(clientUrl)).timeout(Duration.ofMinutes(5)).build();
        var response = SkinSheet.HTTP.send(request, HttpResponse.BodyHandlers.ofInputStream());
        if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
        int count = 0;
        try (var zip = new ZipInputStream(response.body())) {
            for (ZipEntry entry; (entry = zip.getNextEntry()) != null; ) {
                var name = entry.getName();
                boolean wanted = name.startsWith("assets/minecraft/equipment/") && name.endsWith(".json")
                    || name.startsWith("assets/minecraft/textures/entity/equipment/humanoid") && name.endsWith(".png");
                if (!wanted || entry.isDirectory()) continue;
                var target = vanilla.resolve(name).normalize();
                if (!target.startsWith(vanilla)) continue;
                Files.createDirectories(target.getParent());
                Files.write(target, zip.readAllBytes());
                count++;
            }
        }
        Files.writeString(vanilla.resolve(".version"), version);
        plugin.getLogger().info("Armor textures ready (" + count + " files, " + version + ").");
    }

    private static JsonObject json(@NotNull String url) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(30)).build();
        var response = SkinSheet.HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) throw new IOException("HTTP " + response.statusCode());
        return JsonParser.parseString(response.body()).getAsJsonObject();
    }

    @NotNull Map<EquipmentSlot, BufferedImage> sheets(@NotNull ArmorLook look) {
        var out = new EnumMap<EquipmentSlot, BufferedImage>(EquipmentSlot.class);
        for (var entry : look.worn().entrySet()) {
            var sheet = sheet(entry.getValue(), entry.getKey() == EquipmentSlot.LEGS);
            if (sheet != null) out.put(entry.getKey(), SkinSheet.modern(sheet));
        }
        return out;
    }

    private @Nullable BufferedImage sheet(@NotNull ArmorLook.Worn worn, boolean leggings) {
        var id = split(worn.asset());
        var kind = leggings ? LEGGINGS : HUMANOID;
        var layers = layers(id[0], id[1], kind);
        BufferedImage result = null;
        for (var layer : layers) {
            var image = texture(layer.texture()[0], layer.texture()[1], kind);
            if (image == null) continue;
            if (layer.dyeable()) tint(image, worn.dye() != -1 ? worn.dye() : layer.undyed());
            if (result == null) {
                result = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
            }
            var graphics = result.createGraphics();
            graphics.drawImage(image, 0, 0, null);
            graphics.dispose();
        }
        return result;
    }

    private record Layer(@NotNull String[] texture, boolean dyeable, int undyed) {
    }

    private @NotNull List<Layer> layers(@NotNull String namespace, @NotNull String name, @NotNull String kind) {
        var raw = read("assets/" + namespace + "/equipment/" + name + ".json");
        var layers = new ArrayList<Layer>();
        if (raw != null) {
            try {
                var array = JsonParser.parseString(new String(raw, StandardCharsets.UTF_8)).getAsJsonObject()
                    .getAsJsonObject("layers").getAsJsonArray(kind);
                if (array != null) {
                    for (var element : array) {
                        var layer = element.getAsJsonObject();
                        if (!layer.has("texture")) continue;
                        var dye = layer.has("dyeable") ? layer.getAsJsonObject("dyeable") : null;
                        int undyed = dye != null && dye.has("color_when_undyed") ? dye.get("color_when_undyed").getAsInt() : 0xFFFFFF;
                        layers.add(new Layer(split(layer.get("texture").getAsString()), dye != null, undyed));
                    }
                    return layers;
                }
            } catch (RuntimeException ignored) {
            }
        }
        layers.add(new Layer(new String[] { namespace, name }, false, 0xFFFFFF));
        return layers;
    }

    private @Nullable BufferedImage texture(@NotNull String namespace, @NotNull String name, @NotNull String kind) {
        var bytes = read("assets/" + namespace + "/textures/entity/equipment/" + kind + "/" + name + ".png");
        if (bytes == null) return null;
        try {
            var image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null) return null;
            var copy = new BufferedImage(image.getWidth(), image.getHeight(), BufferedImage.TYPE_INT_ARGB);
            var graphics = copy.createGraphics();
            graphics.drawImage(image, 0, 0, null);
            graphics.dispose();
            return copy;
        } catch (IOException e) {
            return null;
        }
    }

    private @Nullable byte[] read(@NotNull String path) {
        for (var source : sources) {
            var bytes = source.read(path);
            if (bytes != null) return bytes;
        }
        return null;
    }

    private static void tint(@NotNull BufferedImage image, int color) {
        int red = (color >> 16) & 255, green = (color >> 8) & 255, blue = color & 255;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int argb = image.getRGB(x, y);
                int alpha = argb >>> 24;
                if (alpha == 0) continue;
                int r = ((argb >> 16) & 255) * red / 255;
                int g = ((argb >> 8) & 255) * green / 255;
                int b = (argb & 255) * blue / 255;
                image.setRGB(x, y, (alpha << 24) | (r << 16) | (g << 8) | b);
            }
        }
    }

    private static @NotNull String[] split(@NotNull String id) {
        int colon = id.indexOf(':');
        return colon < 0 ? new String[] { "minecraft", id } : new String[] { id.substring(0, colon), id.substring(colon + 1) };
    }
}
