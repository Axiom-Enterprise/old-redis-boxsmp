package com.boxsmp.plugin.gui.menu;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.Menu;
import com.boxsmp.plugin.util.PlayerLookup;
import org.bukkit.Bukkit;

import java.util.Map;
import java.util.Optional;

public final class InfoMenu extends Menu {

    private final Menu parent;

    public InfoMenu(GuiContext ctx, Menu parent) {
        super(ctx, "info");
        this.parent = parent;
    }

    @Override
    protected void redraw() {
        clear();
        drawBorder();
        drawBack(parent);

        Optional<Box> boxOpt = ctx.boxService().store().boxOf(viewer().getUniqueId());
        if (boxOpt.isEmpty()) {
            return;
        }
        Box box = boxOpt.get();
        int rank = ctx.boxService().store().rankOf(box.id());

        Map<String, Object> ph = Map.of(
                "size", box.sizeLabel(),
                "level", box.level(),
                "blocks", box.blocks(),
                "owner", PlayerLookup.nameOf(box.owner()),
                "rank", rank,
                "bans", box.bans().size());

        icon("size", ph);
        icon("level", ph);
        icon("blocks", ph);
        icon("owner", ph, Bukkit.getOfflinePlayer(box.owner()));
        icon("rank", ph);
        icon("bans", ph);
    }
}
