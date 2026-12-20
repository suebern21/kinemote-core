package com.suebern.kinemote.pack;

import org.jetbrains.annotations.NotNull;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Builds Kinemote's resource pack: the player limb models and their item definitions. Model files with identical content (the
 * mirrored left and right limbs share their pixel quads) are written once and every item definition points to that copy, which
 * removes thousands of entries without changing what the client draws. The same merge BetterModelAnim did.
 */
public final class PackBuilder {
    private PackBuilder() {
    }

    /** The finished pack: where it is and its SHA-1, which clients use to tell whether they already have it. */
    public record Built(@NotNull Path file, @NotNull String sha1, int entries) {
    }

    private static final Pattern MODEL_PATH = Pattern.compile("(?:^|/)models/(.+)\\.json$");
    private static final Pattern ITEM_PATH = Pattern.compile("(?:^|/)items/.+\\.json$");
    private static final Pattern REFERENCE = Pattern.compile("\"([a-z0-9_.-]+:[^\"]+)\"");

    private record Entry(String path, byte[] bytes) {
    }

    /** Only the assets, keyed by path inside the pack; used to place them in Nexo, ItemsAdder or Oraxen. */
    public static @NotNull java.util.Map<String, byte[]> assets() {
        return assets(false);
    }

    private static final Pattern MODEL_NAME = Pattern.compile("(?:^|/)models/player_limb/(.+)_\\d+\\.json$");

    /**
     * The upper arms and legs are modelled hanging from their top. Their origin goes to their lower end instead, the joint, so that
     * with the forearm (origin at its top) both turn around the very same point: the client blends each piece's position in a straight
     * line and its turn along an arc, and pieces that turn around different points part at the joint in a fast bend.
     */
    private static final java.util.Set<String> UPPER_LIMBS = java.util.Set.of("right_arm", "left_arm", "right_slim_arm", "left_slim_arm", "right_leg", "left_leg");
    /** Height of an upper limb in the model's units: 6 skin pixels of 0.9375. */
    static final float LIMB_LENGTH = 5.625F;

    private static byte @NotNull [] liftToJoint(byte @NotNull [] json) {
        var root = com.google.gson.JsonParser.parseString(new String(json, StandardCharsets.UTF_8)).getAsJsonObject();
        for (var element : root.getAsJsonArray("elements")) {
            var box = element.getAsJsonObject();
            for (var key : new String[] { "from", "to" }) {
                var corner = box.getAsJsonArray(key);
                corner.set(1, new com.google.gson.JsonPrimitive(corner.get(1).getAsFloat() + LIMB_LENGTH));
            }
        }
        return root.toString().getBytes(StandardCharsets.UTF_8);
    }

    /** With {@code depth} every model is pointed at the texture of its piece's depth rank (see {@link DepthShader}). */
    private static @NotNull java.util.Map<String, byte[]> assets(boolean depth) {
        var entries = new ArrayList<Entry>();
        LimbModels.write(resource -> entries.add(new Entry(resource.path(), resource.build())));
        var extra = new java.util.LinkedHashMap<String, byte[]>();
        for (int i = 0; i < entries.size(); i++) {
            var entry = entries.get(i);
            var name = MODEL_NAME.matcher(entry.path());
            if (name.find() && UPPER_LIMBS.contains(name.group(1))) entries.set(i, new Entry(entry.path(), liftToJoint(entry.bytes())));
        }
        if (depth) {
            for (int i = 0; i < entries.size(); i++) {
                var entry = entries.get(i);
                var name = MODEL_NAME.matcher(entry.path());
                if (!name.find()) continue;
                int rank = DepthShader.rank(name.group(1));
                if (rank == 0) continue;
                var json = new String(entry.bytes(), StandardCharsets.UTF_8);
                entries.set(i, new Entry(entry.path(), DepthShader.retarget(json, rank).getBytes(StandardCharsets.UTF_8)));
                DepthShader.textures(extra, rank);
            }
        }
        var canonical = new HashMap<String, String>();
        var redirect = new HashMap<String, String>();
        var dropped = new HashSet<String>();
        for (var entry : entries) {
            var match = MODEL_PATH.matcher(entry.path());
            if (!match.find()) continue;
            var reference = LimbModels.NAMESPACE + ":" + match.group(1);
            var first = canonical.putIfAbsent(new String(entry.bytes(), StandardCharsets.UTF_8), reference);
            if (first != null) {
                redirect.put(reference, first);
                dropped.add(entry.path());
            }
        }
        var out = new java.util.LinkedHashMap<String, byte[]>();
        for (var entry : entries) {
            if (dropped.contains(entry.path())) continue;
            if (!redirect.isEmpty() && ITEM_PATH.matcher(entry.path()).find()) {
                var text = new String(entry.bytes(), StandardCharsets.UTF_8);
                var replaced = REFERENCE.matcher(text).replaceAll(found -> {
                    var target = redirect.get(found.group(1));
                    return java.util.regex.Matcher.quoteReplacement(target != null ? "\"" + target + "\"" : found.group());
                });
                out.put(entry.path(), replaced.getBytes(StandardCharsets.UTF_8));
            } else {
                out.put(entry.path(), entry.bytes());
            }
        }
        out.putAll(extra);
        return out;
    }

    private static final String MCMETA = """
        {
          "pack": {
            "pack_format": 55,
            "supported_formats": { "min_inclusive": 46, "max_inclusive": 999 },
            "min_format": 46,
            "max_format": 999,
            "description": "Kinemote emotes"
          }%OVERLAYS%
        }
        """;

    /** Only 1.21.5 (pack format 55) reads the overlay with the depth shader. */
    private static final String OVERLAYS = ",\n  \"overlays\": { \"entries\": [ { \"formats\": { \"min_inclusive\": 55, \"max_inclusive\": 55 }, \"directory\": \""
        + DepthShader.OVERLAY + "\" } ] }";

    /** Writes the whole pack as a zip and returns it with its SHA-1. */
    public static @NotNull Built build(@NotNull Path file, boolean depth) throws IOException {
        var assets = assets();
        var bytes = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(bytes)) {
            put(zip, "pack.mcmeta", MCMETA.replace("%OVERLAYS%", depth ? OVERLAYS : "").getBytes(StandardCharsets.UTF_8));
            for (var entry : assets.entrySet()) put(zip, entry.getKey(), entry.getValue());
            if (depth) {
                for (var entry : assets(true).entrySet()) put(zip, DepthShader.OVERLAY + "/" + entry.getKey(), entry.getValue());
                put(zip, DepthShader.OVERLAY + "/assets/minecraft/shaders/core/entity.vsh", DepthShader.vertex().getBytes(StandardCharsets.UTF_8));
            }
        }
        var data = bytes.toByteArray();
        Files.createDirectories(file.getParent());
        var tmp = file.resolveSibling(file.getFileName() + ".tmp");
        Files.write(tmp, data);
        Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        return new Built(file, sha1(data), assets.size() + 1);
    }

    private static void put(@NotNull ZipOutputStream zip, @NotNull String path, byte @NotNull [] data) throws IOException {
        var entry = new ZipEntry(path);
        entry.setTime(0L);
        zip.putNextEntry(entry);
        zip.write(data);
        zip.closeEntry();
    }

    private static @NotNull String sha1(byte @NotNull [] data) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-1").digest(data));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
