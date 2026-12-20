package com.suebern.kinemote.storage;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.jetbrains.annotations.NotNull;

import javax.sql.DataSource;

final class RemoteSource {
    private final HikariDataSource pool;

    RemoteSource(@NotNull StorageConfig config) {
        var hikari = new HikariConfig();
        hikari.setPoolName("Kinemote");
        hikari.setDriverClassName("org.mariadb.jdbc.Driver");
        hikari.setJdbcUrl("jdbc:mariadb://" + config.host() + ":" + config.port() + "/" + config.database());
        hikari.setUsername(config.user());
        hikari.setPassword(config.password());
        hikari.setMaximumPoolSize(config.poolSize());
        pool = new HikariDataSource(hikari);
    }

    @NotNull DataSource source() {
        return pool;
    }

    void close() {
        pool.close();
    }
}
