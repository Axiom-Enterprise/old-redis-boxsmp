package com.boxsmp.plugin.region;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.box.BoxStore;
import com.boxsmp.plugin.config.Messages;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;

import java.util.Optional;
import java.util.UUID;

public final class ProtectionListener implements Listener {

    private final BoxStore store;
    private final BypassService bypass;
    private final Messages messages;

    public ProtectionListener(BoxStore store, BypassService bypass, Messages messages) {
        this.store = store;
        this.bypass = bypass;
        this.messages = messages;
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        if (denied(event.getPlayer(), event.getBlock())) {
            event.setCancelled(true);
            messages.send(event.getPlayer(), "protection.denied");
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        if (denied(event.getPlayer(), event.getBlock())) {
            event.setCancelled(true);
            messages.send(event.getPlayer(), "protection.denied");
        }
    }

    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        if ((event.getAction() != Action.RIGHT_CLICK_BLOCK && event.getAction() != Action.PHYSICAL)
                || event.getClickedBlock() == null) {
            return;
        }
        if (denied(event.getPlayer(), event.getClickedBlock())) {
            event.setCancelled(true);
            if (event.getAction() == Action.RIGHT_CLICK_BLOCK) {
                messages.send(event.getPlayer(), "protection.denied");
            }
        }
    }

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location to = event.getTo();
        if (to == null || (event.getFrom().getBlockX() == to.getBlockX()
                && event.getFrom().getBlockZ() == to.getBlockZ())) {
            return;
        }
        Player player = event.getPlayer();
        if (bypass.isBypassing(player.getUniqueId())) {
            return;
        }
        Optional<Box> box = store.findAt(to.getWorld().getName(), to.getBlockX(), to.getBlockZ());
        if (box.isPresent() && box.get().isBanned(player.getUniqueId())) {
            event.setCancelled(true);
            messages.send(player, "box.banned-enter");
        }
    }

    private boolean denied(Player player, Block block) {
        if (bypass.isBypassing(player.getUniqueId())) {
            return false;
        }
        UUID uuid = player.getUniqueId();
        Optional<Box> box = store.findAt(block.getWorld().getName(), block.getX(), block.getZ());
        return box.isPresent() && !box.get().isMember(uuid);
    }
}
