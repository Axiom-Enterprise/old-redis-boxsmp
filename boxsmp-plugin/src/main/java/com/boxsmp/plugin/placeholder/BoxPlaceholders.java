package com.boxsmp.plugin.placeholder;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.box.BoxDimensions;
import com.boxsmp.api.geometry.BoxHome;
import com.boxsmp.plugin.box.BoxStore;
import com.boxsmp.plugin.config.PluginConfig;
import com.boxsmp.plugin.economy.EconomyHook;
import com.boxsmp.plugin.util.PlayerLookup;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.Optional;

public final class BoxPlaceholders extends PlaceholderExpansion {

    private final BoxStore store;
    private final PluginConfig config;
    private final EconomyHook economy;
    private final String version;

    public BoxPlaceholders(BoxStore store, PluginConfig config, EconomyHook economy, String version) {
        this.store = store;
        this.config = config;
        this.economy = economy;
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
        String key = params.toLowerCase(java.util.Locale.ROOT);

        // Server-wide placeholders that don't need a box.
        switch (key) {
            case "total_boxes" -> {
                return String.valueOf(store.size());
            }
            case "max_level" -> {
                return String.valueOf(config.expansionMaxLevel());
            }
            case "max_chunks" -> {
                return String.valueOf(config.expansionMaxChunks());
            }
            default -> {
                // fall through to box-scoped resolution
            }
        }

        Optional<Box> boxOpt = store.boxOf(player.getUniqueId());
        if (key.equals("has_box")) {
            return boxOpt.isPresent() ? "true" : "false";
        }
        if (boxOpt.isEmpty()) {
            return "";
        }
        Box box = boxOpt.get();
        int side = box.side();
        int chunks = BoxDimensions.chunksForSide(side);
        boolean canExpand = box.level() < config.expansionMaxLevel()
                && BoxDimensions.chunksForSide(BoxDimensions.sideForLevel(box.level() + 1,
                config.expansionBaseSide(), config.expansionStep(), config.expansionMaxLevel()))
                <= config.expansionMaxChunks();

        return switch (key) {
            case "level" -> String.valueOf(box.level());
            case "size" -> box.sizeLabel();
            case "side" -> String.valueOf(side);
            case "blocks" -> String.valueOf(box.blocks());
            case "chunks" -> String.valueOf(chunks);
            case "name" -> box.name();
            case "owner" -> PlayerLookup.nameOf(box.owner());
            case "is_owner" -> String.valueOf(box.isOwner(player.getUniqueId()));
            case "role" -> box.member(player.getUniqueId()).map(m -> m.role().name()).orElse("");
            case "rank" -> String.valueOf(store.rankOf(box.id()));
            case "members" -> String.valueOf(box.memberCount());
            case "bans" -> String.valueOf(box.bans().size());
            case "world" -> box.world();
            case "center_x" -> String.valueOf(box.centerX());
            case "center_z" -> String.valueOf(box.centerZ());
            case "home_x" -> homeCoord(box, BoxHome::x);
            case "home_y" -> homeCoord(box, BoxHome::y);
            case "home_z" -> homeCoord(box, BoxHome::z);
            case "created" -> box.createdAt().toString();
            case "can_expand" -> String.valueOf(canExpand);
            case "max_level" -> String.valueOf(config.expansionMaxLevel());
            case "max_chunks" -> String.valueOf(config.expansionMaxChunks());
            case "next_cost", "expansion_cost" -> formatCost(config.expansionCost(box.level()));
            default -> null;
        };
    }

    private String homeCoord(Box box, java.util.function.ToDoubleFunction<BoxHome> coord) {
        Optional<BoxHome> home = box.home();
        return home.isPresent() ? String.valueOf((int) coord.applyAsDouble(home.get())) : "";
    }

    private String formatCost(double cost) {
        if (economy != null && economy.available()) {
            return economy.format(cost);
        }
        return String.valueOf((long) cost);
    }
}
