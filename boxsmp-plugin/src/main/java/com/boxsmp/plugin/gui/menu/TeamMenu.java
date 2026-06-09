package com.boxsmp.plugin.gui.menu;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.box.BoxMember;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.ItemBuilder;
import com.boxsmp.plugin.gui.Menu;
import com.boxsmp.plugin.util.PlayerLookup;
import org.bukkit.Bukkit;
import org.bukkit.Material;

import java.util.Optional;

public final class TeamMenu extends Menu {

    private final Menu parent;

    public TeamMenu(GuiContext ctx, Menu parent) {
        super(ctx, 6, "&8» &bTeam");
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
        boolean viewerIsOwner = box.isOwner(viewer().getUniqueId());

        int index = 0;
        for (BoxMember member : box.members()) {
            int slot = contentSlot(index++);
            if (slot < 0) {
                break;
            }
            String role = member.isOwner() ? "&6Owner della BOX" : "&7Utente della BOX";
            ItemBuilder head = ItemBuilder.of(Material.PLAYER_HEAD)
                    .head(Bukkit.getOfflinePlayer(member.playerId()))
                    .name("&e" + PlayerLookup.nameOf(member.playerId()))
                    .lore("&7Rank: " + role,
                            viewerIsOwner && !member.isOwner() ? "&aClicca per gestire" : " ");
            if (viewerIsOwner && !member.isOwner()) {
                set(slot, head.build(),
                        (player, e) -> new MemberActionMenu(ctx, this, member.playerId()).open(player));
            } else {
                display(slot, head.build());
            }
        }
    }

    private int contentSlot(int index) {
        int row = 1 + index / 7;
        int col = 1 + index % 7;
        if (row > rows - 2) {
            return -1;
        }
        return row * 9 + col;
    }
}
