package com.boxsmp.plugin.gui.menu;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.ItemBuilder;
import com.boxsmp.plugin.gui.Menu;
import org.bukkit.Material;

import java.util.Optional;

public final class ExitMenu extends Menu {

    private final Menu parent;

    public ExitMenu(GuiContext ctx, Menu parent) {
        super(ctx, 3, "&8» &cEsci");
        this.parent = parent;
    }

    @Override
    protected void redraw() {
        clear();
        drawBorder();
        drawBack(parent);

        Optional<Box> boxOpt = ctx.boxService().store().boxOf(viewer().getUniqueId());
        boolean owner = boxOpt.isPresent() && boxOpt.get().isOwner(viewer().getUniqueId());

        String question = owner ? "&cVuoi uscire ed ELIMINARE la BOX?" : "&cVuoi uscire dalla BOX?";
        display(center(0), ItemBuilder.of(Material.PAPER).name(question).build());

        set(11, ItemBuilder.of(Material.LIME_WOOL).name("&aSI").build(),
                (player, e) -> {
                    player.closeInventory();
                    if (owner) {
                        ctx.boxService().disband(player);
                    } else {
                        ctx.boxService().leave(player);
                    }
                });

        set(15, ItemBuilder.of(Material.RED_WOOL).name("&cNO").build(),
                (player, e) -> parent.open(player));
    }
}
