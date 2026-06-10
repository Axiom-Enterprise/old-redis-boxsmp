package com.boxsmp.plugin.gui.menu;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.Menu;

import java.util.Map;
import java.util.Optional;

public final class ExitMenu extends Menu {

    private final Menu parent;

    public ExitMenu(GuiContext ctx, Menu parent) {
        super(ctx, "exit");
        this.parent = parent;
    }

    @Override
    protected void redraw() {
        clear();
        drawBorder();
        drawBack(parent);

        Optional<Box> boxOpt = ctx.boxService().store().boxOf(viewer().getUniqueId());
        boolean owner = boxOpt.isPresent() && boxOpt.get().isOwner(viewer().getUniqueId());

        icon(owner ? "question-owner" : "question-member", Map.of());

        button("yes", Map.of(), (player, e) -> {
            player.closeInventory();
            if (owner) {
                ctx.boxService().disband(player);
            } else {
                ctx.boxService().leave(player);
            }
        });
        button("no", Map.of(), (player, e) -> navigate(player, parent));
    }
}
