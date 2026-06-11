package com.boxsmp.plugin.region;

import com.boxsmp.plugin.box.BoxService;
import com.boxsmp.plugin.world.WorldName;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.plugin.java.JavaPlugin;

public final class BoxRejoinListener implements Listener {

    private final JavaPlugin plugin;
    private final BoxService service;

    public BoxRejoinListener(JavaPlugin plugin, BoxService service) {
        this.plugin = plugin;
        this.service = service;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        Player player = event.getPlayer();
        if (WorldName.isBoxWorld(player.getWorld().getName())) {
            service.rememberReturn(player);
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.getServer().getScheduler().runTask(plugin, () -> {
            if (player.isOnline()) {
                service.restoreReturn(player);
            }
        });
    }
}
