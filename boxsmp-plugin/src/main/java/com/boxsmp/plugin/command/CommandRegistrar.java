package com.boxsmp.plugin.command;

import com.boxsmp.plugin.box.BoxService;
import com.boxsmp.plugin.box.BoxStore;
import com.boxsmp.plugin.config.Messages;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.invite.InviteService;
import com.boxsmp.plugin.region.BypassService;
import com.boxsmp.plugin.util.PlayerLookup;
import com.boxsmp.plugin.util.Sync;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import revxrsal.commands.Lamp;
import revxrsal.commands.bukkit.BukkitLamp;
import revxrsal.commands.bukkit.actor.BukkitCommandActor;
import revxrsal.commands.node.ExecutionContext;

import java.util.Collection;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Builds the Lamp command engine, registers dynamic tab-completion providers,
 * and wires up every command class.
 */
public final class CommandRegistrar {

    private CommandRegistrar() {
    }

    public static void register(JavaPlugin plugin, BoxService service, BoxStore store, Messages messages,
                                GuiContext gui, BypassService bypass, InviteService invites,
                                Sync sync, Runnable onReload) {
        Lamp<BukkitCommandActor> lamp = BukkitLamp.builder(plugin)
                .suggestionProviders(providers -> {
                    providers.addProviderForAnnotation(PlayerNames.class,
                            annotation -> context -> onlineNames());
                    providers.addProviderForAnnotation(MemberNames.class,
                            annotation -> context -> memberNames(context, store));
                    providers.addProviderForAnnotation(BannedNames.class,
                            annotation -> context -> bannedNames(context, store));
                    providers.addProviderForAnnotation(InviteNames.class,
                            annotation -> context -> inviteNames(context, invites));
                })
                .build();

        lamp.register(new BoxCommands(service, messages, gui));
        lamp.register(new BoxAdminCommands(service, store, messages, bypass, sync, onReload));
        lamp.register(new HomeCommands(service));
    }

    private static Collection<String> onlineNames() {
        return Bukkit.getOnlinePlayers().stream().map(Player::getName).collect(Collectors.toList());
    }

    private static Collection<String> memberNames(ExecutionContext<BukkitCommandActor> context, BoxStore store) {
        Player player = playerOf(context);
        if (player == null) {
            return List.of();
        }
        return store.ownerBox(player.getUniqueId())
                .map(box -> box.members().stream()
                        .filter(member -> !member.isOwner())
                        .map(member -> PlayerLookup.nameOf(member.playerId()))
                        .collect(Collectors.toList()))
                .orElseGet(List::of);
    }

    private static Collection<String> bannedNames(ExecutionContext<BukkitCommandActor> context, BoxStore store) {
        Player player = playerOf(context);
        if (player == null) {
            return List.of();
        }
        return store.ownerBox(player.getUniqueId())
                .map(box -> box.bans().stream()
                        .map(PlayerLookup::nameOf)
                        .collect(Collectors.toList()))
                .orElseGet(List::of);
    }

    private static Collection<String> inviteNames(ExecutionContext<BukkitCommandActor> context, InviteService invites) {
        Player player = playerOf(context);
        if (player == null) {
            return List.of();
        }
        return invites.pendingNames(player.getUniqueId());
    }

    private static Player playerOf(ExecutionContext<BukkitCommandActor> context) {
        CommandSender sender = context.actor().sender();
        return sender instanceof Player player ? player : null;
    }
}
