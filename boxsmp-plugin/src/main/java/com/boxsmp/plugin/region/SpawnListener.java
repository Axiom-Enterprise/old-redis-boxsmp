package com.boxsmp.plugin.region;

import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerRespawnEvent;

public final class SpawnListener implements Listener {

    private final SpawnService spawns;

    public SpawnListener(SpawnService spawns) {
        this.spawns = spawns;
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Location spawn = spawns.get();
        if (spawn != null) {
            event.getPlayer().teleport(spawn);
        }
    }

    @EventHandler
    public void onRespawn(PlayerRespawnEvent event) {
        Location spawn = spawns.get();
        if (spawn != null) {
            event.setRespawnLocation(spawn);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onVoid(EntityDamageEvent event) {
        if (event.getCause() != EntityDamageEvent.DamageCause.VOID) {
            return;
        }

        if (!(event.getEntity() instanceof Player player)) {
            return;
        }

        if (player.isFlying()) {
            return;
        }

        Location spawn = spawns.get();

        if (spawn == null) {
            return;
        }

        event.setCancelled(true);
        player.setFallDistance(0f);
        player.teleport(spawn);
    }
}
