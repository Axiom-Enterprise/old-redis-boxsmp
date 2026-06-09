package com.boxsmp.plugin.world;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.geometry.Region;
import com.boxsmp.plugin.config.PluginConfig;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.CompletableFuture;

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

    public CompletableFuture<Void> generateFloor(Box box) {
        World world = world();
        Region region = box.region();
        Material floor = config.floorMaterial();
        return RegionWorker.process(plugin, world, region, config.floorY(), config.floorY(),
                config.blocksPerTick(), block -> floor);
    }

    public CompletableFuture<Void> clear(Box box) {
        World world = world();
        Region region = box.region();
        return RegionWorker.process(plugin, world, region, world.getMinHeight(), world.getMaxHeight() - 1,
                config.blocksPerTick(), block -> Material.AIR);
    }

    public CompletableFuture<Void> reset(Box box, Region oldRegion) {
        World world = world();
        return RegionWorker.process(plugin, world, oldRegion, world.getMinHeight(), world.getMaxHeight() - 1,
                        config.blocksPerTick(), block -> Material.AIR)
                .thenCompose(ignored -> generateFloor(box));
    }

    public Location teleportLocation(Box box) {
        return new Location(world(), box.centerX() + 0.5, config.floorY() + 1.0, box.centerZ() + 0.5);
    }
}
