package com.boxsmp.plugin.config;

import com.boxsmp.api.geometry.Region;
import com.boxsmp.persistence.StorageSettings;
import com.boxsmp.persistence.StorageType;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.TreeType;
import org.bukkit.World;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
    private int resetDailyLimit;
    private int expansionBaseSide;
    private int expansionStep;
    private int expansionMaxLevel;
    private int expansionMaxChunks;
    private Location serverSpawn;
    private int waterClearance;
    private int siteMaxAttempts;
    private boolean starterTreeEnabled;
    private TreeType starterTreeType;
    private boolean starterChestEnabled;
    private List<ItemStack> starterChestItems;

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
        this.resetDailyLimit = c.getInt("reset.daily-limit", 3);

        ConfigurationSection expansion = c.getConfigurationSection("expansion");
        this.expansionBaseSide = expansion != null ? Math.max(1, expansion.getInt("base-side", 4)) : 4;
        this.expansionStep = expansion != null ? Math.max(1, expansion.getInt("step", 2)) : 2;
        this.expansionMaxLevel = expansion != null ? Math.max(1, expansion.getInt("max-level", 100)) : 100;
        this.expansionMaxChunks = expansion != null ? Math.max(1, expansion.getInt("max-chunks", 16)) : 16;

        this.serverSpawn = parseServerSpawn(c.getConfigurationSection("server-spawn"));

        this.waterClearance = Math.max(0, c.getInt("safe-spawn.water-clearance", 3));
        this.siteMaxAttempts = Math.max(1, c.getInt("site-search.max-attempts", 32));

        this.starterTreeEnabled = c.getBoolean("starter.tree.enabled", true);
        this.starterTreeType = parseTreeType(c.getString("starter.tree.type", "TREE"));
        this.starterChestEnabled = c.getBoolean("starter.chest.enabled", true);
        this.starterChestItems = parseItems(c.getMapList("starter.chest.items"));
        if (starterChestEnabled && starterChestItems.isEmpty()) {
            this.starterChestItems = parseItems(bundledMapList("starter.chest.items"));
            if (!starterChestItems.isEmpty()) {
                plugin.getLogger().warning("starter.chest.items was empty or malformed on disk; using bundled defaults.");
            }
        }
    }

    private List<Map<?, ?>> bundledMapList(String path) {
        InputStream in = plugin.getResource("config.yml");
        if (in == null) {
            return List.of();
        }
        try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader).getMapList(path);
        } catch (IOException e) {
            plugin.getLogger().warning("Could not read bundled config.yml for path " + path + ": " + e.getMessage());
            return List.of();
        }
    }

    private TreeType parseTreeType(String name) {
        try {
            return TreeType.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return TreeType.TREE;
        }
    }

    private List<ItemStack> parseItems(List<Map<?, ?>> raw) {
        List<ItemStack> items = new ArrayList<>();
        for (Map<?, ?> entry : raw) {
            Material material = Material.matchMaterial(String.valueOf(entry.get("material")));
            if (material == null || material.isAir()) {
                continue;
            }
            int amount = entry.get("amount") instanceof Number n ? n.intValue() : 1;
            items.add(new ItemStack(material, Math.max(1, amount)));
        }
        return items;
    }

    public double expansionCost(int currentLevel) {
        return baseCost * Math.pow(costMultiplier, Math.max(0, currentLevel - 1));
    }

    private Location parseServerSpawn(ConfigurationSection s) {
        if (s == null || !s.isSet("world")) {
            return null;
        }
        World world = Bukkit.getWorld(s.getString("world", ""));
        if (world == null) {
            return null;
        }
        return new Location(world,
                s.getDouble("x"), s.getDouble("y"), s.getDouble("z"),
                (float) s.getDouble("yaw"), (float) s.getDouble("pitch"));
    }

    /** Persists a new global server spawn to config.yml and updates the cache. */
    public void setServerSpawn(Location loc) {
        this.serverSpawn = loc.clone();
        var c = plugin.getConfig();
        c.set("server-spawn.world", loc.getWorld().getName());
        c.set("server-spawn.x", loc.getX());
        c.set("server-spawn.y", loc.getY());
        c.set("server-spawn.z", loc.getZ());
        c.set("server-spawn.yaw", (double) loc.getYaw());
        c.set("server-spawn.pitch", (double) loc.getPitch());
        plugin.saveConfig();
    }

    public Location serverSpawn() {
        return serverSpawn == null ? null : serverSpawn.clone();
    }

    public int resetDailyLimit() {
        return resetDailyLimit;
    }

    public int expansionBaseSide() {
        return expansionBaseSide;
    }

    public int expansionStep() {
        return expansionStep;
    }

    public int expansionMaxLevel() {
        return expansionMaxLevel;
    }

    public int expansionMaxChunks() {
        return expansionMaxChunks;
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

    public int siteMaxAttempts() {
        return siteMaxAttempts;
    }

    public boolean starterTreeEnabled() {
        return starterTreeEnabled;
    }

    public TreeType starterTreeType() {
        return starterTreeType;
    }

    public boolean starterChestEnabled() {
        return starterChestEnabled;
    }

    public List<ItemStack> starterChestItems() {
        return starterChestItems;
    }
}
