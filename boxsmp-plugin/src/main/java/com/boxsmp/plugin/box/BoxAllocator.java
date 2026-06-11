package com.boxsmp.plugin.box;

import com.boxsmp.api.box.BoxDimensions;
import com.boxsmp.api.geometry.Region;
import com.boxsmp.plugin.config.PluginConfig;

import java.util.Set;

public final class BoxAllocator {

    private final GridSpace grid;
    private final Region spawnRegion;
    private final int safeDistance;
    private final String world;

    public BoxAllocator(PluginConfig config) {

        int originX = config.spawnRegion().maxX() + config.spawnSafeDistance() + config.gridSpacing();
        int originZ = config.spawnRegion().maxZ() + config.spawnSafeDistance() + config.gridSpacing();
        this.grid = new GridSpace(originX, originZ, config.gridSpacing());
        this.spawnRegion = config.spawnRegion();
        this.safeDistance = config.spawnSafeDistance();
        this.world = config.boxWorld();
    }

    public GridSpace grid() {
        return grid;
    }

    public record Allocation(int gridX, int gridZ, int centerX, int centerZ) {
    }

    public Allocation allocate(Set<Long> occupied) {
        int x = 0;
        int z = 0;
        int dx = 0;
        int dz = -1;

        int max = 4_000_000;
        for (int i = 0; i < max; i++) {
            if (isCandidate(x, z, occupied)) {
                return new Allocation(x, z, grid.centerX(x), grid.centerZ(z));
            }

            if (x == z || (x < 0 && x == -z) || (x > 0 && x == 1 - z)) {
                int t = dx;
                dx = -dz;
                dz = t;
            }
            x += dx;
            z += dz;
        }
        throw new IllegalStateException("No free box cell could be allocated");
    }

    private boolean isCandidate(int gridX, int gridZ, Set<Long> occupied) {
        if (occupied.contains(GridSpace.key(gridX, gridZ))) {
            return false;
        }
        int side = BoxDimensions.sideForLevel(BoxDimensions.MAX_LEVEL);
        Region maxRegion = Region.square(world, grid.centerX(gridX), grid.centerZ(gridZ), side);
        return rectGap(maxRegion, spawnRegion) >= safeDistance;
    }

    private int rectGap(Region a, Region b) {
        if (!a.world().equals(b.world())) {
            return Integer.MAX_VALUE;
        }
        int dx = Math.max(Math.max(b.minX() - a.maxX(), a.minX() - b.maxX()), 0);
        int dz = Math.max(Math.max(b.minZ() - a.maxZ(), a.minZ() - b.maxZ()), 0);
        return Math.max(dx, dz);
    }
}
