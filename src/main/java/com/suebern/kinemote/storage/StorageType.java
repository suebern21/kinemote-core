package com.suebern.kinemote.storage;

import org.jetbrains.annotations.Nullable;

import java.util.Locale;

public enum StorageType {
    SQLITE,
    MARIADB,
    MYSQL;

    public boolean remote() {
        return this != SQLITE;
    }

    public static @Nullable StorageType parse(@Nullable String name) {
        if (name == null) return null;
        try {
            return valueOf(name.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
