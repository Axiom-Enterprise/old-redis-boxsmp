package com.boxsmp.plugin.config;

import com.boxsmp.persistence.StorageSettings;
import com.boxsmp.persistence.StorageType;
import com.boxsmp.plugin.world.WorldSettings;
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
    private String spawnWorld;
    private boolean economyEnabled;
    private double baseCost;
    private double costMultiplier;
    private int inviteExpirySeconds;
    private int leaderboardSize;
    private int resetConfirmSeconds;
    private WorldSettings worldSettings;

    public PluginConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        plugin.saveDefaultConfig();
        ConfigUpdater.mergeDefaults(plugin, "config.yml");
        plugin.reloadConfig();
        FileConfiguration c = plugin.getConfig();

        this.storageSettings = readStorage(c.getConfigurationSection("storage"));
        this.storageThreads = Math.max(1, c.getConfigurationSection("storage").getInt("threads", 4));
        this.spawnWorld = c.getString("spawn-world", "world");

        ConfigurationSection eco = c.getConfigurationSection("economy");
        this.economyEnabled = eco.getBoolean("enabled", true);
        this.baseCost = eco.getDouble("base-cost", 1000.0);
        this.costMultiplier = eco.getDouble("multiplier", 1.15);

        this.inviteExpirySeconds = c.getInt("invite.expiry-seconds", 60);
        this.leaderboardSize = Math.max(1, c.getInt("leaderboard.size", 10));
        this.resetConfirmSeconds = Math.max(1, c.getInt("reset.confirm-seconds", 30));

        this.worldSettings = readWorldSettings(c);
    }

    private StorageSettings readStorage(ConfigurationSection storage) {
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
        return b.build();
    }

    private WorldSettings readWorldSettings(FileConfiguration c) {
        ConfigurationSection world = section(c, "world");
        String backend = world.getString("backend", "auto");
        World.Environment environment = parseEnvironment(world.getString("environment", "NORMAL"));
        String difficulty = world.getString("difficulty", "normal").toLowerCase(Locale.ROOT);
        boolean pvp = world.getBoolean("pvp", false);
        boolean allowMonsters = world.getBoolean("allow-monsters", true);
        boolean allowAnimals = world.getBoolean("allow-animals", true);
        String defaultBiome = world.getString("default-biome", "minecraft:plains");

        ConfigurationSection spawn = section(world, "spawn");
        int spawnX = spawn.getInt("x", 0);
        int spawnY = spawn.getInt("y", 64);
        int spawnZ = spawn.getInt("z", 0);

        ConfigurationSection platform = section(world, "platform");
        Material platformMaterial = matchMaterial(platform.getString("material", "GRASS_BLOCK"), Material.GRASS_BLOCK);
        int platformRadius = Math.max(1, platform.getInt("radius", 2));

        boolean treeEnabled = c.getBoolean("starter.tree.enabled", true);
        TreeType treeType = parseTreeType(c.getString("starter.tree.type", "TREE"));
        boolean chestEnabled = c.getBoolean("starter.chest.enabled", true);
        List<ItemStack> chestItems = parseItems(c.getMapList("starter.chest.items"));
        if (chestEnabled && chestItems.isEmpty()) {
            chestItems = parseItems(bundledMapList("starter.chest.items"));
            if (!chestItems.isEmpty()) {
                plugin.getLogger().warning("starter.chest.items was empty or malformed on disk; using bundled defaults.");
            }
        }

        return new WorldSettings(backend, environment, difficulty, pvp, allowMonsters, allowAnimals,
                defaultBiome, spawnX, spawnY, spawnZ, platformMaterial, platformRadius,
                chestEnabled, chestItems, treeEnabled, treeType);
    }

    private ConfigurationSection section(ConfigurationSection parent, String path) {
        ConfigurationSection child = parent.getConfigurationSection(path);
        return child != null ? child : parent.createSection(path);
    }

    private World.Environment parseEnvironment(String name) {
        try {
            return World.Environment.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return World.Environment.NORMAL;
        }
    }

    private TreeType parseTreeType(String name) {
        try {
            return TreeType.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return TreeType.TREE;
        }
    }

    private Material matchMaterial(String name, Material fallback) {
        Material material = Material.matchMaterial(name);
        return material == null || material.isAir() ? fallback : material;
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

    public double expansionCost(int currentLevel) {
        return baseCost * Math.pow(costMultiplier, Math.max(0, currentLevel - 1));
    }

    public StorageSettings storageSettings() {
        return storageSettings;
    }

    public int storageThreads() {
        return storageThreads;
    }

    public String spawnWorld() {
        return spawnWorld;
    }

    public String slimeFilePath() {
        return storageSettings.filePath();
    }

    public boolean economyEnabled() {
        return economyEnabled;
    }

    public int inviteExpirySeconds() {
        return inviteExpirySeconds;
    }

    public int leaderboardSize() {
        return leaderboardSize;
    }

    public int resetConfirmSeconds() {
        return resetConfirmSeconds;
    }

    public WorldSettings worldSettings() {
        return worldSettings;
    }
}
