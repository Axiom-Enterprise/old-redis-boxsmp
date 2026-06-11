package com.boxsmp.plugin.world;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.geometry.Region;
import org.bukkit.Bukkit;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;

public final class BorderService {

    public void show(Player player, Box box) {
        Region region = box.region();
        // The region is corner-anchored, so derive the border centre and size
        // straight from it; otherwise the border drifts one block off the floor.
        double centerX = (region.minX() + region.maxX() + 1) / 2.0;
        double centerZ = (region.minZ() + region.maxZ() + 1) / 2.0;
        double size = Math.max(region.sideX(), region.sideZ());

        WorldBorder border = Bukkit.createWorldBorder();
        border.setCenter(centerX, centerZ);
        border.setSize(size);
        border.setWarningDistance(0);
        border.setWarningTime(0);
        player.setWorldBorder(border);
    }

    public void clear(Player player) {
        player.setWorldBorder(null);
    }
}
