package com.boxsmp.plugin.config;

import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

/**
 * Keeps on-disk config files in sync with the bundled defaults. Any key present
 * in the packaged resource but missing from the user's file is added with its
 * default value; existing user values are never overwritten. This means new
 * config paths appear automatically after an update without breaking the file.
 */
public final class ConfigUpdater {

    private ConfigUpdater() {
    }

    public static FileConfiguration mergeDefaults(JavaPlugin plugin, String resourceName) {
        File file = new File(plugin.getDataFolder(), resourceName);
        if (!file.exists()) {
            plugin.saveResource(resourceName, false);
            return YamlConfiguration.loadConfiguration(file);
        }

        FileConfiguration current = YamlConfiguration.loadConfiguration(file);
        YamlConfiguration defaults = loadResource(plugin, resourceName);
        if (defaults == null) {
            return current;
        }

        boolean changed = false;
        for (String key : defaults.getKeys(true)) {
            if (defaults.isConfigurationSection(key)) {
                continue;
            }
            if (!current.contains(key)) {
                current.set(key, defaults.get(key));
                changed = true;
            }
        }

        if (changed) {
            try {
                current.save(file);
                plugin.getLogger().info("Added missing default keys to " + resourceName + ".");
            } catch (IOException e) {
                plugin.getLogger().warning("Could not save " + resourceName + ": " + e.getMessage());
            }
        }
        return current;
    }

    private static YamlConfiguration loadResource(JavaPlugin plugin, String resourceName) {
        InputStream in = plugin.getResource(resourceName);
        if (in == null) {
            return null;
        }
        try (InputStreamReader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return YamlConfiguration.loadConfiguration(reader);
        } catch (IOException e) {
            return null;
        }
    }
}
