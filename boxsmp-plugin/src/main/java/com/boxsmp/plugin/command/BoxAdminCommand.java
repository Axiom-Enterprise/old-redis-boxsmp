package com.boxsmp.plugin.command;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.box.BoxService;
import com.boxsmp.plugin.box.BoxStore;
import com.boxsmp.plugin.config.Messages;
import com.boxsmp.plugin.region.BypassService;
import com.boxsmp.plugin.util.PlayerLookup;
import com.boxsmp.plugin.util.Sync;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

public final class BoxAdminCommand implements TabExecutor {

    private static final List<String> SUBS = List.of("expand", "collapse", "delete", "reset",
            "info", "bypass", "tp", "reload");

    private final BoxService service;
    private final BoxStore store;
    private final Messages messages;
    private final BypassService bypass;
    private final Sync sync;
    private final Runnable onReload;

    public BoxAdminCommand(BoxService service, BoxStore store, Messages messages,
                           BypassService bypass, Sync sync, Runnable onReload) {
        this.service = service;
        this.store = store;
        this.messages = messages;
        this.bypass = bypass;
        this.sync = sync;
        this.onReload = onReload;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command,
                             @NotNull String label, @NotNull String[] args) {
        if (args.length == 0) {
            messages.send(sender, "admin.usage");
            return true;
        }
        String sub = args[0].toLowerCase();
        if (!sender.hasPermission("boxsmp.admin." + sub) && !sender.hasPermission("boxsmp.admin")) {
            messages.send(sender, "general.no-permission");
            return true;
        }
        switch (sub) {
            case "reload" -> {
                onReload.run();
                messages.send(sender, "general.reloaded");
            }
            case "bypass" -> {
                if (sender instanceof Player player) {
                    boolean on = bypass.toggle(player.getUniqueId());
                    messages.send(sender, on ? "admin.bypass-on" : "admin.bypass-off");
                } else {
                    messages.send(sender, "general.player-only");
                }
            }
            case "expand" -> withBlocks(sender, args, (box, n) -> {
                service.adminSetLevel(box, box.level() + Math.max(1, n / 2));
                messages.send(sender, "admin.expanded", "team", box.name(), "blocks", n);
            });
            case "collapse" -> withBlocks(sender, args, (box, n) -> {
                service.adminSetLevel(box, Math.max(1, box.level() - Math.max(1, n / 2)));
                messages.send(sender, "admin.collapsed", "team", box.name(), "blocks", n);
            });
            case "delete" -> withBox(sender, args, box -> {
                service.adminDelete(box);
                messages.send(sender, "admin.deleted", "team", box.name());
            });
            case "reset" -> withBox(sender, args, box -> {
                service.adminReset(box);
                messages.send(sender, "admin.reset", "team", box.name());
            });
            case "info" -> withBox(sender, args, box -> sendInfo(sender, box));
            case "tp" -> {
                if (!(sender instanceof Player player)) {
                    messages.send(sender, "general.player-only");
                } else {
                    withBox(sender, args, box -> player.teleport(service.centerLocation(box)));
                }
            }
            default -> messages.send(sender, "admin.usage");
        }
        return true;
    }

    private void sendInfo(CommandSender sender, Box box) {
        int rank = store.rankOf(box.id());
        messages.send(sender, "admin.info",
                "name", box.name(),
                "owner", PlayerLookup.nameOf(box.owner()),
                "level", box.level(),
                "size", box.sizeLabel(),
                "members", box.memberCount(),
                "bans", box.bans().size(),
                "rank", rank);
    }

    private void withBox(CommandSender sender, String[] args, Consumer<Box> action) {
        if (args.length < 2) {
            messages.send(sender, "admin.usage");
            return;
        }
        resolveBox(sender, args[1], action);
    }

    private void withBlocks(CommandSender sender, String[] args, java.util.function.BiConsumer<Box, Integer> action) {
        if (args.length < 3) {
            messages.send(sender, "admin.usage");
            return;
        }
        int n;
        try {
            n = Integer.parseInt(args[2]);
        } catch (NumberFormatException ex) {
            messages.send(sender, "admin.usage");
            return;
        }
        resolveBox(sender, args[1], box -> action.accept(box, n));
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

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command,
                                      @NotNull String label, @NotNull String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase();
            return SUBS.stream().filter(s -> s.startsWith(prefix)).toList();
        }
        return List.of();
    }
}
