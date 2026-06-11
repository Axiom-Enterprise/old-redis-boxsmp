package com.boxsmp.plugin.region;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.event.BoxWorldUnloadEvent;
import com.boxsmp.plugin.box.BoxStore;
import com.boxsmp.plugin.world.BorderService;
import com.boxsmp.plugin.world.BoxWorldManager;
import com.boxsmp.plugin.world.WorldName;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Optional;
import java.util.UUID;

public final class BoxPresenceListener implements Listener {

    private final BoxStore store;
    private final BoxWorldManager worlds;
    private final BorderService borders;

    public BoxPresenceListener(BoxStore store, BoxWorldManager worlds, BorderService borders) {
        this.store = store;
        this.worlds = worlds;
        this.borders = borders;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        applyBorder(event.getPlayer().getWorld());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        World from = event.getFrom();
        if (WorldName.isBoxWorld(from.getName())) {
            unloadIfEmpty(from, event.getPlayer().getUniqueId());
        }
        applyBorder(event.getPlayer().getWorld());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        World world = event.getPlayer().getWorld();
        if (WorldName.isBoxWorld(world.getName())) {
            unloadIfEmpty(world, event.getPlayer().getUniqueId());
        }
    }

    private void applyBorder(World world) {
        if (!WorldName.isBoxWorld(world.getName())) {
            return;
        }
        store.boxByWorld(world.getName()).ifPresent(box -> borders.apply(world, box));
    }

    private void unloadIfEmpty(World world, UUID leaving) {
        if (hasOccupants(world, leaving)) {
            return;
        }
        Optional<Box> box = store.boxByWorld(world.getName());
        if (box.isEmpty()) {
            return;
        }
        Bukkit.getPluginManager().callEvent(new BoxWorldUnloadEvent(box.get(), world));
        worlds.unload(box.get(), true);
    }

    private boolean hasOccupants(World world, UUID excluding) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            if (!player.getUniqueId().equals(excluding) && player.getWorld().equals(world)) {
                return true;
            }
        }
        return false;
    }
}
