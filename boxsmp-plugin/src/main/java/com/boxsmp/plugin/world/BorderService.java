package com.boxsmp.plugin.world;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.geometry.Region;
import org.bukkit.World;
import org.bukkit.WorldBorder;

public final class BorderService {

    public void apply(World world, Box box) {
        if (world == null) {
            return;
        }
        Region region = box.region();
        double centerX = (region.minX() + region.maxX() + 1) / 2.0;
        double centerZ = (region.minZ() + region.maxZ() + 1) / 2.0;
        double size = Math.max(region.sideX(), region.sideZ());

        WorldBorder border = world.getWorldBorder();
        border.setCenter(centerX, centerZ);
        border.setSize(size);
        border.setWarningDistance(0);
        border.setWarningTime(0);
    }
}
