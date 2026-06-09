package com.boxsmp.persistence;

import java.util.HashMap;
import java.util.Map;

public final class StorageSettings {

    private final StorageType type;
    private final String host;
    private final int port;
    private final String database;
    private final String username;
    private final String password;
    private final String filePath;
    private final int poolSize;
    private final long connectionTimeoutMs;
    private final Map<String, String> properties;
    private final String mongoUri;
    private final String mongoCollection;

    private StorageSettings(Builder b) {
        this.type = b.type;
        this.host = b.host;
        this.port = b.port;
        this.database = b.database;
        this.username = b.username;
        this.password = b.password;
        this.filePath = b.filePath;
        this.poolSize = b.poolSize;
        this.connectionTimeoutMs = b.connectionTimeoutMs;
        this.properties = Map.copyOf(b.properties);
        this.mongoUri = b.mongoUri;
        this.mongoCollection = b.mongoCollection;
    }

    public StorageType type() {
        return type;
    }

    public String host() {
        return host;
    }

    public int port() {
        return port;
    }

    public String database() {
        return database;
    }

    public String username() {
        return username;
    }

    public String password() {
        return password;
    }

    public String filePath() {
        return filePath;
    }

    public int poolSize() {
        return poolSize;
    }

    public long connectionTimeoutMs() {
        return connectionTimeoutMs;
    }

    public Map<String, String> properties() {
        return properties;
    }

    public String mongoUri() {
        return mongoUri;
    }

    public String mongoCollection() {
        return mongoCollection;
    }

    public static Builder builder(StorageType type) {
        return new Builder(type);
    }

    public static final class Builder {
        private final StorageType type;
        private String host = "127.0.0.1";
        private int port = 3306;
        private String database = "boxsmp";
        private String username = "root";
        private String password = "";
        private String filePath = "plugins/BoxSMP/boxsmp.db";
        private int poolSize = 10;
        private long connectionTimeoutMs = 10_000L;
        private final Map<String, String> properties = new HashMap<>();
        private String mongoUri = "mongodb://127.0.0.1:27017";
        private String mongoCollection = "boxes";

        private Builder(StorageType type) {
            this.type = type;
        }

        public Builder host(String host) {
            this.host = host;
            return this;
        }

        public Builder port(int port) {
            this.port = port;
            return this;
        }

        public Builder database(String database) {
            this.database = database;
            return this;
        }

        public Builder username(String username) {
            this.username = username;
            return this;
        }

        public Builder password(String password) {
            this.password = password;
            return this;
        }

        public Builder filePath(String filePath) {
            this.filePath = filePath;
            return this;
        }

        public Builder poolSize(int poolSize) {
            this.poolSize = poolSize;
            return this;
        }

        public Builder connectionTimeoutMs(long connectionTimeoutMs) {
            this.connectionTimeoutMs = connectionTimeoutMs;
            return this;
        }

        public Builder property(String key, String value) {
            this.properties.put(key, value);
            return this;
        }

        public Builder mongoUri(String mongoUri) {
            this.mongoUri = mongoUri;
            return this;
        }

        public Builder mongoCollection(String mongoCollection) {
            this.mongoCollection = mongoCollection;
            return this;
        }

        public StorageSettings build() {
            return new StorageSettings(this);
        }
    }
}
