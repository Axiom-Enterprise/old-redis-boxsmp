package com.boxsmp.plugin.world;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.geometry.Region;
import org.bukkit.World;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Force-loads the chunks of a box only while it is occupied. Chunks are loaded
 * (and generated) when a member is present and released as soon as the last one
 * leaves, so the box world never keeps idle chunks loaded.
 */
public final class BoxChunkService {

    private final JavaPlugin plugin;
    private final Set<UUID> loaded = ConcurrentHashMap.newKeySet();

    public BoxChunkService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void load(Box box) {
        if (!loaded.add(box.id())) {
            return;
        }
        forEachChunk(box, (world, cx, cz) -> world.addPluginChunkTicket(cx, cz, plugin));
    }

    public void unload(Box box) {
        if (!loaded.remove(box.id())) {
            return;
        }
        forEachChunk(box, (world, cx, cz) -> world.removePluginChunkTicket(cx, cz, plugin));
    }

    private void forEachChunk(Box box, ChunkAction action) {
        World world = plugin.getServer().getWorld(box.world());
        if (world == null) {
            return;
        }
        Region region = box.region();
        for (int cx = region.minX() >> 4; cx <= region.maxX() >> 4; cx++) {
            for (int cz = region.minZ() >> 4; cz <= region.maxZ() >> 4; cz++) {
                action.apply(world, cx, cz);
            }
        }
    }

    @FunctionalInterface
    private interface ChunkAction {
        void apply(World world, int chunkX, int chunkZ);
    }
}
