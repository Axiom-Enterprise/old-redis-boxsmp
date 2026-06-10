package com.boxsmp.plugin.gui.menu;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.config.GuiItem;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.Menu;
import com.boxsmp.plugin.util.PlayerLookup;
import org.bukkit.Bukkit;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class BansMenu extends Menu {

    private final Menu parent;

    public BansMenu(GuiContext ctx, Menu parent) {
        super(ctx, "bans");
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

        GuiItem icon = layout.item("ban-icon");
        String manageHint = layout.string("manage-hint", "&aClick to manage");
        String emptyHint = layout.string("empty-hint", " ");

        int index = 0;
        for (UUID banned : box.bans()) {
            int row = 1 + index / 7;
            int col = 1 + index % 7;
            index++;
            if (row > rows - 2) {
                break;
            }
            int slot = row * 9 + col;
            Map<String, Object> ph = Map.of(
                    "player", PlayerLookup.nameOf(banned),
                    "hint", owner ? manageHint : emptyHint);
            if (owner) {
                set(slot, icon.build(ph, Bukkit.getOfflinePlayer(banned)),
                        (player, e) -> navigate(player, new BanActionMenu(ctx, this, banned)));
            } else {
                display(slot, icon.build(ph, Bukkit.getOfflinePlayer(banned)));
            }
        }
    }
}
