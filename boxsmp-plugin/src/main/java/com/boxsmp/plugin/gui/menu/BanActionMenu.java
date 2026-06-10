package com.boxsmp.plugin.gui.menu;

import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.Menu;
import com.boxsmp.plugin.util.PlayerLookup;
import org.bukkit.Bukkit;

import java.util.Map;
import java.util.UUID;

public final class BanActionMenu extends Menu {

    private final Menu parent;
    private final UUID target;

    public BanActionMenu(GuiContext ctx, Menu parent, UUID target) {
        super(ctx, "ban-action");
        this.parent = parent;
        this.target = target;
    }

    @Override
    protected void redraw() {
        clear();
        drawBorder();
        drawBack(parent);

        Map<String, Object> ph = Map.of("player", PlayerLookup.nameOf(target));

        icon("head", ph, Bukkit.getOfflinePlayer(target));
        button("unban", ph, (player, e) -> {
            ctx.boxService().unban(player, target);
            navigate(player, parent);
        });
        button("keep", ph, (player, e) -> navigate(player, parent));
    }
}
