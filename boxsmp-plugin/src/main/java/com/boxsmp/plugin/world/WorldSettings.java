package com.boxsmp.plugin.world;

import org.bukkit.Material;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.inventory.ItemStack;

import java.util.List;

public record WorldSettings(
        String backend,
        World.Environment environment,
        String difficulty,
        boolean pvp,
        boolean allowMonsters,
        boolean allowAnimals,
        String defaultBiome,
        int spawnX,
        int spawnY,
        int spawnZ,
        Material platformMaterial,
        int platformRadius,
        boolean starterChestEnabled,
        List<ItemStack> starterChestItems,
        boolean starterTreeEnabled,
        TreeType starterTreeType) {
}
