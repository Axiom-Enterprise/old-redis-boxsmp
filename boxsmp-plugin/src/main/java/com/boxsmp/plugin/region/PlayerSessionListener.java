package com.boxsmp.plugin.region;

import com.boxsmp.plugin.invite.InviteService;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;

public final class PlayerSessionListener implements Listener {

    private final BypassService bypass;
    private final InviteService invites;

    public PlayerSessionListener(BypassService bypass, InviteService invites) {
        this.bypass = bypass;
        this.invites = invites;
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        bypass.clear(event.getPlayer().getUniqueId());
        invites.clearTarget(event.getPlayer().getUniqueId());
    }
}
