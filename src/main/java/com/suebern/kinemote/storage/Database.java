package com.suebern.kinemote.storage;

import org.jetbrains.annotations.NotNull;
import org.sqlite.SQLiteConfig;
import org.sqlite.SQLiteDataSource;

import javax.sql.DataSource;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;

public final class Database implements AutoCloseable {
    private final StorageType type;
    private final DataSource source;
    private final Runnable closer;

    private Database(@NotNull StorageType type, @NotNull DataSource source, @NotNull Runnable closer) {
        this.type = type;
        this.source = source;
        this.closer = closer;
    }

    public static @NotNull Database open(@NotNull StorageConfig config, @NotNull Path dataFolder) throws SQLException {
        var database = config.type().remote() ? remote(config) : sqlite(config, dataFolder);
        try (var connection = database.connection(); var statement = connection.createStatement()) {
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS player_emotes (uuid CHAR(36) NOT NULL, emote VARCHAR(96) NOT NULL,"
                + " source VARCHAR(32) NOT NULL, acquired_at BIGINT NOT NULL, PRIMARY KEY (uuid, emote))");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS player_categories (uuid CHAR(36) NOT NULL, category VARCHAR(96) NOT NULL,"
                + " source VARCHAR(32) NOT NULL, acquired_at BIGINT NOT NULL, PRIMARY KEY (uuid, category))");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS emote_preferences (uuid CHAR(36) NOT NULL, emote VARCHAR(96) NOT NULL,"
                + " view_mode VARCHAR(16) NULL, loop_mode VARCHAR(16) NULL, cancel_on_move TINYINT NULL, PRIMARY KEY (uuid, emote))");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS camera_preferences (uuid CHAR(36) NOT NULL, zoom DOUBLE NOT NULL, PRIMARY KEY (uuid))");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS player_moments (uuid CHAR(36) NOT NULL, moment VARCHAR(16) NOT NULL,"
                + " enabled TINYINT NOT NULL, random_mode TINYINT NOT NULL, emotes VARCHAR(2048) NOT NULL, PRIMARY KEY (uuid, moment))");
            statement.executeUpdate("CREATE TABLE IF NOT EXISTS emote_wheel (uuid CHAR(36) NOT NULL, slot TINYINT NOT NULL,"
                + " emote VARCHAR(96) NOT NULL, PRIMARY KEY (uuid, slot))");
        } catch (SQLException e) {
            database.close();
            throw e;
        }
        return database;
    }

    private static @NotNull Database sqlite(@NotNull StorageConfig config, @NotNull Path dataFolder) {
        var options = new SQLiteConfig();
        options.setJournalMode(SQLiteConfig.JournalMode.WAL);
        options.setSynchronous(SQLiteConfig.SynchronousMode.NORMAL);
        options.setBusyTimeout(5000);
        var source = new SQLiteDataSource(options);
        source.setUrl("jdbc:sqlite:" + dataFolder.resolve(config.file()).toAbsolutePath());
        return new Database(StorageType.SQLITE, source, () -> { });
    }

    private static @NotNull Database remote(@NotNull StorageConfig config) {
        var pool = new RemoteSource(config);
        return new Database(config.type(), pool.source(), pool::close);
    }

    public @NotNull StorageType type() {
        return type;
    }

    public @NotNull Connection connection() throws SQLException {
        return source.getConnection();
    }

    public @NotNull String insertIgnore() {
        return type == StorageType.SQLITE ? "INSERT OR IGNORE" : "INSERT IGNORE";
    }

    @Override
    public void close() {
        closer.run();
    }
}
