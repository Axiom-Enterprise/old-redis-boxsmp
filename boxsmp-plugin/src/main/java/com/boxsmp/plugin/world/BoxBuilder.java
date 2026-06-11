package com.boxsmp.plugin.world;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.Chest;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.logging.Logger;

public final class BoxBuilder {

    private final Logger logger;
    private final WorldSettings settings;

    public BoxBuilder(Plugin plugin, WorldSettings settings) {
        this.logger = plugin.getLogger();
        this.settings = settings;
    }

    public Location spawnLocation(World world) {
        return new Location(world, settings.spawnX() + 0.5, settings.spawnY(), settings.spawnZ() + 0.5, 0.0f, 0.0f);
    }

    public void buildStarter(World world) {
        int centerX = settings.spawnX();
        int centerZ = settings.spawnZ();
        int floorY = settings.spawnY() - 1;
        int radius = Math.max(1, settings.platformRadius());
        Material platform = settings.platformMaterial();

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                world.getBlockAt(centerX + dx, floorY, centerZ + dz).setType(platform, false);
            }
        }

        if (settings.starterChestEnabled()) {
            placeChest(world, centerX, centerZ + 1, floorY + 1);
        }
        if (settings.starterTreeEnabled()) {
            placeTree(world, centerX - radius, centerZ - radius, floorY + 1);
        }
    }

    private void placeChest(World world, int x, int z, int y) {
        List<ItemStack> items = settings.starterChestItems();
        if (items.isEmpty()) {
            logger.warning("Starter chest enabled but no items configured; skipping chest placement.");
            return;
        }
        Block chestBlock = world.getBlockAt(x, y, z);
        chestBlock.setType(Material.CHEST);
        if (chestBlock.getState() instanceof Chest chest) {
            chest.getBlockInventory().addItem(items.toArray(new ItemStack[0]));
            chest.update(true, false);
        } else {
            logger.warning("Failed to create starter chest at " + x + "," + y + "," + z + ".");
        }
    }

    private void placeTree(World world, int x, int z, int y) {
        Block ground = world.getBlockAt(x, y - 1, z);
        if (ground.getType().isAir()) {
            ground.setType(settings.platformMaterial(), false);
        }
        world.generateTree(new Location(world, x, y, z), settings.starterTreeType());
    }
}
