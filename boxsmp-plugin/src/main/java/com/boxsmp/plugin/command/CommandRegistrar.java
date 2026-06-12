package com.boxsmp.plugin.command;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.box.BoxMember;
import com.boxsmp.plugin.box.BoxService;
import com.boxsmp.plugin.box.BoxStore;
import com.boxsmp.plugin.config.Messages;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.invite.InviteService;
import com.boxsmp.plugin.region.BypassService;
import com.boxsmp.plugin.region.SpawnService;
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

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Builds the Lamp command engine, registers dynamic tab-completion providers,
 * and wires up every command class.
 */
public final class CommandRegistrar {

    private CommandRegistrar() {
    }

    public static void register(JavaPlugin plugin, BoxService service, BoxStore store, Messages messages,
                                GuiContext gui, BypassService bypass, InviteService invites,
                                SpawnService spawns, Sync sync, Runnable onReload) {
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
        lamp.register(new SpawnCommands(spawns, messages));
    }

    private static Collection<String> onlineNames() {
        List<String> names = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            names.add(player.getName());
        }
        return names;
    }

    private static Collection<String> memberNames(ExecutionContext<BukkitCommandActor> context, BoxStore store) {
        Player player = playerOf(context);
        if (player == null) {
            return List.of();
        }
        Optional<Box> box = store.ownerBox(player.getUniqueId());
        if (box.isEmpty()) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        for (BoxMember member : box.get().members()) {
            if (!member.isOwner()) {
                names.add(PlayerLookup.nameOf(member.playerId()));
            }
        }
        return names;
    }

    private static Collection<String> bannedNames(ExecutionContext<BukkitCommandActor> context, BoxStore store) {
        Player player = playerOf(context);
        if (player == null) {
            return List.of();
        }
        Optional<Box> box = store.ownerBox(player.getUniqueId());
        if (box.isEmpty()) {
            return List.of();
        }
        List<String> names = new ArrayList<>();
        for (UUID banned : box.get().bans()) {
            names.add(PlayerLookup.nameOf(banned));
        }
        return names;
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
