package com.boxsmp.plugin.gui;

import com.boxsmp.plugin.text.Text;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.SkullMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public final class ItemBuilder {

    private final ItemStack item;

    private ItemBuilder(Material material, int amount) {
        this.item = new ItemStack(material, amount);
    }

    public static ItemBuilder of(Material material) {
        return new ItemBuilder(material, 1);
    }

    public static ItemBuilder of(Material material, int amount) {
        return new ItemBuilder(material, amount);
    }

    public ItemBuilder name(String legacy) {
        ItemMeta meta = item.getItemMeta();
        meta.displayName(Text.of(legacy));
        item.setItemMeta(meta);
        return this;
    }

    public ItemBuilder lore(String... lines) {
        return lore(Arrays.asList(lines));
    }

    public ItemBuilder lore(List<String> lines) {
        ItemMeta meta = item.getItemMeta();
        meta.lore(Text.ofList(new ArrayList<>(lines)));
        item.setItemMeta(meta);
        return this;
    }

    public ItemBuilder head(OfflinePlayer owner) {
        if (item.getItemMeta() instanceof SkullMeta skull) {
            skull.setOwningPlayer(owner);
            item.setItemMeta(skull);
        }
        return this;
    }

    public ItemStack build() {
        return item;
    }
}
