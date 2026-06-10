package com.boxsmp.plugin.config;

import com.boxsmp.api.geometry.Region;
import com.boxsmp.persistence.StorageSettings;
import com.boxsmp.persistence.StorageType;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

public final class PluginConfig {

    private final JavaPlugin plugin;

    private StorageSettings storageSettings;
    private int storageThreads;
    private String boxWorld;
    private Region spawnRegion;
    private int spawnSafeDistance;
    private int gridSpacing;
    private int floorY;
    private Material floorMaterial;
    private boolean economyEnabled;
    private double baseCost;
    private double costMultiplier;
    private int inviteExpirySeconds;
    private int blocksPerTick;
    private int leaderboardSize;
    private int resetConfirmSeconds;
    private int waterClearance;

    public PluginConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.saveDefaultConfig();
        // Write any keys added in newer versions back to the file, then reload.
        ConfigUpdater.mergeDefaults(plugin, "config.yml");
        plugin.reloadConfig();
        FileConfiguration c = plugin.getConfig();

        ConfigurationSection storage = c.getConfigurationSection("storage");
        StorageType type = StorageType.from(storage.getString("type", "SQLITE"));
        StorageSettings.Builder b = StorageSettings.builder(type)
                .filePath(storage.getString("file", "plugins/BoxSMP/boxsmp.db"))
                .host(storage.getString("host", "127.0.0.1"))
                .port(storage.getInt("port", 3306))
                .database(storage.getString("database", "boxsmp"))
                .username(storage.getString("username", "boxsmp"))
                .password(storage.getString("password", ""))
                .poolSize(storage.getInt("pool-size", 10))
                .connectionTimeoutMs(storage.getLong("connection-timeout-ms", 10_000L))
                .mongoUri(storage.getString("mongo.uri", "mongodb://127.0.0.1:27017"))
                .mongoCollection(storage.getString("mongo.collection", "boxes"));

        ConfigurationSection props = storage.getConfigurationSection("properties");
        if (props != null) {
            for (String key : props.getKeys(false)) {
                b.property(key, props.getString(key));
            }
        }
        this.storageSettings = b.build();
        this.storageThreads = Math.max(1, storage.getInt("threads", 4));

        this.boxWorld = c.getString("box-world", "world");

        ConfigurationSection spawn = c.getConfigurationSection("spawn-region");
        String spawnWorld = spawn.getString("world", boxWorld);
        this.spawnRegion = new Region(spawnWorld,
                spawn.getInt("min.x"), spawn.getInt("min.z"),
                spawn.getInt("max.x"), spawn.getInt("max.z"));
        this.spawnSafeDistance = spawn.getInt("safe-distance", 2000);

        ConfigurationSection alloc = c.getConfigurationSection("allocation");
        this.gridSpacing = Math.max(256, alloc.getInt("spacing", 512));
        this.floorY = alloc.getInt("floor-y", 100);
        this.floorMaterial = Material.matchMaterial(alloc.getString("floor-material", "GRASS_BLOCK"));
        if (floorMaterial == null) {
            floorMaterial = Material.GRASS_BLOCK;
        }

        ConfigurationSection eco = c.getConfigurationSection("economy");
        this.economyEnabled = eco.getBoolean("enabled", true);
        this.baseCost = eco.getDouble("base-cost", 1000.0);
        this.costMultiplier = eco.getDouble("multiplier", 1.15);

        this.inviteExpirySeconds = c.getInt("invite.expiry-seconds", 60);
        this.blocksPerTick = Math.max(1000, c.getInt("region-clear.blocks-per-tick", 20_000));
        this.leaderboardSize = Math.max(1, c.getInt("leaderboard.size", 10));
        this.resetConfirmSeconds = Math.max(1, c.getInt("reset.confirm-seconds", 30));
        this.waterClearance = Math.max(0, c.getInt("safe-spawn.water-clearance", 3));
    }

    public double expansionCost(int currentLevel) {
        return baseCost * Math.pow(costMultiplier, Math.max(0, currentLevel - 1));
    }

    public StorageSettings storageSettings() {
        return storageSettings;
    }

    public int storageThreads() {
        return storageThreads;
    }

    public String boxWorld() {
        return boxWorld;
    }

    public Region spawnRegion() {
        return spawnRegion;
    }

    public int spawnSafeDistance() {
        return spawnSafeDistance;
    }

    public int gridSpacing() {
        return gridSpacing;
    }

    public int floorY() {
        return floorY;
    }

    public Material floorMaterial() {
        return floorMaterial;
    }

    public boolean economyEnabled() {
        return economyEnabled;
    }

    public int inviteExpirySeconds() {
        return inviteExpirySeconds;
    }

    public int blocksPerTick() {
        return blocksPerTick;
    }

    public int leaderboardSize() {
        return leaderboardSize;
    }

    public int resetConfirmSeconds() {
        return resetConfirmSeconds;
    }

    public int waterClearance() {
        return waterClearance;
    }
}
