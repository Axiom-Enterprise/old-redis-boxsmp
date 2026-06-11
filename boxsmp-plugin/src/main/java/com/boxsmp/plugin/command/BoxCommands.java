package com.boxsmp.plugin.command;

import com.boxsmp.plugin.box.BoxService;
import com.boxsmp.plugin.config.Messages;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.Menu;
import com.boxsmp.plugin.gui.menu.CreateConfirmMenu;
import com.boxsmp.plugin.gui.menu.ExitMenu;
import com.boxsmp.plugin.gui.menu.ExpandMenu;
import com.boxsmp.plugin.gui.menu.InfoMenu;
import com.boxsmp.plugin.gui.menu.LeaderboardMenu;
import com.boxsmp.plugin.gui.menu.MainMenu;
import com.boxsmp.plugin.gui.menu.TeamMenu;
import org.bukkit.entity.Player;
import revxrsal.commands.annotation.Command;
import revxrsal.commands.annotation.CommandPlaceholder;
import revxrsal.commands.annotation.Optional;
import revxrsal.commands.annotation.Subcommand;
import revxrsal.commands.bukkit.annotation.CommandPermission;

@Command({"box", "boxsmp", "island", "is", "area", "chunk"})
@CommandPermission("boxsmp.use")
public final class BoxCommands {

    private final BoxService service;
    private final Messages messages;
    private final GuiContext gui;

    public BoxCommands(BoxService service, Messages messages, GuiContext gui) {
        this.service = service;
        this.messages = messages;
        this.gui = gui;
    }

    @CommandPlaceholder
    public void open(Player player) {
        rootMenu(player).open(player);
    }

    @Command("rtp")
    @CommandPermission("boxsmp.use")
    public void rtp(Player player) {
        service.teleportToBox(player);
    }

    @Subcommand("invite")
    public void invite(Player player, @PlayerNames String target) {
        service.invite(player, target);
    }

    @Subcommand("accept")
    public void accept(Player player, @InviteNames String team) {
        service.acceptInvite(player, team);
    }

    @Subcommand("refuse")
    public void refuse(Player player, @InviteNames String team) {
        service.refuseInvite(player, team);
    }

    @Subcommand("transfer")
    public void transfer(Player player, @MemberNames String target) {
        service.transfer(player, target);
    }

    @Subcommand("ban")
    public void ban(Player player, @PlayerNames String target) {
        service.ban(player, target);
    }

    @Subcommand("unban")
    public void unban(Player player, @BannedNames String target) {
        service.unbanByName(player, target);
    }

    @Subcommand({"disband", "leave"})
    public void exit(Player player) {
        ifMember(player, () -> new ExitMenu(gui, new MainMenu(gui)).open(player));
    }

    @Subcommand({"expand", "upgrade"})
    public void expand(Player player) {
        ifMember(player, () -> new ExpandMenu(gui, new MainMenu(gui)).open(player));
    }

    @Subcommand("size")
    public void size(Player player) {
        ifMember(player, () -> new InfoMenu(gui, new MainMenu(gui)).open(player));
    }

    @Subcommand("team")
    public void team(Player player) {
        ifMember(player, () -> new TeamMenu(gui, new MainMenu(gui)).open(player));
    }

    @Subcommand("sethome")
    public void setHome(Player player) {
        service.setHome(player);
    }

    @Subcommand("home")
    public void home(Player player) {
        service.home(player);
    }

    @Subcommand({"teleport", "tp"})
    public void teleport(Player player) {
        service.teleportToBox(player);
    }

    @Subcommand("go")
    public void go(Player player) {
        service.go(player);
    }

    @Subcommand("spawn")
    public void spawn(Player player) {
        service.spawn(player);
    }

    @Subcommand("setspawn")
    @CommandPermission("boxsmp.admin.setspawn")
    public void setSpawn(Player player) {
        service.setServerSpawn(player);
    }

    @Subcommand("level")
    public void level(Player player) {
        var box = service.store().boxOf(player.getUniqueId());
        if (box.isEmpty()) {
            messages.send(player, "box.none");
            return;
        }
        messages.send(player, "box.level", "level", box.get().level());
        messages.send(player, "box.size", "size", box.get().sizeLabel(), "blocks", box.get().blocks());
    }

    @Subcommand({"top", "classifica", "leaderboard"})
    public void top(Player player) {
        new LeaderboardMenu(gui, rootMenu(player)).open(player);
    }

    @Subcommand("reset")
    public void reset(Player player, @Optional String confirm) {
        if ("confirm".equalsIgnoreCase(confirm)) {
            service.resetConfirm(player);
        } else {
            service.reset(player);
        }
    }

    private Menu rootMenu(Player player) {
        return service.store().hasBox(player.getUniqueId())
                ? new MainMenu(gui)
                : new CreateConfirmMenu(gui);
    }

    private void ifMember(Player player, Runnable action) {
        if (service.store().hasBox(player.getUniqueId())) {
            action.run();
        } else {
            messages.send(player, "box.none");
        }
    }
}
