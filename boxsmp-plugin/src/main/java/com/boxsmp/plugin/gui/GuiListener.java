package com.boxsmp.plugin.gui;

import com.boxsmp.plugin.text.Text;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.view.AnvilView;

public final class GuiListener implements Listener {

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof Menu menu) {
            event.setCancelled(true);
            menu.click(event);
        } else if (holder instanceof AnvilNamePrompt prompt) {
            event.setCancelled(true);
            if (event.getRawSlot() == 2 && event.getWhoClicked() instanceof Player player) {
                prompt.confirm(player, prompt.text());
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof Menu || holder instanceof AnvilNamePrompt) {
            event.setCancelled(true);
        }
    }

    @EventHandler
    public void onPrepareAnvil(PrepareAnvilEvent event) {
        if (!(event.getInventory().getHolder() instanceof AnvilNamePrompt prompt)) {
            return;
        }
        if (event.getView() instanceof AnvilView view) {
            // Remove the XP-level cost so the output slot is never locked for the player.
            view.setRepairCost(0);
            view.setRepairItemCountCost(0);
            view.setMaximumRepairCost(0);
            prompt.text(view.getRenameText());
        }
        ItemStack result = new ItemStack(Material.NAME_TAG);
        String typed = prompt.text();
        if (typed != null && !typed.isBlank()) {
            ItemMeta meta = result.getItemMeta();
            meta.displayName(Text.of(typed));
            result.setItemMeta(meta);
        }
        event.setResult(result);
    }
}
