package com.boxsmp.plugin.gui.menu;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.box.BoxDimensions;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.ItemBuilder;
import com.boxsmp.plugin.gui.Menu;
import org.bukkit.Material;

import java.util.Optional;

public final class ExpandMenu extends Menu {

    private final Menu parent;

    public ExpandMenu(GuiContext ctx, Menu parent) {
        super(ctx, 3, "&8» &aEspandi");
        this.parent = parent;
    }

    @Override
    protected void redraw() {
        clear();
        drawBorder();
        drawBack(parent);

        Optional<Box> boxOpt = ctx.boxService().store().ownerBox(viewer().getUniqueId());
        if (boxOpt.isEmpty()) {
            display(center(1), ItemBuilder.of(Material.BARRIER).name("&cNon sei owner di una box").build());
            return;
        }
        Box box = boxOpt.get();
        if (!BoxDimensions.canGrow(box.level())) {
            display(center(1), ItemBuilder.of(Material.BARRIER).name("&cDimensione massima raggiunta")
                    .lore("&7202x202 (livello 100)").build());
            return;
        }
        double cost = ctx.boxService().config().expansionCost(box.level());
        int nextSide = BoxDimensions.sideForLevel(box.level() + 1);
        set(center(1), ItemBuilder.of(Material.EMERALD_BLOCK)
                        .name("&aEspandi la BOX")
                        .lore("&7Attuale: &e" + box.sizeLabel() + " &7(lvl " + box.level() + ")",
                                "&7Prossimo: &e" + nextSide + "x" + nextSide + " &7(lvl " + (box.level() + 1) + ")",
                                "&7Prezzo: &e" + ctx.boxService().economy().format(cost),
                                "",
                                "&eClicca per espandere").build(),
                (player, e) -> {
                    ctx.boxService().expand(player);
                    open(player);
                });
    }
}
