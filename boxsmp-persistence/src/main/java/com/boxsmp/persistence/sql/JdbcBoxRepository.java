package com.boxsmp.persistence.sql;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.box.BoxMember;
import com.boxsmp.api.box.BoxRole;
import com.boxsmp.api.geometry.BoxHome;
import com.boxsmp.api.repository.BoxRepository;
import com.boxsmp.api.repository.RepositoryException;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Types;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;

public final class JdbcBoxRepository implements BoxRepository {

    private final HikariDataSource dataSource;
    private final SqlDialect dialect;
    private final Executor executor;

    public JdbcBoxRepository(HikariDataSource dataSource, SqlDialect dialect, Executor executor) {
        this.dataSource = dataSource;
        this.dialect = dialect;
        this.executor = executor;
    }

    @Override
    public CompletableFuture<Void> initialize() {
        return runAsync(connection -> {
            try (var stmt = connection.createStatement()) {
                for (String ddl : SqlSchema.statements(dialect)) {
                    stmt.execute(ddl);
                }
            }
        });
    }

    @Override
    public CompletableFuture<Void> save(Box box) {
        return runAsync(connection -> {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                upsertBox(connection, box);
                replaceMembers(connection, box);
                replaceBans(connection, box);
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        });
    }

    @Override
    public CompletableFuture<Void> delete(UUID boxId) {
        return runAsync(connection -> {
            boolean previousAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                execUpdate(connection, "DELETE FROM boxsmp_bans WHERE box_id = ?", boxId.toString());
                execUpdate(connection, "DELETE FROM boxsmp_members WHERE box_id = ?", boxId.toString());
                execUpdate(connection, "DELETE FROM boxsmp_boxes WHERE id = ?", boxId.toString());
                connection.commit();
            } catch (SQLException e) {
                connection.rollback();
                throw e;
            } finally {
                connection.setAutoCommit(previousAutoCommit);
            }
        });
    }

    @Override
    public CompletableFuture<Void> saveConsumedCell(long cellKey) {
        // INSERT OR IGNORE semantics via a guarded insert: the PK rejects dupes,
        // so swallow the duplicate-key path by checking existence first.
        return runAsync(connection -> execUpdate(connection,
                "INSERT INTO boxsmp_consumed_cells (cell_key) "
                        + "SELECT ? WHERE NOT EXISTS (SELECT 1 FROM boxsmp_consumed_cells WHERE cell_key = ?)",
                ps -> {
                    ps.setLong(1, cellKey);
                    ps.setLong(2, cellKey);
                }));
    }

    @Override
    public CompletableFuture<Set<Long>> findConsumedCells() {
        return supplyAsync(connection -> {
            Set<Long> cells = new HashSet<>();
            try (var ps = connection.prepareStatement("SELECT cell_key FROM boxsmp_consumed_cells");
                 var rs = ps.executeQuery()) {
                while (rs.next()) {
                    cells.add(rs.getLong("cell_key"));
                }
            }
            return cells;
        });
    }

    @Override
    public CompletableFuture<Optional<Box>> findById(UUID boxId) {
        return supplyAsync(connection -> loadSingle(connection,
                "SELECT * FROM boxsmp_boxes WHERE id = ?", boxId.toString()));
    }

    @Override
    public CompletableFuture<Optional<Box>> findByOwner(UUID ownerId) {
        return supplyAsync(connection -> loadSingle(connection,
                "SELECT * FROM boxsmp_boxes WHERE owner = ?", ownerId.toString()));
    }

    @Override
    public CompletableFuture<Optional<Box>> findByMember(UUID playerId) {
        return supplyAsync(connection -> loadSingle(connection,
                "SELECT b.* FROM boxsmp_boxes b JOIN boxsmp_members m ON b.id = m.box_id "
                        + "WHERE m.player_id = ?", playerId.toString()));
    }

    @Override
    public CompletableFuture<List<Box>> findAll() {
        return supplyAsync(connection -> loadMany(connection, "SELECT * FROM boxsmp_boxes"));
    }

    @Override
    public CompletableFuture<List<Box>> topByLevel(int limit) {
        return supplyAsync(connection -> loadMany(connection,
                "SELECT * FROM boxsmp_boxes ORDER BY level DESC, created_at ASC LIMIT " + Math.max(1, limit)));
    }

    @Override
    public CompletableFuture<Long> count() {
        return supplyAsync(connection -> {
            try (var stmt = connection.prepareStatement("SELECT COUNT(*) FROM boxsmp_boxes");
                 var rs = stmt.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0L;
            }
        });
    }

    @Override
    public void close() {
        if (!dataSource.isClosed()) {
            dataSource.close();
        }
    }

    private void upsertBox(Connection connection, Box box) throws SQLException {
        int updated = execUpdate(connection,
                "UPDATE boxsmp_boxes SET name=?, owner=?, level=?, world=?, grid_x=?, grid_z=?, "
                        + "center_x=?, center_z=?, home_world=?, home_x=?, home_y=?, home_z=?, "
                        + "home_yaw=?, home_pitch=? WHERE id=?",
                ps -> {
                    ps.setString(1, box.name());
                    ps.setString(2, box.owner().toString());
                    ps.setInt(3, box.level());
                    ps.setString(4, box.world());
                    ps.setInt(5, box.gridX());
                    ps.setInt(6, box.gridZ());
                    ps.setInt(7, box.centerX());
                    ps.setInt(8, box.centerZ());
                    bindHome(ps, box, 9);
                    ps.setString(15, box.id().toString());
                });
        if (updated == 0) {
            execUpdate(connection,
                    "INSERT INTO boxsmp_boxes (id, name, owner, level, world, grid_x, grid_z, "
                            + "center_x, center_z, created_at, home_world, home_x, home_y, home_z, "
                            + "home_yaw, home_pitch) VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    ps -> {
                        ps.setString(1, box.id().toString());
                        ps.setString(2, box.name());
                        ps.setString(3, box.owner().toString());
                        ps.setInt(4, box.level());
                        ps.setString(5, box.world());
                        ps.setInt(6, box.gridX());
                        ps.setInt(7, box.gridZ());
                        ps.setInt(8, box.centerX());
                        ps.setInt(9, box.centerZ());
                        ps.setLong(10, box.createdAt().toEpochMilli());
                        bindHome(ps, box, 11);
                    });
        }
    }

    private void bindHome(PreparedStatement ps, Box box, int offset) throws SQLException {
        BoxHome home = box.home().orElse(null);
        if (home == null) {
            ps.setNull(offset, Types.VARCHAR);
            ps.setNull(offset + 1, Types.DOUBLE);
            ps.setNull(offset + 2, Types.DOUBLE);
            ps.setNull(offset + 3, Types.DOUBLE);
            ps.setNull(offset + 4, Types.REAL);
            ps.setNull(offset + 5, Types.REAL);
        } else {
            ps.setString(offset, home.world());
            ps.setDouble(offset + 1, home.x());
            ps.setDouble(offset + 2, home.y());
            ps.setDouble(offset + 3, home.z());
            ps.setFloat(offset + 4, home.yaw());
            ps.setFloat(offset + 5, home.pitch());
        }
    }

    private void replaceMembers(Connection connection, Box box) throws SQLException {
        execUpdate(connection, "DELETE FROM boxsmp_members WHERE box_id = ?", box.id().toString());
        try (var ps = connection.prepareStatement(
                "INSERT INTO boxsmp_members (box_id, player_id, role, joined_at) VALUES (?,?,?,?)")) {
            for (BoxMember member : box.members()) {
                ps.setString(1, box.id().toString());
                ps.setString(2, member.playerId().toString());
                ps.setString(3, member.role().name());
                ps.setLong(4, member.joinedAt().toEpochMilli());
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private void replaceBans(Connection connection, Box box) throws SQLException {
        execUpdate(connection, "DELETE FROM boxsmp_bans WHERE box_id = ?", box.id().toString());
        try (var ps = connection.prepareStatement(
                "INSERT INTO boxsmp_bans (box_id, player_id, banned_at) VALUES (?,?,?)")) {
            long now = Instant.now().toEpochMilli();
            for (UUID banned : box.bans()) {
                ps.setString(1, box.id().toString());
                ps.setString(2, banned.toString());
                ps.setLong(3, now);
                ps.addBatch();
            }
            ps.executeBatch();
        }
    }

    private Optional<Box> loadSingle(Connection connection, String sql, String param) throws SQLException {
        Box box;
        try (var ps = connection.prepareStatement(sql)) {
            ps.setString(1, param);
            try (var rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                box = mapBox(rs);
            }
        }
        loadMembers(connection, box);
        loadBans(connection, box);
        return Optional.of(box);
    }

    private List<Box> loadMany(Connection connection, String sql) throws SQLException {
        Map<UUID, Box> boxes = new HashMap<>();
        List<Box> ordered = new ArrayList<>();
        try (var ps = connection.prepareStatement(sql);
             var rs = ps.executeQuery()) {
            while (rs.next()) {
                Box box = mapBox(rs);
                boxes.put(box.id(), box);
                ordered.add(box);
            }
        }
        if (boxes.isEmpty()) {
            return ordered;
        }

        try (var ps = connection.prepareStatement("SELECT * FROM boxsmp_members");
             var rs = ps.executeQuery()) {
            while (rs.next()) {
                Box box = boxes.get(UUID.fromString(rs.getString("box_id")));
                if (box != null) {
                    box.putMember(mapMember(rs));
                }
            }
        }
        try (var ps = connection.prepareStatement("SELECT * FROM boxsmp_bans");
             var rs = ps.executeQuery()) {
            while (rs.next()) {
                Box box = boxes.get(UUID.fromString(rs.getString("box_id")));
                if (box != null) {
                    box.ban(UUID.fromString(rs.getString("player_id")));
                }
            }
        }
        return ordered;
    }

    private void loadMembers(Connection connection, Box box) throws SQLException {
        try (var ps = connection.prepareStatement("SELECT * FROM boxsmp_members WHERE box_id = ?")) {
            ps.setString(1, box.id().toString());
            try (var rs = ps.executeQuery()) {
                while (rs.next()) {
                    box.putMember(mapMember(rs));
                }
            }
        }
    }

    private void loadBans(Connection connection, Box box) throws SQLException {
        try (var ps = connection.prepareStatement("SELECT player_id FROM boxsmp_bans WHERE box_id = ?")) {
            ps.setString(1, box.id().toString());
            try (var rs = ps.executeQuery()) {
                while (rs.next()) {
                    box.ban(UUID.fromString(rs.getString("player_id")));
                }
            }
        }
    }

    private Box mapBox(ResultSet rs) throws SQLException {
        Box box = new Box(
                UUID.fromString(rs.getString("id")),
                rs.getString("name"),
                UUID.fromString(rs.getString("owner")),
                rs.getInt("level"),
                rs.getString("world"),
                rs.getInt("grid_x"),
                rs.getInt("grid_z"),
                rs.getInt("center_x"),
                rs.getInt("center_z"),
                Instant.ofEpochMilli(rs.getLong("created_at"))
        );
        String homeWorld = rs.getString("home_world");
        if (homeWorld != null) {
            box.home(new BoxHome(homeWorld,
                    rs.getDouble("home_x"), rs.getDouble("home_y"), rs.getDouble("home_z"),
                    rs.getFloat("home_yaw"), rs.getFloat("home_pitch")));
        }
        return box;
    }

    private BoxMember mapMember(ResultSet rs) throws SQLException {
        return new BoxMember(
                UUID.fromString(rs.getString("player_id")),
                BoxRole.valueOf(rs.getString("role")),
                Instant.ofEpochMilli(rs.getLong("joined_at")));
    }

    @FunctionalInterface
    private interface ConnectionWork<T> {
        T apply(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    private interface ConnectionTask {
        void apply(Connection connection) throws SQLException;
    }

    @FunctionalInterface
    private interface StatementBinder {
        void bind(PreparedStatement ps) throws SQLException;
    }

    private <T> CompletableFuture<T> supplyAsync(ConnectionWork<T> work) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection()) {
                return work.apply(connection);
            } catch (SQLException e) {
                throw new RepositoryException("Storage query failed", e);
            }
        }, executor);
    }

    private CompletableFuture<Void> runAsync(ConnectionTask task) {
        return CompletableFuture.runAsync(() -> {
            try (Connection connection = dataSource.getConnection()) {
                task.apply(connection);
            } catch (SQLException e) {
                throw new RepositoryException("Storage update failed", e);
            }
        }, executor);
    }

    private int execUpdate(Connection connection, String sql, String singleParam) throws SQLException {
        return execUpdate(connection, sql, ps -> ps.setString(1, singleParam));
    }

    private int execUpdate(Connection connection, String sql, StatementBinder binder) throws SQLException {
        try (var ps = connection.prepareStatement(sql)) {
            binder.bind(ps);
            return ps.executeUpdate();
        }
    }
}
