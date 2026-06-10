package com.boxsmp.plugin.command;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.box.BoxService;
import com.boxsmp.plugin.box.BoxStore;
import com.boxsmp.plugin.config.Messages;
import com.boxsmp.plugin.region.BypassService;
import com.boxsmp.plugin.util.PlayerLookup;
import com.boxsmp.plugin.util.Sync;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import revxrsal.commands.annotation.Command;
import revxrsal.commands.annotation.Subcommand;
import revxrsal.commands.bukkit.actor.BukkitCommandActor;
import revxrsal.commands.bukkit.annotation.CommandPermission;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

@Command("boxadmin")
public final class BoxAdminCommands {

    private final BoxService service;
    private final BoxStore store;
    private final Messages messages;
    private final BypassService bypass;
    private final Sync sync;
    private final Runnable onReload;

    public BoxAdminCommands(BoxService service, BoxStore store, Messages messages, BypassService bypass, Sync sync, Runnable onReload) {
        this.service = service;
        this.store = store;
        this.messages = messages;
        this.bypass = bypass;
        this.sync = sync;
        this.onReload = onReload;
    }

    @Subcommand("reload")
    @CommandPermission("boxsmp.admin.reload")
    public void reload(BukkitCommandActor actor) {
        onReload.run();
        messages.send(actor.sender(), "general.reloaded");
    }

    @Subcommand("bypass")
    @CommandPermission("boxsmp.admin.bypass")
    public void bypass(Player player) {
        boolean on = bypass.toggle(player.getUniqueId());
        messages.send(player, on ? "admin.bypass-on" : "admin.bypass-off");
    }

    @Subcommand("expand")
    @CommandPermission("boxsmp.admin.expand")
    public void expand(BukkitCommandActor actor, @PlayerNames String target, int blocks) {
        resolveBox(actor.sender(), target, box -> {
            service.adminSetLevel(box, box.level() + Math.max(1, blocks / 2));
            messages.send(actor.sender(), "admin.expanded", "team", box.name(), "blocks", blocks);
        });
    }

    @Subcommand("collapse")
    @CommandPermission("boxsmp.admin.collapse")
    public void collapse(BukkitCommandActor actor, @PlayerNames String target, int blocks) {
        resolveBox(actor.sender(), target, box -> {
            service.adminSetLevel(box, Math.max(1, box.level() - Math.max(1, blocks / 2)));
            messages.send(actor.sender(), "admin.collapsed", "team", box.name(), "blocks", blocks);
        });
    }

    @Subcommand("delete")
    @CommandPermission("boxsmp.admin.delete")
    public void delete(BukkitCommandActor actor, @PlayerNames String target) {
        resolveBox(actor.sender(), target, box -> {
            service.adminDelete(box);
            messages.send(actor.sender(), "admin.deleted", "team", box.name());
        });
    }

    @Subcommand("reset")
    @CommandPermission("boxsmp.admin.reset")
    public void reset(BukkitCommandActor actor, @PlayerNames String target) {
        resolveBox(actor.sender(), target, box -> {
            service.adminReset(box);
            messages.send(actor.sender(), "admin.reset", "team", box.name());
        });
    }

    @Subcommand("info")
    @CommandPermission("boxsmp.admin.info")
    public void info(BukkitCommandActor actor, @PlayerNames String target) {
        resolveBox(actor.sender(), target, box -> sendInfo(actor.sender(), box));
    }

    @Subcommand("tp")
    @CommandPermission("boxsmp.admin.tp")
    public void tp(Player player, @PlayerNames String target) {
        resolveBox(player, target, box -> service.teleportTo(player, box));
    }

    private void sendInfo(CommandSender sender, Box box) {
        int rank = store.rankOf(box.id());
        messages.send(
                sender, "admin.info",
                "name", box.name(),
                "owner", PlayerLookup.nameOf(box.owner()),
                "level", box.level(),
                "size", box.sizeLabel(),
                "members", box.memberCount(),
                "bans", box.bans().size(),
                "rank", rank
        );
    }

    private void resolveBox(CommandSender sender, String targetName, Consumer<Box> action) {
        sync.accept(PlayerLookup.resolve(targetName), opt -> {
            Optional<Box> box = opt.flatMap(store::boxOf);
            if (box.isEmpty()) {
                messages.send(sender, "admin.box-not-found", "target", targetName);
                return;
            }
            action.accept(box.get());
        });
    }
}
