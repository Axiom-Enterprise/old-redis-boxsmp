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

    /**
     * Claim on a grid cell, used to stop two overlapping creations (whose async
     * site searches interleave on the main thread) from settling on the same cell
     * and producing two boxes stacked on the same patch of ground.
     */
    public interface CellReservation {
        /** Reserve a free cell; returns false if already occupied or reserved. */
        boolean reserve(long cellKey);

        /** Release a cell reserved earlier (rejected site, or failure). */
        void release(long cellKey);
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
    public CompletableFuture<Site> findSite(BoxAllocator allocator, Set<Long> occupied, CellReservation reservation) {
        Set<Long> tried = new HashSet<>(occupied);
        return attempt(allocator, tried, reservation, config.siteMaxAttempts());
    }

    private CompletableFuture<Site> attempt(BoxAllocator allocator, Set<Long> tried,
                                            CellReservation reservation, int remaining) {
        BoxAllocator.Allocation cell = allocator.allocate(tried);
        long key = GridSpace.key(cell.gridX(), cell.gridZ());
        tried.add(key);
        // Claim the cell synchronously, before the async chunk load, so a second
        // creation running in between can never pick the same cell.
        if (!reservation.reserve(key)) {
            return attempt(allocator, tried, reservation, remaining);
        }
        World world = world();
        // evaluate() scans the level-1 square and probes ±waterClearance around each
        // candidate column; near a chunk edge those reads spill into neighbour chunks.
        // Load the whole scan span (region + clearance) so none force-load on the main
        // thread, instead of only the centre chunk.
        int clearance = config.waterClearance() + 1;
        Region scan = Region.square(world.getName(), cell.centerX(), cell.centerZ(),
                BoxDimensions.sideForLevel(1));
        Region scanSpan = new Region(scan.world(), scan.minX() - clearance, scan.minZ() - clearance,
                scan.maxX() + clearance, scan.maxZ() + clearance);
        CompletableFuture<Site> result = loadRegionChunks(world, scanSpan)
                .thenCompose(loaded -> {
                    Location spawn = evaluate(world, cell.centerX(), cell.centerZ());
                    if (spawn != null || remaining <= 1) {
                        Location chosen = spawn != null ? spawn : surfaceCenter(world, cell.centerX(), cell.centerZ());
                        return CompletableFuture.completedFuture(
                                new Site(cell.gridX(), cell.gridZ(), cell.centerX(), cell.centerZ(), chosen));
                    }
                    reservation.release(key); // unsuitable (wet/cave) — free it for others
                    return attempt(allocator, tried, reservation, remaining - 1);
                });
        // Never leak a reservation if the chunk load itself fails.
        result.whenComplete((site, error) -> {
            if (error != null) {
                reservation.release(key);
            }
        });
        return result;
    }

    /** Returns a safe spawn for the cell, or null if the area is unsuitable. */
    private Location evaluate(World world, int centerX, int centerZ) {
        if (!chunkIsDry(world, centerX, centerZ)) {
            return null;
        }
        Region region = Region.square(world.getName(), centerX, centerZ, BoxDimensions.sideForLevel(1));
        return regionSpawn(world, region, centerX, centerZ);
    }

    /** Sampling stride for the dryness scan: every Nth column on each axis. */
    private static final int DRY_SAMPLE_STEP = 2;

    /**
     * No water/lava on the surface of the cell's 16x16 chunk. Samples every
     * {@link #DRY_SAMPLE_STEP}th column (8x8 = 64 probes instead of 256) — enough
     * to catch any pond/lake while doing a quarter of the per-column height lookups.
     * The sample grid is offset by one so it never sits flush against the chunk
     * edge, and the four corners are always probed so a wet corner can't slip past.
     */
    private boolean chunkIsDry(World world, int centerX, int centerZ) {
        int baseX = (centerX >> 4) << 4;
        int baseZ = (centerZ >> 4) << 4;
        for (int dx = 1; dx < 16; dx += DRY_SAMPLE_STEP) {
            for (int dz = 1; dz < 16; dz += DRY_SAMPLE_STEP) {
                if (isWet(world, baseX + dx, baseZ + dz)) {
                    return false;
                }
            }
        }
        // Edges/corners fall outside the offset sample grid; probe them explicitly.
        for (int d = 0; d < 16; d += DRY_SAMPLE_STEP) {
            if (isWet(world, baseX + d, baseZ) || isWet(world, baseX + d, baseZ + 15)
                    || isWet(world, baseX, baseZ + d) || isWet(world, baseX + 15, baseZ + d)) {
                return false;
            }
        }
        return true;
    }

    private boolean isWet(World world, int x, int z) {
        Material top = world.getHighestBlockAt(x, z).getType();
        return top == Material.WATER || top == Material.LAVA;
    }

    /**
     * Teleport spot for an existing box. The owner always lands on the top block
     * of the 4x4, away from water; falls back to the centre surface.
     */
    public CompletableFuture<Location> safeLocationAsync(Box box) {
        World world = world();
        int cx = box.centerX();
        int cz = box.centerZ();
        Region region = box.region();
        // regionSpawn() scans getHighestBlockAt/getBlockAt outward across the whole
        // claim (up to ~202x202 = 13x13 chunks). Loading only the centre chunk left
        // every other column to be force-loaded synchronously on the main thread the
        // moment the search expanded past it — that is the teleport ping spike.
        // Pre-load every chunk the region spans so all reads hit resident chunks.
        return loadRegionChunks(world, region).thenApply(v -> {
            Location safe = regionSpawn(world, region, cx, cz);
            return safe != null ? safe : surfaceCenter(world, cx, cz);
        });
    }

    /**
     * Loads every chunk a region spans through Paper's async chunk system, so the
     * synchronous block/height reads that follow never force-load on the main
     * thread. Already-resident chunks complete instantly (the common case when
     * this follows {@code /box go}, which pre-loads the same span).
     */
    private CompletableFuture<Void> loadRegionChunks(World world, Region region) {
        int minCX = region.minX() >> 4;
        int minCZ = region.minZ() >> 4;
        int maxCX = region.maxX() >> 4;
        int maxCZ = region.maxZ() >> 4;
        List<CompletableFuture<?>> pending = new java.util.ArrayList<>();
        for (int cx = minCX; cx <= maxCX; cx++) {
            for (int cz = minCZ; cz <= maxCZ; cz++) {
                pending.add(world.getChunkAtAsync(cx, cz));
            }
        }
        return CompletableFuture.allOf(pending.toArray(new CompletableFuture[0]));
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
        List<ItemStack> items = config.starterChestItems();
        if (items.isEmpty()) {
            plugin.getLogger().warning("Starter chest is enabled but no items are configured; skipping chest.");
            return;
        }
        int chestX = spawn.getBlockX();
        int chestZ = spawn.getBlockZ() + 1; // spawn faces +Z (yaw 0) => directly in front
        if (chestZ < region.minZ() || chestZ > region.maxZ()) {
            chestZ = spawn.getBlockZ() - 1; // fall back to directly behind the owner
        }
        if (chestZ < region.minZ() || chestZ > region.maxZ()) {
            chestZ = spawn.getBlockZ(); // single-column box: share the spawn column
        }
        // Place the chest at the owner's foot level so it always sits beside them,
        // independent of the neighbouring column's natural height. Give it a solid
        // block to rest on if the adjacent column dips below the spawn.
        Block chestBlock = world.getBlockAt(chestX, spawn.getBlockY(), chestZ);
        Block support = chestBlock.getRelative(0, -1, 0);
        if (!support.getType().isSolid()) {
            support.setType(Material.DIRT, false);
        }
        chestBlock.setType(Material.CHEST, false);

        // Write items straight to the live tile entity. The previous code added to
        // the live inventory but then called update(), which restored the empty
        // snapshot captured by getState() and silently wiped the items.
        if (chestBlock.getState(false) instanceof Chest chest) {
            chest.getBlockInventory().addItem(items.toArray(new ItemStack[0]));
        }
    }

    /**
     * Strips everything a player built above the natural ground ({@code floorY})
     * back to air, leaving the natural terrain at and below {@code floorY}
     * untouched. Runs in the background across ticks via {@link RegionWorker}.
     * Used by box reset to remove an abandoned build while keeping the world
     * looking natural (Paper 1.21 can no longer regenerate a chunk in place).
     */
    public CompletableFuture<Void> clearAbove(World world, Region region, int floorY) {
        int minY = Math.max(world.getMinHeight(), floorY + 1);
        int maxY = world.getMaxHeight() - 1;
        if (minY > maxY) {
            return CompletableFuture.completedFuture(null);
        }
        return RegionWorker.process(plugin, world, region, minY, maxY, config.blocksPerTick(),
                block -> Material.AIR);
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
