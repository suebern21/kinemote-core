package com.suebern.kinemote.skin;

import com.destroystokyo.paper.profile.ProfileProperty;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

record SkinSheet(@NotNull BufferedImage image, boolean slim) {
    static final HttpClient HTTP = HttpClient.newBuilder()
        .connectTimeout(Duration.ofSeconds(15))
        .followRedirects(HttpClient.Redirect.NORMAL)
        .build();
    private static final int[] MIRROR_FACES = { 0, 1, 4, 3, 2, 5 };

    static @Nullable String textureValue(@NotNull Player player) {
        return player.getPlayerProfile().getProperties().stream()
            .filter(property -> property.getName().equals("textures"))
            .findFirst()
            .map(ProfileProperty::getValue)
            .orElse(null);
    }

    static @Nullable String skinKey(@NotNull String textureValue) {
        try {
            return skinJson(textureValue).get("url").getAsString() + (isSlim(textureValue) ? "|slim" : "|wide");
        } catch (RuntimeException e) {
            return null;
        }
    }

    static boolean isSlim(@NotNull String textureValue) {
        try {
            var metadata = skinJson(textureValue).getAsJsonObject("metadata");
            return metadata != null && metadata.has("model") && metadata.get("model").getAsString().equals("slim");
        } catch (RuntimeException e) {
            return false;
        }
    }

    static @NotNull SkinSheet download(@NotNull String textureValue) throws IOException, InterruptedException {
        var skin = skinJson(textureValue);
        var request = HttpRequest.newBuilder(URI.create(skin.get("url").getAsString())).timeout(Duration.ofSeconds(20)).build();
        var response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
        var image = ImageIO.read(new ByteArrayInputStream(response.body()));
        if (image == null) throw new IOException("The skin texture is not a readable image");
        return new SkinSheet(modern(image), isSlim(textureValue));
    }

    private static @NotNull JsonObject skinJson(@NotNull String textureValue) {
        var decoded = new String(Base64.getDecoder().decode(textureValue), StandardCharsets.UTF_8);
        return JsonParser.parseString(decoded).getAsJsonObject().getAsJsonObject("textures").getAsJsonObject("SKIN");
    }

    static @NotNull BufferedImage modern(@NotNull BufferedImage source) {
        var out = new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB);
        var graphics = out.createGraphics();
        graphics.drawImage(source, 0, 0, null);
        graphics.dispose();
        if (source.getHeight() == 32) {
            mirrorBox(out, 0, 16, 16, 48);
            mirrorBox(out, 40, 16, 32, 48);
        }
        return out;
    }

    private static void mirrorBox(@NotNull BufferedImage image, int sourceU, int sourceV, int targetU, int targetV) {
        var source = Limb.faces(sourceU, sourceV, 4, 12, 4);
        var target = Limb.faces(targetU, targetV, 4, 12, 4);
        for (int face = 0; face < 6; face++) {
            var from = source[face];
            var to = target[MIRROR_FACES[face]];
            for (int y = 0; y < from[3]; y++) {
                for (int x = 0; x < from[2]; x++) {
                    image.setRGB(to[0] + (from[2] - 1 - x), to[1] + y, image.getRGB(from[0] + x, from[1] + y));
                }
            }
        }
    }
}
