package com.boxsmp.plugin.world.slime;

import com.infernalsuite.asp.api.exceptions.UnknownWorldException;
import com.infernalsuite.asp.api.loaders.SlimeLoader;

import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

public final class SqliteSlimeLoader implements SlimeLoader {

    private static final String TABLE = "box_worlds";

    private final String jdbcUrl;

    public SqliteSlimeLoader(String filePath) throws IOException {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            throw new IOException("SQLite JDBC driver not present on the classpath.", e);
        }
        this.jdbcUrl = "jdbc:sqlite:" + filePath;
        initialize();
    }

    private void initialize() throws IOException {
        try (Connection connection = openConnection(); Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA journal_mode=WAL");
            statement.execute("CREATE TABLE IF NOT EXISTS " + TABLE
                    + " (name TEXT PRIMARY KEY, data BLOB NOT NULL, updated_at INTEGER NOT NULL)");
        } catch (SQLException e) {
            throw new IOException("Failed to initialise slime world table.", e);
        }
    }

    private Connection openConnection() throws SQLException {
        Connection connection = DriverManager.getConnection(jdbcUrl);
        try (Statement statement = connection.createStatement()) {
            statement.execute("PRAGMA busy_timeout=5000");
        }
        return connection;
    }

    @Override
    public byte[] readWorld(String worldName) throws UnknownWorldException, IOException {
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT data FROM " + TABLE + " WHERE name = ?")) {
            statement.setString(1, worldName);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    throw new UnknownWorldException(worldName);
                }
                return rs.getBytes(1);
            }
        } catch (SQLException e) {
            throw new IOException("Failed to read slime world '" + worldName + "'.", e);
        }
    }

    @Override
    public boolean worldExists(String worldName) throws IOException {
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT 1 FROM " + TABLE + " WHERE name = ?")) {
            statement.setString(1, worldName);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new IOException("Failed to check slime world '" + worldName + "'.", e);
        }
    }

    @Override
    public List<String> listWorlds() throws IOException {
        List<String> names = new ArrayList<>();
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement("SELECT name FROM " + TABLE);
             ResultSet rs = statement.executeQuery()) {
            while (rs.next()) {
                names.add(rs.getString(1));
            }
            return names;
        } catch (SQLException e) {
            throw new IOException("Failed to list slime worlds.", e);
        }
    }

    @Override
    public void saveWorld(String worldName, byte[] serializedWorld) throws IOException {
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement(
                     "INSERT INTO " + TABLE + " (name, data, updated_at) VALUES (?, ?, ?) "
                             + "ON CONFLICT(name) DO UPDATE SET data = excluded.data, updated_at = excluded.updated_at")) {
            statement.setString(1, worldName);
            statement.setBytes(2, serializedWorld);
            statement.setLong(3, System.currentTimeMillis());
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new IOException("Failed to save slime world '" + worldName + "'.", e);
        }
    }

    @Override
    public void deleteWorld(String worldName) throws UnknownWorldException, IOException {
        try (Connection connection = openConnection();
             PreparedStatement statement = connection.prepareStatement("DELETE FROM " + TABLE + " WHERE name = ?")) {
            statement.setString(1, worldName);
            if (statement.executeUpdate() == 0) {
                throw new UnknownWorldException(worldName);
            }
        } catch (SQLException e) {
            throw new IOException("Failed to delete slime world '" + worldName + "'.", e);
        }
    }
}
