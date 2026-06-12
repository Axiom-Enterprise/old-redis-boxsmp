package com.boxsmp.plugin.command;

import com.boxsmp.plugin.config.Messages;
import com.boxsmp.plugin.region.SpawnService;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import revxrsal.commands.annotation.Command;
import revxrsal.commands.bukkit.annotation.CommandPermission;

public final class SpawnCommands {

    private final SpawnService spawns;
    private final Messages messages;

    public SpawnCommands(SpawnService spawns, Messages messages) {
        this.spawns = spawns;
        this.messages = messages;
    }

    @Command("setspawn")
    @CommandPermission("boxsmp.admin.setspawn")
    public void setSpawn(Player player) {
        spawns.set(player.getLocation());
        messages.send(player, "spawn.set");
    }

    @Command("spawn")
    @CommandPermission("boxsmp.use")
    public void spawn(Player player) {
        Location target = spawns.get();
        if (target == null) {
            messages.send(player, "spawn.not-set");
            return;
        }
        player.teleport(target);
        messages.send(player, "spawn.teleported");
    }
}
