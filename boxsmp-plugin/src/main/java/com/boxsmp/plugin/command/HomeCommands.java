package com.boxsmp.plugin.command;

import com.boxsmp.plugin.box.BoxService;
import org.bukkit.entity.Player;
import revxrsal.commands.annotation.Command;
import revxrsal.commands.bukkit.annotation.CommandPermission;

public final class HomeCommands {

    private final BoxService service;

    public HomeCommands(BoxService service) {
        this.service = service;
    }

    @Command("sethome")
    @CommandPermission("boxsmp.use")
    public void setHome(Player player) {
        service.setHome(player);
    }

    @Command("home")
    @CommandPermission("boxsmp.use")
    public void home(Player player) {
        service.home(player);
    }
}
