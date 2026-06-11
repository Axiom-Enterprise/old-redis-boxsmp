package com.boxsmp.plugin.world;

import com.boxsmp.api.box.Box;

import java.util.Optional;
import java.util.UUID;

public final class WorldName {

    private static final String PREFIX = "box_";

    private WorldName() {
    }

    public static String of(Box box) {
        return of(box.id());
    }

    public static String of(UUID boxId) {
        return PREFIX + boxId.toString().replace("-", "");
    }

    public static boolean isBoxWorld(String worldName) {
        return worldName != null && worldName.startsWith(PREFIX) && worldName.length() == PREFIX.length() + 32;
    }

    public static Optional<UUID> boxId(String worldName) {
        if (!isBoxWorld(worldName)) {
            return Optional.empty();
        }
        String hex = worldName.substring(PREFIX.length());
        try {
            String dashed = hex.substring(0, 8) + "-" + hex.substring(8, 12) + "-"
                    + hex.substring(12, 16) + "-" + hex.substring(16, 20) + "-" + hex.substring(20, 32);
            return Optional.of(UUID.fromString(dashed));
        } catch (RuntimeException e) {
            return Optional.empty();
        }
    }
}
