package com.boxsmp.plugin.region;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;

/**
 * Stores and serves the server spawn point used by {@link SpawnListener} and the
 * {@code /spawn} / {@code /setspawn} commands. Persists to {@code spawn.yml} so the
 * point survives restarts; falls back to the box world's bukkit spawn until set.
 */
public final class SpawnService {

    private final JavaPlugin plugin;
    private final String fallbackWorld;
    private final File file;

    private volatile Location spawn;

    public SpawnService(JavaPlugin plugin, String fallbackWorld) {
        this.plugin = plugin;
        this.fallbackWorld = fallbackWorld;
        this.file = new File(plugin.getDataFolder(), "spawn.yml");
        load();
    }

    /** The configured spawn, or the fallback world spawn when none has been set. */
    public Location get() {
        if (spawn != null) {
            return spawn.clone();
        }
        World world = Bukkit.getWorld(fallbackWorld);

        if (world == null) {
            world = Bukkit.getWorlds().isEmpty() ? null : Bukkit.getWorlds().getFirst();
        }

        return world != null ? world.getSpawnLocation() : null;
    }

    public boolean isSet() {
        return spawn != null;
    }

    /** Sets and persists a new spawn point. */
    public void set(Location location) {
        this.spawn = location.clone();
        save();
    }

    private void load() {
        if (!file.exists()) {
            return;
        }
        FileConfiguration c = YamlConfiguration.loadConfiguration(file);
        String worldName = c.getString("world");
        if (worldName == null) {
            return;
        }
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            plugin.getLogger().warning("Spawn world '" + worldName + "' is not loaded; spawn will fall back.");
            return;
        }
        this.spawn = new Location(world,
                c.getDouble("x"), c.getDouble("y"), c.getDouble("z"),
                (float) c.getDouble("yaw"), (float) c.getDouble("pitch"));
    }

    private void save() {
        FileConfiguration c = new YamlConfiguration();
        c.set("world", spawn.getWorld().getName());
        c.set("x", spawn.getX());
        c.set("y", spawn.getY());
        c.set("z", spawn.getZ());
        c.set("yaw", spawn.getYaw());
        c.set("pitch", spawn.getPitch());
        try {
            if (!plugin.getDataFolder().exists()) {
                plugin.getDataFolder().mkdirs();
            }
            c.save(file);
        } catch (IOException e) {
            plugin.getLogger().severe("Failed to save spawn.yml: " + e.getMessage());
        }
    }
}
