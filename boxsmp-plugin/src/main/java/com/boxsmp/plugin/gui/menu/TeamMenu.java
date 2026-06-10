package com.boxsmp.plugin.gui.menu;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.box.BoxMember;
import com.boxsmp.plugin.config.GuiItem;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.Menu;
import com.boxsmp.plugin.util.PlayerLookup;
import org.bukkit.Bukkit;

import java.util.Map;
import java.util.Optional;

public final class TeamMenu extends Menu {

    private final Menu parent;

    public TeamMenu(GuiContext ctx, Menu parent) {
        super(ctx, "team");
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

        GuiItem icon = layout.item("member-icon");
        String roleOwner = layout.string("role-owner", "&6Owner");
        String roleMember = layout.string("role-member", "&7Member");
        String manageHint = layout.string("manage-hint", "&aClick to manage");
        String emptyHint = layout.string("empty-hint", " ");

        int index = 0;
        for (BoxMember member : box.members()) {
            int slot = contentSlot(index++);
            if (slot < 0) {
                break;
            }
            boolean manageable = viewerIsOwner && !member.isOwner();
            Map<String, Object> ph = Map.of(
                    "player", PlayerLookup.nameOf(member.playerId()),
                    "role", member.isOwner() ? roleOwner : roleMember,
                    "hint", manageable ? manageHint : emptyHint);
            if (manageable) {
                set(slot, icon.build(ph, Bukkit.getOfflinePlayer(member.playerId())),
                        (player, e) -> navigate(player, new MemberActionMenu(ctx, this, member.playerId())));
            } else {
                display(slot, icon.build(ph, Bukkit.getOfflinePlayer(member.playerId())));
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
