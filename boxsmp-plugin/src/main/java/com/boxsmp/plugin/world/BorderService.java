package com.boxsmp.plugin.world;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.geometry.Region;
import com.github.retrooper.packetevents.PacketEvents;
import com.github.retrooper.packetevents.wrapper.play.server.WrapperPlayServerInitializeWorldBorder;
import org.bukkit.entity.Player;

/**
 * Renders each box's boundary as a per-player world border sent purely over the
 * network with PacketEvents. Nothing touches the server-side world border, so
 * the vanilla client can't reset it on movement, respawn or dimension change —
 * we simply (re)send the packet whenever the player's box context updates, and
 * every player standing in the box (owner or visitor) receives their own copy.
 */
public final class BorderService {

    // Vanilla's maximum border, used to "clear" a box border back to no boundary.
    private static final double VANILLA_DIAMETER = 59_999_968.0;
    private static final int PORTAL_BOUNDARY = 29_999_984;

    public void show(Player player, Box box) {
        Region region = box.region();
        // The region is corner-anchored, so derive the border centre and size
        // straight from it; otherwise the border drifts one block off the floor.
        double centerX = (region.minX() + region.maxX() + 1) / 2.0;
        double centerZ = (region.minZ() + region.maxZ() + 1) / 2.0;
        double diameter = Math.max(region.sideX(), region.sideZ());
        send(player, centerX, centerZ, diameter);
    }

    public void clear(Player player) {
        // Reset to the vanilla world border so the box boundary disappears
        // without mutating any server-side state.
        send(player, 0.0, 0.0, VANILLA_DIAMETER);
    }

    private void send(Player player, double centerX, double centerZ, double diameter) {
        var packet = new WrapperPlayServerInitializeWorldBorder(
                centerX, centerZ,
                diameter, diameter, // old == new: no animated resize
                0L,                 // speed: instant
                PORTAL_BOUNDARY,
                0, 0);              // no warning time/blocks (no red vignette)
        PacketEvents.getAPI().getPlayerManager().sendPacket(player, packet);
    }
}
