package com.boxsmp.plugin.gui.menu;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.config.GuiItem;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.Menu;
import com.boxsmp.plugin.util.PlayerLookup;
import org.bukkit.Bukkit;

import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class LeaderboardMenu extends Menu {

    private final Menu parent;

    public LeaderboardMenu(GuiContext ctx, Menu parent) {
        super(ctx, "leaderboard");
        this.parent = parent;
    }

    @Override
    protected void redraw() {
        clear();
        drawBorder();
        drawBack(parent);

        GuiItem entry = layout.item("entry");
        GuiItem own = layout.item("own");

        List<Box> top = ctx.boxService().store().leaderboard(ctx.boxService().config().leaderboardSize());
        for (int i = 0; i < top.size(); i++) {
            int slot = 10 + i + (i / 7) * 2;
            if (slot == layout.backSlot() || slot == own.slot() || slot >= (rows - 1) * 9) {
                continue;
            }
            Box box = top.get(i);
            Map<String, Object> ph = Map.of(
                    "rank", i + 1,
                    "box_name", box.name(),
                    "owner", PlayerLookup.nameOf(box.owner()),
                    "level", box.level(),
                    "size", box.sizeLabel());
            display(slot, entry.build(ph, Bukkit.getOfflinePlayer(box.owner())));
        }

        Optional<Box> mine = ctx.boxService().store().boxOf(viewer().getUniqueId());
        mine.ifPresent(box -> {
            int rank = ctx.boxService().store().rankOf(box.id());
            Map<String, Object> ph = Map.of(
                    "box_name", box.name(),
                    "rank", rank,
                    "level", box.level(),
                    "size", box.sizeLabel(),
                    "owner", PlayerLookup.nameOf(box.owner()));
            display(own.slot(), own.build(ph, Bukkit.getOfflinePlayer(box.owner())));
        });
    }
}
