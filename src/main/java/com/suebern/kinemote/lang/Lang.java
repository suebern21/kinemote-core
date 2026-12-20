package com.suebern.kinemote.lang;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.jetbrains.annotations.NotNull;
import org.yaml.snakeyaml.Yaml;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

/**
 * Text translation. Every text in the plugin is written in English and looked up here: the English text is the key.
 * Order of lookup: {@code plugins/Kinemote/lang/<code>.yml}, then the file bundled in the jar, then {@code en.yml},
 * then the English text itself, so a missing line is never shown empty or as a raw key. Server owners can add any
 * language by creating {@code lang/<code>.yml} and setting {@code language: <code>} in {@code config.yml}.
 */
public final class Lang {
    private static final String[] BUNDLED = { "en", "es" };
    private static volatile Map<String, String> translations = Map.of();
    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private Lang() {
    }

    public static void load(@NotNull String language, @NotNull File dataFolder, @NotNull Logger logger) {
        var folder = new File(dataFolder, "lang");
        if (!folder.isDirectory() && !folder.mkdirs()) logger.warning("Could not create " + folder);
        for (var code : BUNDLED) {
            var target = new File(folder, code + ".yml");
            if (target.exists()) continue;
            try (var stream = open(code)) {
                if (stream != null) Files.copy(stream, target.toPath(), StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                logger.warning("Could not write " + target + ": " + e.getMessage());
            }
        }
        var code = language.trim().toLowerCase(Locale.ROOT);
        var merged = new HashMap<String, String>();
        read(open("en"), merged, logger, "en");
        if (!code.isEmpty() && !code.equals("en")) {
            var bundled = open(code);
            read(bundled, merged, logger, code);
            var external = new File(folder, code + ".yml");
            if (external.isFile()) {
                try (var stream = Files.newInputStream(external.toPath())) {
                    read(stream, merged, logger, code);
                } catch (IOException e) {
                    logger.warning("Could not read " + external + ": " + e.getMessage());
                }
            } else if (bundled == null) logger.warning("Language '" + code + "' is not available; using English.");
        } else {
            var external = new File(folder, "en.yml");
            if (external.isFile()) {
                try (var stream = Files.newInputStream(external.toPath())) {
                    read(stream, merged, logger, "en");
                } catch (IOException e) {
                    logger.warning("Could not read " + external + ": " + e.getMessage());
                }
            }
        }
        translations = Map.copyOf(merged);
    }

    private static InputStream open(@NotNull String code) {
        return Lang.class.getResourceAsStream("/lang/" + code + ".yml");
    }

    private static void read(InputStream stream, @NotNull Map<String, String> into, @NotNull Logger logger, @NotNull String code) {
        if (stream == null) return;
        try (stream) {
            Map<?, ?> raw = new Yaml().load(new InputStreamReader(stream, StandardCharsets.UTF_8));
            if (raw != null) raw.forEach((key, value) -> {
                if (key != null && value != null) into.put(String.valueOf(key), String.valueOf(value));
            });
        } catch (Exception e) {
            logger.warning("Language file '" + code + "' is not valid: " + e.getMessage());
        }
    }

    public static @NotNull String tr(@NotNull String english, @NotNull Object... arguments) {
        var text = translations.getOrDefault(english, english);
        for (int i = 0; i < arguments.length; i++) text = text.replace("{" + i + "}", String.valueOf(arguments[i]));
        return text;
    }

    /** The translated text as a component: MiniMessage tags are read, and legacy {@code &} codes are converted. */
    public static @NotNull Component component(@NotNull String english, @NotNull Object... arguments) {
        return parse(tr(english, arguments));
    }

    /** Reads text written by an admin (names and lore): MiniMessage, or legacy {@code &} color codes. */
    public static @NotNull Component parse(@NotNull String text) {
        return MINI.deserialize(legacyToMini(text));
    }

    private static final String[] LEGACY = {"black", "dark_blue", "dark_green", "dark_aqua", "dark_red", "dark_purple", "gold", "gray",
        "dark_gray", "blue", "green", "aqua", "red", "light_purple", "yellow", "white"};

    /** Turns {@code &a}, {@code &l}, {@code &#RRGGBB} (and the same with §) into MiniMessage tags, so both styles can be mixed. */
    static @NotNull String legacyToMini(@NotNull String text) {
        var out = new StringBuilder(text.length() + 16);
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if ((c == '&' || c == '\u00a7') && i + 1 < text.length()) {
                char k = Character.toLowerCase(text.charAt(i + 1));
                if (k == '#' && i + 8 <= text.length() && text.substring(i + 2, i + 8).matches("[0-9a-fA-F]{6}")) {
                    out.append("<#").append(text, i + 2, i + 8).append('>');
                    i += 7;
                    continue;
                }
                int digit = Character.digit(k, 16);
                String tag = digit >= 0 ? LEGACY[digit] : switch (k) {
                    case 'l' -> "bold";
                    case 'o' -> "italic";
                    case 'n' -> "underlined";
                    case 'm' -> "strikethrough";
                    case 'k' -> "obfuscated";
                    case 'r' -> "reset";
                    default -> null;
                };
                if (tag != null) {
                    out.append('<').append(tag).append('>');
                    i++;
                    continue;
                }
            }
            out.append(c);
        }
        return out.toString();
    }
}
