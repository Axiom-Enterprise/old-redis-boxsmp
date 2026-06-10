package com.boxsmp.plugin.config;

import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.HashMap;
import java.util.Map;

/**
 * Loads gui.yml and exposes every menu's title, size, items and inline text so
 * the whole interface can be customised without touching code.
 */
public final class GuiConfig {

    /** A single menu's layout: title, row count and its configured items/strings. */
    public static final class MenuLayout {
        private final String id;
        private final String title;
        private final int rows;
        private final int backSlot;
        private final Map<String, GuiItem> items;
        private final Map<String, String> strings;

        private MenuLayout(String id, String title, int rows, int backSlot,
                           Map<String, GuiItem> items, Map<String, String> strings) {
            this.id = id;
            this.title = title;
            this.rows = rows;
            this.backSlot = backSlot;
            this.items = items;
            this.strings = strings;
        }

        public String title() {
            return title;
        }

        public int rows() {
            return rows;
        }

        public int backSlot() {
            return backSlot;
        }

        public GuiItem item(String key) {
            GuiItem item = items.get(key);
            if (item == null) {
                throw new IllegalStateException("Missing gui.yml item '" + key + "' in menu '" + id + "'");
            }
            return item;
        }

        public String string(String key, String fallback) {
            return strings.getOrDefault(key, fallback);
        }
    }

    private final JavaPlugin plugin;
    private GuiItem filler;
    private GuiItem back;
    private final Map<String, MenuLayout> menus = new HashMap<>();

    public GuiConfig(JavaPlugin plugin) {
        this.plugin = plugin;
        reload();
    }

    public void reload() {
        FileConfiguration cfg = ConfigUpdater.mergeDefaults(plugin, "gui.yml");

        ConfigurationSection common = cfg.getConfigurationSection("common");
        this.filler = GuiItem.from(section(common, "filler"), Material.BLACK_STAINED_GLASS_PANE);
        this.back = GuiItem.from(section(common, "back"), Material.ARROW);

        menus.clear();
        ConfigurationSection menusSection = cfg.getConfigurationSection("menus");
        if (menusSection != null) {
            for (String id : menusSection.getKeys(false)) {
                menus.put(id, parseMenu(id, menusSection.getConfigurationSection(id)));
            }
        }
    }

    private MenuLayout parseMenu(String id, ConfigurationSection section) {
        String title = section.getString("title", "&8" + id);
        int rows = clampRows(section.getInt("rows", 6));
        int backSlot = section.getInt("back-slot", (rows - 2) * 9 + 7);

        Map<String, GuiItem> items = new HashMap<>();
        ConfigurationSection itemsSection = section.getConfigurationSection("items");
        if (itemsSection != null) {
            for (String key : itemsSection.getKeys(false)) {
                items.put(key, GuiItem.from(itemsSection.getConfigurationSection(key), Material.STONE));
            }
        }

        Map<String, String> strings = new HashMap<>();
        ConfigurationSection stringsSection = section.getConfigurationSection("text");
        if (stringsSection != null) {
            for (String key : stringsSection.getKeys(false)) {
                strings.put(key, stringsSection.getString(key, ""));
            }
        }
        return new MenuLayout(id, title, rows, backSlot, items, strings);
    }

    public MenuLayout menu(String id) {
        MenuLayout layout = menus.get(id);
        if (layout == null) {
            throw new IllegalStateException("Missing gui.yml menu '" + id + "'");
        }
        return layout;
    }

    public GuiItem filler() {
        return filler;
    }

    public GuiItem back() {
        return back;
    }

    private static int clampRows(int rows) {
        return Math.min(6, Math.max(1, rows));
    }

    private static ConfigurationSection section(ConfigurationSection parent, String key) {
        ConfigurationSection child = parent == null ? null : parent.getConfigurationSection(key);
        if (child == null) {
            return new YamlConfiguration();
        }
        return child;
    }
}
