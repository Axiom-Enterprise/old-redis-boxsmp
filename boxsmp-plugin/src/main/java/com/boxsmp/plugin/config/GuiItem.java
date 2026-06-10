package com.boxsmp.plugin.config;

import com.boxsmp.plugin.gui.ItemBuilder;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A fully configurable GUI item parsed from gui.yml. Material, amount, slot,
 * display name and lore all come from config; {@code {placeholder}} tokens in
 * the name and lore are substituted at render time.
 */
public final class GuiItem {

    private final Material material;
    private final int amount;
    private final int slot;
    private final boolean head;
    private final String name;
    private final List<String> lore;

    private GuiItem(Material material, int amount, int slot, boolean head, String name, List<String> lore) {
        this.material = material;
        this.amount = amount;
        this.slot = slot;
        this.head = head;
        this.name = name;
        this.lore = lore;
    }

    public static GuiItem from(ConfigurationSection section, Material fallback) {
        Material material = Material.matchMaterial(section.getString("material", fallback.name()));
        if (material == null) {
            material = fallback;
        }
        int amount = Math.max(1, section.getInt("amount", 1));
        int slot = section.getInt("slot", -1);
        boolean head = section.getBoolean("head", material == Material.PLAYER_HEAD);
        String name = section.getString("name", "");
        List<String> lore = section.getStringList("lore");
        return new GuiItem(material, amount, slot, head, name, lore);
    }

    public int slot() {
        return slot;
    }

    public Material material() {
        return material;
    }

    public ItemStack build() {
        return build(Map.of(), null);
    }

    public ItemStack build(Map<String, Object> placeholders) {
        return build(placeholders, null);
    }

    public ItemStack build(Map<String, Object> placeholders, OfflinePlayer headOwner) {
        ItemBuilder builder = ItemBuilder.of(material, amount).name(apply(name, placeholders));
        if (!lore.isEmpty()) {
            List<String> lines = new ArrayList<>(lore.size());
            for (String line : lore) {
                lines.add(apply(line, placeholders));
            }
            builder.lore(lines);
        }
        if (head && headOwner != null) {
            builder.head(headOwner);
        }
        return builder.build();
    }

    private static String apply(String text, Map<String, Object> placeholders) {
        if (text == null) {
            return "";
        }
        String out = text;
        for (Map.Entry<String, Object> e : placeholders.entrySet()) {
            out = out.replace("{" + e.getKey() + "}", String.valueOf(e.getValue()));
        }
        return out;
    }
}
