package com.boxsmp.plugin.command;

import com.boxsmp.plugin.box.BoxService;
import com.boxsmp.plugin.config.Messages;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

public final class HomeCommands implements CommandExecutor {

    private final BoxService service;
    private final Messages messages;

    public HomeCommands(BoxService service, Messages messages) {
        this.service = service;
        this.messages = messages;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "general.player-only");
            return true;
        }
        if (command.getName().equalsIgnoreCase("sethome")) {
            service.setHome(player);
        } else {
            service.home(player);
        }
        return true;
    }
}
