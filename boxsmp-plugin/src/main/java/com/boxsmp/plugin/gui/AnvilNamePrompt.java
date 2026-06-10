package com.boxsmp.plugin.gui;

import com.boxsmp.plugin.text.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;

public final class AnvilNamePrompt implements InventoryHolder {

    private final Inventory inventory;
    private final Consumer<String> onConfirm;
    private volatile String text = "";

    public AnvilNamePrompt(GuiContext ctx, String legacyTitle, String placeholder, Consumer<String> onConfirm) {
        this.onConfirm = onConfirm;
        this.inventory = ctx.plugin().getServer().createInventory(this, InventoryType.ANVIL, Text.of(legacyTitle));
        ItemStack paper = new ItemStack(Material.PAPER);
        var meta = paper.getItemMeta();
        meta.displayName(Text.of(placeholder));
        paper.setItemMeta(meta);
        inventory.setItem(0, paper);
    }

    public void open(Player player) {
        player.openInventory(inventory);
    }

    public void text(String value) {
        this.text = value == null ? "" : value;
    }

    public String text() {
        return text;
    }

    public void confirm(Player player, String text) {
        String value = (text == null || text.isBlank()) ? player.getName() + "'s Box" : text.trim();
        player.closeInventory();
        onConfirm.accept(value);
    }

    @NotNull
    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
