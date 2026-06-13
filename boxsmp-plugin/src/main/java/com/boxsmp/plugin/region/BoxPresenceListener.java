package com.boxsmp.plugin.region;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.box.BoxStore;
import com.boxsmp.plugin.config.PluginConfig;
import com.boxsmp.plugin.world.BorderService;
import com.boxsmp.plugin.world.BoxChunkService;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerRespawnEvent;
import org.bukkit.event.player.PlayerTeleportEvent;
import org.bukkit.plugin.Plugin;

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
    private final PluginConfig config;
    private final Plugin plugin;
    private final Map<UUID, UUID> currentBox = new ConcurrentHashMap<>();

    public BoxPresenceListener(BoxStore store, BoxChunkService chunks, BorderService borders,
                               PluginConfig config, Plugin plugin) {
        this.store = store;
        this.chunks = chunks;
        this.borders = borders;
        this.config = config;
        this.plugin = plugin;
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
        Player player = event.getPlayer();
        Location to = event.getTo();
        // The client wipes the per-player world border while it processes the
        // teleport's reposition + chunk sync, so a border sent during this event
        // gets overwritten. Defer a tick so ours lands after the client settles —
        // this is the path that shows a box border to visitors arriving via /tpa.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                update(player, to);
            }
        });
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        Location spawn = config.serverSpawn();
        // Players always land at the global spawn on join — box chunks stay
        // unloaded until they run /box go. Defer a tick so the teleport and the
        // border clear stick after the join handshake settles.
        Bukkit.getScheduler().runTask(plugin, () -> {
            if (!player.isOnline()) {
                return;
            }
            if (spawn != null) {
                player.teleportAsync(spawn);
                borders.clear(player);
            } else {
                // No spawn configured yet; just sync border to wherever they are.
                update(player, player.getLocation());
            }
        });
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID previous = currentBox.remove(event.getPlayer().getUniqueId());
        releaseIfEmpty(previous);
    }

    // On death, send the player back to the global spawn (box chunks stay unloaded
    // until /box go, so respawning inside a box is inconsistent with the join flow).
    // Death/dimension changes also make the client drop the per-player world border,
    // so reapply it once the player is at their new location — the respawn location
    // isn't live until after the event, hence the +1 tick.
    @EventHandler(priority = EventPriority.HIGH)
    public void onRespawn(PlayerRespawnEvent event) {
        Location spawn = config.serverSpawn();
        if (spawn != null) {
            event.setRespawnLocation(spawn);
        }
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> update(player, player.getLocation()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        Player player = event.getPlayer();
        Bukkit.getScheduler().runTask(plugin, () -> update(player, player.getLocation()));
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
        if (!Objects.equals(previous, boxId)) {
            releaseIfEmpty(previous);
            if (boxId != null) {
                store.byId(boxId).ifPresent(chunks::load);
            }
        }
        // Reapply the border on every update, not just on box change: the border
        // is per-player client state that vanilla wipes on respawn/world change,
        // and it must be re-shown even when the player stays in the same box.
        // findAt matches any box, so /tpa into another player's box shows theirs.
        if (boxId != null) {
            store.byId(boxId).ifPresent(box -> borders.show(player, box));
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
