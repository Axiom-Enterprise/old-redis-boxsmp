package com.boxsmp.plugin.command;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.box.BoxService;
import com.boxsmp.plugin.config.Messages;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.menu.CreateConfirmMenu;
import com.boxsmp.plugin.gui.menu.ExitMenu;
import com.boxsmp.plugin.gui.menu.ExpandMenu;
import com.boxsmp.plugin.gui.menu.InfoMenu;
import com.boxsmp.plugin.gui.menu.LeaderboardMenu;
import com.boxsmp.plugin.gui.menu.MainMenu;
import com.boxsmp.plugin.gui.menu.TeamMenu;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public final class BoxCommand implements TabExecutor {

    private static final List<String> SUBS = List.of("invite", "disband", "leave", "expand", "upgrade",
            "size", "sethome", "home", "team", "ban", "unban", "reset", "teleport", "go", "level",
            "top", "transfer", "accept", "refuse");

    private final BoxService service;
    private final Messages messages;
    private final GuiContext gui;

    public BoxCommand(BoxService service, Messages messages, GuiContext gui) {
        this.service = service;
        this.messages = messages;
        this.gui = gui;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "general.player-only");
            return true;
        }

        if (label.equalsIgnoreCase("classifica") || label.equalsIgnoreCase("leaderboard")) {
            new LeaderboardMenu(gui, new MainMenu(gui)).open(player);
            return true;
        }
        if (label.equalsIgnoreCase("rtp")) {
            service.teleportToBox(player);
            return true;
        }
        if (args.length == 0) {
            openRoot(player);
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "invite" -> {
                if (args.length < 2) {
                    messages.send(player, "invite.usage");
                } else {
                    service.invite(player, args[1]);
                }
            }
            case "accept" -> requireArg(player, args, "&cUsage: /box accept <team>",
                    name -> service.acceptInvite(player, name));
            case "refuse" -> requireArg(player, args, "&cUsage: /box refuse <team>",
                    name -> service.refuseInvite(player, name));
            case "transfer" -> requireArg(player, args, "transfer.usage",
                    name -> service.transfer(player, name));
            case "ban" -> requireArg(player, args, "ban.usage", name -> service.ban(player, name));
            case "unban" -> requireArg(player, args, "ban.usage", name -> service.unbanByName(player, name));
            case "disband", "leave" -> openIfMember(player, () -> new ExitMenu(gui, new MainMenu(gui)).open(player));
            case "expand", "upgrade" -> openIfMember(player, () -> new ExpandMenu(gui, new MainMenu(gui)).open(player));
            case "size" -> openIfMember(player, () -> new InfoMenu(gui, new MainMenu(gui)).open(player));
            case "team" -> openIfMember(player, () -> new TeamMenu(gui, new MainMenu(gui)).open(player));
            case "sethome" -> service.setHome(player);
            case "home" -> service.home(player);
            case "teleport", "go" -> service.teleportToBox(player);
            case "level" -> sendLevel(player);
            case "top" -> new LeaderboardMenu(gui, new MainMenu(gui)).open(player);
            case "reset" -> service.reset(player);
            default -> openRoot(player);
        }
        return true;
    }

    private void openRoot(Player player) {
        if (service.store().hasBox(player.getUniqueId())) {
            new MainMenu(gui).open(player);
        } else {
            new CreateConfirmMenu(gui).open(player);
        }
    }

    private void openIfMember(Player player, Runnable action) {
        if (service.store().hasBox(player.getUniqueId())) {
            action.run();
        } else {
            messages.send(player, "box.none");
        }
    }

    private void sendLevel(Player player) {
        Optional<Box> box = service.store().boxOf(player.getUniqueId());
        if (box.isEmpty()) {
            messages.send(player, "box.none");
            return;
        }
        messages.send(player, "box.level", "level", box.get().level());
        messages.send(player, "box.size", "size", box.get().sizeLabel(), "blocks", box.get().blocks());
    }

    private void requireArg(Player player, String[] args, String usagePath, java.util.function.Consumer<String> action) {
        if (args.length < 2) {
            if (usagePath.startsWith("&")) {
                player.sendMessage(com.boxsmp.plugin.text.Text.of(usagePath));
            } else {
                messages.send(player, usagePath);
            }
            return;
        }
        action.accept(args[1]);
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase();
            return SUBS.stream().filter(s -> s.startsWith(prefix)).toList();
        }
        if (args.length == 2 && Stream.of("invite", "ban", "unban", "transfer").anyMatch(args[0]::equalsIgnoreCase)) {
            return null;
        }
        return List.of();
    }
}
