package com.boxsmp.plugin.region;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.box.BoxStore;
import com.boxsmp.plugin.world.BorderService;
import com.boxsmp.plugin.world.BoxChunkService;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent;

import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks which box each online player is currently standing in and force-loads
 * that box's chunks while occupied, releasing them when the last player leaves
 * or disconnects.
 */
public final class BoxPresenceListener implements Listener {

    private final BoxStore store;
    private final BoxChunkService chunks;
    private final BorderService borders;
    private final Map<UUID, UUID> currentBox = new ConcurrentHashMap<>();

    public BoxPresenceListener(BoxStore store, BoxChunkService chunks, BorderService borders) {
        this.store = store;
        this.chunks = chunks;
        this.borders = borders;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location to = event.getTo();
        if (to == null
                || (event.getFrom().getBlockX() >> 4 == to.getBlockX() >> 4
                && event.getFrom().getBlockZ() >> 4 == to.getBlockZ() >> 4
                && event.getFrom().getWorld() == to.getWorld())) {
            return;
        }
        update(event.getPlayer(), to);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onTeleport(PlayerTeleportEvent event) {
        update(event.getPlayer(), event.getTo());
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        update(event.getPlayer(), event.getPlayer().getLocation());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID previous = currentBox.remove(event.getPlayer().getUniqueId());
        releaseIfEmpty(previous);
    }

    private void update(Player player, Location loc) {
        if (loc == null || loc.getWorld() == null) {
            return;
        }
        UUID boxId = store.findAt(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockZ())
                .map(Box::id)
                .orElse(null);
        UUID previous = boxId == null
                ? currentBox.remove(player.getUniqueId())
                : currentBox.put(player.getUniqueId(), boxId);
        if (Objects.equals(previous, boxId)) {
            return;
        }
        releaseIfEmpty(previous);
        if (boxId != null) {
            store.byId(boxId).ifPresent(box -> {
                chunks.load(box);
                borders.show(player, box); // reliable on teleport, walk-in and relog
            });
        } else {
            borders.clear(player); // stepped out of a box
        }
    }

    private void releaseIfEmpty(UUID boxId) {
        if (boxId == null || currentBox.containsValue(boxId)) {
            return;
        }
        store.byId(boxId).ifPresent(chunks::unload);
    }
}
