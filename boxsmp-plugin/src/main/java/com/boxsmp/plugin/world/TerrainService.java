package com.boxsmp.plugin.world;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.box.BoxDimensions;
import com.boxsmp.api.geometry.Region;
import com.boxsmp.plugin.box.BoxAllocator;
import com.boxsmp.plugin.box.GridSpace;
import com.boxsmp.plugin.config.PluginConfig;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * Picks safe sites and teleport spots inside the (normal-terrain) box world.
 * Everything reads or lightly edits blocks only — no skyblock-style floor is
 * generated. Chunks are loaded asynchronously so the main thread never blocks.
 */
public final class TerrainService {

    /** A chosen box location plus the surface spot the owner should spawn on. */
    public record Site(int gridX, int gridZ, int centerX, int centerZ, Location spawn) {
    }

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
     * Searches outward for a box cell whose starting chunk is on dry, sky-lit
     * land (no water, not in a cave), loading each candidate chunk async.
     */
    public CompletableFuture<Site> findSite(BoxAllocator allocator, Set<Long> occupied) {
        Set<Long> tried = new HashSet<>(occupied);
        return attempt(allocator, tried, config.siteMaxAttempts());
    }

    private CompletableFuture<Site> attempt(BoxAllocator allocator, Set<Long> tried, int remaining) {
        BoxAllocator.Allocation cell = allocator.allocate(tried);
        tried.add(GridSpace.key(cell.gridX(), cell.gridZ()));
        World world = world();
        return world.getChunkAtAsync(cell.centerX() >> 4, cell.centerZ() >> 4).thenCompose(chunk -> {
            Location spawn = evaluate(world, cell.centerX(), cell.centerZ());
            if (spawn != null || remaining <= 1) {
                Location chosen = spawn != null ? spawn : surfaceCenter(world, cell.centerX(), cell.centerZ());
                return CompletableFuture.completedFuture(
                        new Site(cell.gridX(), cell.gridZ(), cell.centerX(), cell.centerZ(), chosen));
            }
            return attempt(allocator, tried, remaining - 1);
        });
    }

    /** Returns a safe spawn for the cell, or null if the area is unsuitable. */
    private Location evaluate(World world, int centerX, int centerZ) {
        if (!chunkIsDry(world, centerX, centerZ)) {
            return null;
        }
        Region region = Region.square(world.getName(), centerX, centerZ, BoxDimensions.sideForLevel(1));
        return regionSpawn(world, region, centerX, centerZ);
    }

    /** No water/lava anywhere on the surface of the cell's 16x16 chunk. */
    private boolean chunkIsDry(World world, int centerX, int centerZ) {
        int baseX = (centerX >> 4) << 4;
        int baseZ = (centerZ >> 4) << 4;
        for (int x = baseX; x < baseX + 16; x++) {
            for (int z = baseZ; z < baseZ + 16; z++) {
                Material top = world.getHighestBlockAt(x, z).getType();
                if (top == Material.WATER || top == Material.LAVA) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Teleport spot for an existing box. The owner always lands on the top block
     * of the 4x4, away from water; falls back to the centre surface.
     */
    public CompletableFuture<Location> safeLocationAsync(Box box) {
        World world = world();
        int cx = box.centerX();
        int cz = box.centerZ();
        return world.getChunkAtAsync(cx >> 4, cz >> 4).thenApply(chunk -> {
            Location safe = regionSpawn(world, box.region(), cx, cz);
            return safe != null ? safe : surfaceCenter(world, cx, cz);
        });
    }

    private Location regionSpawn(World world, Region region, int centerX, int centerZ) {
        int maxRadius = Math.max(1, Math.min(region.sideX(), region.sideZ()) / 2);
        for (int radius = 0; radius <= maxRadius; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) {
                        continue;
                    }
                    int x = centerX + dx;
                    int z = centerZ + dz;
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
        return null;
    }

    private Location safeColumn(World world, int x, int z) {
        Block ground = world.getHighestBlockAt(x, z);
        Material type = ground.getType();
        if (!type.isSolid() || type == Material.LAVA || type == Material.WATER) {
            return null;
        }
        Block feet = ground.getRelative(0, 1, 0);
        if (!feet.getType().isAir() || !ground.getRelative(0, 2, 0).getType().isAir()) {
            return null;
        }
        // Open sky above the feet => not inside a cave or under an overhang.
        if (feet.getLightFromSky() < 15) {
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

    private Location surfaceCenter(World world, int centerX, int centerZ) {
        int y = world.getHighestBlockYAt(centerX, centerZ) + 1;
        return new Location(world, centerX + 0.5, y, centerZ + 0.5);
    }

    /**
     * Places the starter content inside the 4x4: a chest (with configurable
     * items) directly in front of the owner, and optionally a grown tree.
     */
    public void placeStarter(Box box, Location spawn) {
        World world = world();
        Region region = box.region();

        if (config.starterChestEnabled()) {
            placeChest(world, region, spawn);
        }
        if (config.starterTreeEnabled()) {
            placeTree(world, region, spawn);
        }
    }

    private void placeChest(World world, Region region, Location spawn) {
        int chestX = spawn.getBlockX();
        int chestZ = spawn.getBlockZ() + 1; // spawn faces +Z (yaw 0) => directly in front
        if (chestZ > region.maxZ()) {
            chestZ = spawn.getBlockZ() - 1;
        }
        if (chestZ < region.minZ() || chestZ > region.maxZ()) {
            chestZ = spawn.getBlockZ();
        }
        Block ground = world.getHighestBlockAt(chestX, chestZ);
        Block chestBlock = ground.getRelative(0, 1, 0);
        chestBlock.setType(Material.CHEST, false);
        if (chestBlock.getState() instanceof Chest chest) {
            List<ItemStack> items = config.starterChestItems();
            chest.getBlockInventory().addItem(items.toArray(new ItemStack[0]));
            chest.update(true, false);
        }
    }

    private void placeTree(World world, Region region, Location spawn) {
        int treeX = region.minX();
        int treeZ = region.minZ();
        if (treeX == spawn.getBlockX() && treeZ == spawn.getBlockZ()) {
            treeX = region.maxX();
            treeZ = region.maxZ();
        }
        Block ground = world.getHighestBlockAt(treeX, treeZ);
        world.generateTree(ground.getRelative(0, 1, 0).getLocation(), config.starterTreeType());
    }
}
