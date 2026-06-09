package com.boxsmp.plugin.placeholder;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.box.BoxStore;
import com.boxsmp.plugin.util.PlayerLookup;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

public final class BoxPlaceholders extends PlaceholderExpansion {

    private final BoxStore store;
    private final String version;

    public BoxPlaceholders(BoxStore store, String version) {
        this.store = store;
        this.version = version;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "boxsmp";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Carlo Maria Cardí";
    }

    @Override
    public @NotNull String getVersion() {
        return version;
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) {
            return "";
        }
        Optional<Box> boxOpt = store.boxOf(player.getUniqueId());
        if (params.equalsIgnoreCase("has_box")) {
            return boxOpt.isPresent() ? "true" : "false";
        }
        if (boxOpt.isEmpty()) {
            return "";
        }
        Box box = boxOpt.get();
        return switch (params.toLowerCase()) {
            case "level" -> String.valueOf(box.level());
            case "size" -> box.sizeLabel();
            case "blocks" -> String.valueOf(box.blocks());
            case "name" -> box.name();
            case "owner" -> PlayerLookup.nameOf(box.owner());
            case "rank" -> String.valueOf(store.rankOf(box.id()));
            case "members" -> String.valueOf(box.memberCount());
            case "bans" -> String.valueOf(box.bans().size());
            default -> null;
        };
    }
}
