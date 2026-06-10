package com.boxsmp.plugin.gui.menu;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.box.BoxDimensions;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.Menu;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.Optional;

public final class ExpandMenu extends Menu {

    private final Menu parent;

    public ExpandMenu(GuiContext ctx, Menu parent) {
        super(ctx, "expand");
        this.parent = parent;
    }

    @Override
    protected void redraw() {
        clear();
        drawBorder();
        drawBack(parent);

        int maxSide = BoxDimensions.sideForLevel(BoxDimensions.MAX_LEVEL);
        Map<String, Object> base = Map.of(
                "max_level", BoxDimensions.MAX_LEVEL,
                "max_size", maxSide + "x" + maxSide);

        Optional<Box> boxOpt = ctx.boxService().store().ownerBox(viewer().getUniqueId());
        if (boxOpt.isEmpty()) {
            icon("not-owner", base);
            return;
        }
        Box box = boxOpt.get();
        if (!BoxDimensions.canGrow(box.level())) {
            icon("maxed", base);
            return;
        }
        double cost = ctx.boxService().config().expansionCost(box.level());
        int nextSide = BoxDimensions.sideForLevel(box.level() + 1);
        Map<String, Object> ph = Map.of(
                "current_size", box.sizeLabel(),
                "current_level", box.level(),
                "next_size", nextSide + "x" + nextSide,
                "next_level", box.level() + 1,
                "cost", ctx.boxService().economy().format(cost),
                "max_level", BoxDimensions.MAX_LEVEL,
                "max_size", maxSide + "x" + maxSide);
        button("expand", ph, (player, e) -> {
            ctx.boxService().expand(player);
            reopen(player);
        });
    }

    private void reopen(Player player) {
        navigate(player, this);
    }
}
