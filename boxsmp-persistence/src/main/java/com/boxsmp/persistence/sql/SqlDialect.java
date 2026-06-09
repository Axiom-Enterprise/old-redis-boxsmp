package com.boxsmp.persistence.sql;

import com.boxsmp.persistence.StorageSettings;
import com.boxsmp.persistence.StorageType;

public enum SqlDialect {

    SQLITE("org.sqlite.JDBC", "DOUBLE") {
        @Override
        public String jdbcUrl(StorageSettings s) {
            return "jdbc:sqlite:" + s.filePath();
        }
    },
    H2("org.h2.Driver", "DOUBLE") {
        @Override
        public String jdbcUrl(StorageSettings s) {
            return "jdbc:h2:file:" + s.filePath() + ";MODE=MySQL;AUTO_SERVER=TRUE;DB_CLOSE_DELAY=-1";
        }
    },
    MYSQL("com.mysql.cj.jdbc.Driver", "DOUBLE") {
        @Override
        public String jdbcUrl(StorageSettings s) {
            return "jdbc:mysql://" + s.host() + ":" + s.port() + "/" + s.database();
        }
    },
    MARIADB("org.mariadb.jdbc.Driver", "DOUBLE") {
        @Override
        public String jdbcUrl(StorageSettings s) {
            return "jdbc:mariadb://" + s.host() + ":" + s.port() + "/" + s.database();
        }
    },
    POSTGRESQL("org.postgresql.Driver", "DOUBLE PRECISION") {
        @Override
        public String jdbcUrl(StorageSettings s) {
            return "jdbc:postgresql://" + s.host() + ":" + s.port() + "/" + s.database();
        }
    };

    private final String driverClass;
    private final String doubleType;

    SqlDialect(String driverClass, String doubleType) {
        this.driverClass = driverClass;
        this.doubleType = doubleType;
    }

    public String driverClass() {
        return driverClass;
    }

    public String doubleType() {
        return doubleType;
    }

    public boolean fileBased() {
        return this == SQLITE || this == H2;
    }

    public abstract String jdbcUrl(StorageSettings settings);

    public static SqlDialect from(StorageType type) {
        return switch (type) {
            case SQLITE -> SQLITE;
            case H2 -> H2;
            case MYSQL -> MYSQL;
            case MARIADB -> MARIADB;
            case POSTGRESQL -> POSTGRESQL;
            default -> throw new IllegalArgumentException("Not a SQL storage type: " + type);
        };
    }
}
