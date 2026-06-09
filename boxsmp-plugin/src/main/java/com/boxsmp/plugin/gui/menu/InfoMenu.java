package com.boxsmp.plugin.gui.menu;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.ItemBuilder;
import com.boxsmp.plugin.gui.Menu;
import com.boxsmp.plugin.util.PlayerLookup;
import org.bukkit.Material;

import java.util.Optional;

public final class InfoMenu extends Menu {

    private final Menu parent;

    public InfoMenu(GuiContext ctx, Menu parent) {
        super(ctx, 6, "&8» &bInfo");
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

        display(20, ItemBuilder.of(Material.MAP).name("&bSize Box")
                .lore("&e" + box.sizeLabel()).build());
        display(22, ItemBuilder.of(Material.EXPERIENCE_BOTTLE).name("&bLivello Box")
                .lore("&e" + box.level()).build());
        display(24, ItemBuilder.of(Material.CHEST).name("&bBlocchi totali")
                .lore("&e" + box.blocks()).build());

        display(29, ItemBuilder.of(Material.PLAYER_HEAD).name("&bOwner Box")
                .lore("&e" + PlayerLookup.nameOf(box.owner())).build());
        display(31, ItemBuilder.of(Material.GOLD_INGOT).name("&bPosizione in Classifica")
                .lore("&e#" + rank).build());
        display(33, ItemBuilder.of(Material.IRON_BARS).name("&bBan totali")
                .lore("&e" + box.bans().size()).build());
    }
}
