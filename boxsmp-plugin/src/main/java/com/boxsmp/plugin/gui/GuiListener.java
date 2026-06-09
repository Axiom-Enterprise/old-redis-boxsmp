package com.boxsmp.plugin.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.inventory.AnvilInventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Material;

public final class GuiListener implements Listener {

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        InventoryHolder holder = event.getInventory().getHolder();
        if (holder instanceof Menu menu) {
            event.setCancelled(true);
            menu.click(event);
        } else if (holder instanceof AnvilNamePrompt prompt) {
            event.setCancelled(true);
            if (event.getRawSlot() == 2 && event.getWhoClicked() instanceof Player player
                    && event.getInventory() instanceof AnvilInventory anvil) {
                prompt.confirm(player, anvil.getRenameText());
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
        if (event.getInventory().getHolder() instanceof AnvilNamePrompt) {

            ItemStack result = new ItemStack(Material.NAME_TAG);
            event.setResult(result);
        }
    }
}
