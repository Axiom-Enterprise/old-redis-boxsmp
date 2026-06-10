package com.boxsmp.plugin.world;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.geometry.Region;
import com.boxsmp.plugin.config.PluginConfig;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.CompletableFuture;

/**
 * Resolves safe teleport locations inside a box. The box world is a normal
 * world (natural terrain, no generated floor), so this only ever reads blocks:
 * it loads chunks asynchronously and picks a solid surface spot that is clear
 * of lava and a configurable distance away from water, without blocking the
 * main thread.
 */
public final class TerrainService {

    private final Plugin plugin;
    private final PluginConfig config;

    public TerrainService(Plugin plugin, PluginConfig config) {
        this.plugin = plugin;
        this.config = config;
    }

    private World world() {
        World world = plugin.getServer().getWorld(config.boxWorld());
        if (world == null) {
            throw new IllegalStateException("Configured box-world not loaded: " + config.boxWorld());
        }
        return world;
    }

    /**
     * Asynchronously loads the box's centre chunk and resolves a safe surface
     * location. The returned future completes on the server main thread (Paper
     * guarantees this for getChunkAtAsync callbacks), so it is safe to teleport
     * from within {@code thenAccept}.
     */
    public CompletableFuture<Location> safeLocationAsync(Box box) {
        World world = world();
        int cx = box.centerX();
        int cz = box.centerZ();
        return world.getChunkAtAsync(cx >> 4, cz >> 4).thenApply(chunk -> findSafe(world, box));
    }

    private Location findSafe(World world, Box box) {
        Region region = box.region();
        int cx = box.centerX();
        int cz = box.centerZ();
        int maxRadius = Math.max(1, Math.min(region.sideX(), region.sideZ()) / 2);

        for (int radius = 0; radius <= maxRadius; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    // only the outer ring at this radius
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                        continue;
                    }
                    int x = cx + dx;
                    int z = cz + dz;
                    if (!region.contains(world.getName(), x, z)) {
                        continue;
                    }
                    Location safe = safeColumn(world, x, z);
                    if (safe != null) {
                        return safe;
                    }
                }
            }
        }
        // Nothing ideal found (e.g. box sits on a lake) — fall back to the centre surface.
        int y = world.getHighestBlockYAt(cx, cz) + 1;
        return new Location(world, cx + 0.5, y, cz + 0.5);
    }

    private Location safeColumn(World world, int x, int z) {
        Block ground = world.getHighestBlockAt(x, z);
        Material type = ground.getType();
        if (!type.isSolid() || type == Material.LAVA || type == Material.WATER) {
            return null;
        }
        if (!ground.getRelative(0, 1, 0).getType().isAir()
                || !ground.getRelative(0, 2, 0).getType().isAir()) {
            return null;
        }
        if (nearLiquid(world, x, ground.getY(), z, config.waterClearance())) {
            return null;
        }
        return new Location(world, x + 0.5, ground.getY() + 1, z + 0.5);
    }

    private boolean nearLiquid(World world, int x, int y, int z, int clearance) {
        for (int dx = -clearance; dx <= clearance; dx++) {
            for (int dz = -clearance; dz <= clearance; dz++) {
                for (int dy = -1; dy <= 1; dy++) {
                    Material m = world.getBlockAt(x + dx, y + dy, z + dz).getType();
                    if (m == Material.WATER || m == Material.LAVA) {
                        return true;
                    }
                }
            }
        }
        return false;
    }
}
