package com.boxsmp.plugin.util;

import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class PlayerLookup {

    private PlayerLookup() {
    }

    public static CompletableFuture<Optional<UUID>> resolve(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return CompletableFuture.completedFuture(Optional.of(online.getUniqueId()));
        }
        return CompletableFuture.supplyAsync(() -> {
            var offline = Bukkit.getOfflinePlayer(name);
            return offline.hasPlayedBefore() || offline.isOnline()
                    ? Optional.of(offline.getUniqueId())
                    : Optional.<UUID>empty();
        });
    }

    public static String nameOf(UUID id) {
        var offline = Bukkit.getOfflinePlayer(id);
        return offline.getName() != null ? offline.getName() : id.toString().substring(0, 8);
    }
}
