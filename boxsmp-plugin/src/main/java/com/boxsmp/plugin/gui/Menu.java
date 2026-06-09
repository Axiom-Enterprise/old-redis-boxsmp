package com.boxsmp.plugin.gui;

import com.boxsmp.plugin.text.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

public abstract class Menu implements InventoryHolder {

    @FunctionalInterface
    public interface ClickAction {
        void run(Player player, InventoryClickEvent event);
    }

    protected final GuiContext ctx;
    protected final int rows;
    private final Inventory inventory;
    private final ClickAction[] actions;
    private Player viewer;

    protected Menu(GuiContext ctx, int rows, String legacyTitle) {
        this.ctx = ctx;
        this.rows = rows;
        this.inventory = ctx.plugin().getServer().createInventory(this, rows * 9, Text.of(legacyTitle));
        this.actions = new ClickAction[rows * 9];
    }

    protected abstract void redraw();

    protected Player viewer() {
        return viewer;
    }

    public void open(Player player) {
        this.viewer = player;
        redraw();
        player.openInventory(inventory);
    }

    public void click(InventoryClickEvent event) {
        int slot = event.getRawSlot();
        if (slot < 0 || slot >= actions.length) {
            return;
        }
        ClickAction action = actions[slot];
        if (action != null && event.getWhoClicked() instanceof Player player) {
            action.run(player, event);
        }
    }

    protected void set(int slot, ItemStack item, ClickAction action) {
        inventory.setItem(slot, item);
        actions[slot] = action;
    }

    protected void display(int slot, ItemStack item) {
        inventory.setItem(slot, item);
        actions[slot] = null;
    }

    protected void clear() {
        inventory.clear();
        java.util.Arrays.fill(actions, null);
    }

    protected void drawBorder() {
        ItemStack pane = ItemBuilder.of(Material.BLACK_STAINED_GLASS_PANE).name(" ").build();
        int size = rows * 9;
        for (int i = 0; i < 9; i++) {
            display(i, pane);
            display(size - 9 + i, pane);
        }
        for (int r = 0; r < rows; r++) {
            display(r * 9, pane);
            display(r * 9 + 8, pane);
        }
    }

    protected void drawBack(Menu previous) {
        int slot = (rows - 2) * 9 + 7;
        set(slot, ItemBuilder.of(Material.ARROW).name("&e« Indietro").build(),
                (player, event) -> previous.open(player));
    }

    protected int center(int row) {
        return row * 9 + 4;
    }

    @NotNull
    @Override
    public Inventory getInventory() {
        return inventory;
    }
}
