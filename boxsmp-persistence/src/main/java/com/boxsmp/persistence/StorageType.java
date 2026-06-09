package com.boxsmp.persistence;

import java.util.Locale;

public enum StorageType {
    SQLITE(true),
    H2(true),
    MYSQL(true),
    MARIADB(true),
    POSTGRESQL(true),
    MONGODB(false);

    private final boolean sql;

    StorageType(boolean sql) {
        this.sql = sql;
    }

    public boolean isSql() {
        return sql;
    }

    public static StorageType from(String raw) {
        String value = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        return switch (value) {
            case "SQLITE", "SQLITE3" -> SQLITE;
            case "H2" -> H2;
            case "MYSQL" -> MYSQL;
            case "MARIADB", "MARIA" -> MARIADB;
            case "POSTGRESQL", "POSTGRES", "PSQL", "PGSQL" -> POSTGRESQL;
            case "MONGODB", "MONGO" -> MONGODB;
            default -> SQLITE;
        };
    }
}
