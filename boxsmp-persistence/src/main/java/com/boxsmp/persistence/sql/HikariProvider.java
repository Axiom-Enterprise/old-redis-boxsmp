package com.boxsmp.persistence.sql;

import com.boxsmp.persistence.StorageSettings;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.io.File;
import java.nio.file.Path;

public final class HikariProvider {

    private HikariProvider() {
    }

    public static HikariDataSource create(SqlDialect dialect, StorageSettings settings) {
        ensureDriverLoaded(dialect);
        if (dialect.fileBased()) {
            ensureParentDirectory(settings.filePath());
        }

        HikariConfig config = new HikariConfig();
        config.setPoolName("BoxSMP-" + dialect.name());
        config.setDriverClassName(dialect.driverClass());
        config.setJdbcUrl(dialect.jdbcUrl(settings));

        if (!dialect.fileBased()) {
            config.setUsername(settings.username());
            config.setPassword(settings.password());
        }

        int max = dialect == SqlDialect.SQLITE ? 1 : Math.max(1, settings.poolSize());
        config.setMaximumPoolSize(max);
        config.setMinimumIdle(Math.min(max, 2));
        config.setConnectionTimeout(settings.connectionTimeoutMs());
        config.setMaxLifetime(1_800_000L);
        config.setKeepaliveTime(120_000L);

        settings.properties().forEach(config::addDataSourceProperty);

        if (dialect == SqlDialect.MYSQL || dialect == SqlDialect.MARIADB) {
            config.addDataSourceProperty("cachePrepStmts", "true");
            config.addDataSourceProperty("prepStmtCacheSize", "250");
            config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
            config.addDataSourceProperty("useServerPrepStmts", "true");
        }

        return new HikariDataSource(config);
    }

    private static void ensureDriverLoaded(SqlDialect dialect) {
        try {
            Class.forName(dialect.driverClass());
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("JDBC driver missing: " + dialect.driverClass(), e);
        }
    }

    private static void ensureParentDirectory(String filePath) {
        Path path = Path.of(filePath).toAbsolutePath();
        File parent = path.getParent() == null ? null : path.getParent().toFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IllegalStateException("Cannot create storage directory: " + parent);
        }
    }
}
