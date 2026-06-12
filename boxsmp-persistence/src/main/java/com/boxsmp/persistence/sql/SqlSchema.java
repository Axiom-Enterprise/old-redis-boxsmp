package com.boxsmp.persistence.sql;

final class SqlSchema {

    private SqlSchema() {
    }

    static String[] statements(SqlDialect dialect) {
        String dbl = dialect.doubleType();
        return new String[]{
                """
                CREATE TABLE IF NOT EXISTS boxsmp_boxes (
                    id          VARCHAR(36) NOT NULL,
                    name        VARCHAR(64) NOT NULL,
                    owner       VARCHAR(36) NOT NULL,
                    level       INTEGER NOT NULL,
                    world       VARCHAR(64) NOT NULL,
                    grid_x      INTEGER NOT NULL,
                    grid_z      INTEGER NOT NULL,
                    center_x    INTEGER NOT NULL,
                    center_z    INTEGER NOT NULL,
                    created_at  BIGINT NOT NULL,
                    home_world  VARCHAR(64),
                    home_x      %1$s,
                    home_y      %1$s,
                    home_z      %1$s,
                    home_yaw    REAL,
                    home_pitch  REAL,
                    PRIMARY KEY (id)
                )
                """.formatted(dbl),
                "CREATE UNIQUE INDEX IF NOT EXISTS idx_boxes_owner ON boxsmp_boxes (owner)",
                "CREATE INDEX IF NOT EXISTS idx_boxes_level ON boxsmp_boxes (level)",
                """
                CREATE TABLE IF NOT EXISTS boxsmp_members (
                    box_id      VARCHAR(36) NOT NULL,
                    player_id   VARCHAR(36) NOT NULL,
                    role        VARCHAR(16) NOT NULL,
                    joined_at   BIGINT NOT NULL,
                    PRIMARY KEY (box_id, player_id)
                )
                """,
                "CREATE UNIQUE INDEX IF NOT EXISTS idx_members_player ON boxsmp_members (player_id)",
                """
                CREATE TABLE IF NOT EXISTS boxsmp_bans (
                    box_id      VARCHAR(36) NOT NULL,
                    player_id   VARCHAR(36) NOT NULL,
                    banned_at   BIGINT NOT NULL,
                    PRIMARY KEY (box_id, player_id)
                )
                """,
                """
                CREATE TABLE IF NOT EXISTS boxsmp_consumed_cells (
                    cell_key    BIGINT NOT NULL,
                    PRIMARY KEY (cell_key)
                )
                """
        };
    }
}
