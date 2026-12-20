package com.suebern.kinemote.storage;

import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.NotNull;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public record StorageConfig(
    @NotNull StorageType type,
    @NotNull String file,
    @NotNull String host,
    int port,
    @NotNull String database,
    @NotNull String user,
    @NotNull String password,
    int poolSize
) {
    public static final String FILE_NAME = "storage.yml";

    public static @NotNull StorageConfig load(@NotNull Path dataFolder) throws IOException {
        var path = dataFolder.resolve(FILE_NAME);
        if (Files.notExists(path)) writeDefaults(dataFolder, path);
        var yaml = YamlConfiguration.loadConfiguration(path.toFile());
        var requested = yaml.getString("type", "sqlite");
        var type = StorageType.parse(requested);
        if (type == null) throw new IOException(FILE_NAME + ": unknown type '" + requested + "' (use sqlite, mariadb or mysql)");
        return new StorageConfig(
            type,
            yaml.getString("sqlite.file", "data.db"),
            yaml.getString("remote.host", "localhost"),
            yaml.getInt("remote.port", 3306),
            yaml.getString("remote.database", "kinemote"),
            yaml.getString("remote.user", "kinemote"),
            yaml.getString("remote.password", ""),
            Math.max(2, yaml.getInt("remote.pool-size", 5))
        );
    }

    private static void writeDefaults(@NotNull Path dataFolder, @NotNull Path path) throws IOException {
        Files.createDirectories(dataFolder);
        var yaml = new YamlConfiguration();
        yaml.set("type", "sqlite");
        yaml.set("sqlite.file", "data.db");
        yaml.set("remote.host", "localhost");
        yaml.set("remote.port", 3306);
        yaml.set("remote.database", "kinemote");
        yaml.set("remote.user", "kinemote");
        yaml.set("remote.password", "");
        yaml.set("remote.pool-size", 5);
        yaml.save(path.toFile());
    }
}
