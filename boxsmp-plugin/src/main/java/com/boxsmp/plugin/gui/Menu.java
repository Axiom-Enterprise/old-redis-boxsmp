package com.boxsmp.plugin.gui;

import com.boxsmp.plugin.config.GuiConfig;
import com.boxsmp.plugin.config.GuiItem;
import com.boxsmp.plugin.text.Text;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.NotNull;

import java.util.Arrays;
import java.util.Map;

public abstract class Menu implements InventoryHolder {

    @FunctionalInterface
    public interface ClickAction {
        void run(Player player, InventoryClickEvent event);
    }

    protected final GuiContext ctx;
    protected final GuiConfig.MenuLayout layout;
    protected final int rows;
    private final Inventory inventory;
    private final ClickAction[] actions;
    private Player viewer;

    protected Menu(GuiContext ctx, String menuId) {
        this.ctx = ctx;
        this.layout = ctx.gui().menu(menuId);
        this.rows = layout.rows();
        this.inventory = ctx.plugin().getServer().createInventory(this, rows * 9, Text.of(layout.title()));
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

    /**
     * Opens another menu on the next tick. Opening an inventory directly inside
     * an InventoryClickEvent leaves the client desynced (the clicked item appears
     * to vanish), so menu navigation is always deferred by one tick.
     */
    protected void navigate(Player player, Menu target) {
        runNextTick(() -> target.open(player));
    }

    /** Runs the action on the next server tick (safe to call inside a click event). */
    protected void runNextTick(Runnable action) {
        ctx.plugin().getServer().getScheduler().runTask(ctx.plugin(), action);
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
        if (slot < 0 || slot >= actions.length) {
            return;
        }
        inventory.setItem(slot, item);
        actions[slot] = action;
    }

    protected void display(int slot, ItemStack item) {
        set(slot, item, null);
    }

    /** Places a configured item at its own configured slot, with no click action. */
    protected void icon(String key, Map<String, Object> placeholders) {
        icon(key, placeholders, null);
    }

    protected void icon(String key, Map<String, Object> placeholders, OfflinePlayer head) {
        GuiItem item = layout.item(key);
        display(item.slot(), item.build(placeholders, head));
    }

    /** Places a configured item at its own configured slot with a click action. */
    protected void button(String key, Map<String, Object> placeholders, ClickAction action) {
        button(key, placeholders, null, action);
    }

    protected void button(String key, Map<String, Object> placeholders, OfflinePlayer head, ClickAction action) {
        GuiItem item = layout.item(key);
        set(item.slot(), item.build(placeholders, head), action);
    }

    protected void clear() {
        inventory.clear();
        Arrays.fill(actions, null);
    }

    protected void drawBorder() {
        ItemStack pane = ctx.gui().filler().build();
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
        set(layout.backSlot(), ctx.gui().back().build(),
                (player, event) -> navigate(player, previous));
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
