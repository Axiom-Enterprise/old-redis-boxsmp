package com.boxsmp.plugin.gui.menu;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.Menu;
import com.boxsmp.plugin.util.PlayerLookup;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.Optional;

public final class MainMenu extends Menu {

    public MainMenu(GuiContext ctx) {
        super(ctx, "main");
    }

    @Override
    protected void redraw() {
        clear();
        drawBorder();

        Optional<Box> boxOpt = ctx.boxService().store().boxOf(viewer().getUniqueId());
        if (boxOpt.isEmpty()) {
            return;
        }
        Box box = boxOpt.get();
        int rank = ctx.boxService().store().rankOf(box.id());

        Map<String, Object> ph = Map.of(
                "box_name", box.name(),
                "owner", PlayerLookup.nameOf(box.owner()),
                "rank", rank);

        icon("head", ph, Bukkit.getOfflinePlayer(box.owner()));

        button("teleport", ph, (player, e) -> {
            player.closeInventory();
            ctx.boxService().teleportToBox(player);
        });
        button("team", ph, (player, e) -> navigate(player, new TeamMenu(ctx, this)));
        button("info", ph, (player, e) -> navigate(player, new InfoMenu(ctx, this)));
        button("ban", ph, (player, e) -> navigate(player, new BansMenu(ctx, this)));
        button("expand", ph, (player, e) -> navigate(player, new ExpandMenu(ctx, this)));
        button("invite", ph, (player, e) -> {
            player.closeInventory();
            ctx.messages().send(player, "invite.usage");
        });
        button("leaderboard", ph, (player, e) -> navigate(player, new LeaderboardMenu(ctx, this)));
        button("exit", ph, (player, e) -> navigate(player, new ExitMenu(ctx, this)));
        button("close", ph, (player, e) -> player.closeInventory());
    }
}
