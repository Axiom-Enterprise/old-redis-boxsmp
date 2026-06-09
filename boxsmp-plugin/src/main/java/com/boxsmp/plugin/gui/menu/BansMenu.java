package com.boxsmp.plugin.gui.menu;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.ItemBuilder;
import com.boxsmp.plugin.gui.Menu;
import com.boxsmp.plugin.util.PlayerLookup;
import org.bukkit.Bukkit;
import org.bukkit.Material;

import java.util.Optional;
import java.util.UUID;

public final class BansMenu extends Menu {

    private final Menu parent;

    public BansMenu(GuiContext ctx, Menu parent) {
        super(ctx, 6, "&8» &bBan");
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
        boolean owner = box.isOwner(viewer().getUniqueId());

        int index = 0;
        for (UUID banned : box.bans()) {
            int row = 1 + index / 7;
            int col = 1 + index % 7;
            index++;
            if (row > rows - 2) {
                break;
            }
            int slot = row * 9 + col;
            ItemBuilder head = ItemBuilder.of(Material.PLAYER_HEAD)
                    .head(Bukkit.getOfflinePlayer(banned))
                    .name("&c" + PlayerLookup.nameOf(banned))
                    .lore(owner ? "&aClicca per gestire" : " ");
            if (owner) {
                set(slot, head.build(),
                        (player, e) -> new BanActionMenu(ctx, this, banned).open(player));
            } else {
                display(slot, head.build());
            }
        }
    }
}
