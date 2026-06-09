package com.boxsmp.plugin.gui.menu;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.ItemBuilder;
import com.boxsmp.plugin.gui.Menu;
import com.boxsmp.plugin.util.PlayerLookup;
import org.bukkit.Bukkit;
import org.bukkit.Material;

import java.util.List;
import java.util.Optional;

public final class LeaderboardMenu extends Menu {

    private final Menu parent;

    public LeaderboardMenu(GuiContext ctx, Menu parent) {
        super(ctx, 6, "&8» &6Classifica");
        this.parent = parent;
    }

    @Override
    protected void redraw() {
        clear();
        drawBorder();
        drawBack(parent);

        List<Box> top = ctx.boxService().store().leaderboard(ctx.boxService().config().leaderboardSize());
        for (int i = 0; i < top.size(); i++) {
            Box box = top.get(i);
            int slot = 10 + i + (i / 7) * 2;
            display(slot, ItemBuilder.of(Material.PLAYER_HEAD)
                    .head(Bukkit.getOfflinePlayer(box.owner()))
                    .name("&e#" + (i + 1) + " &b" + box.name())
                    .lore("&7Owner: &e" + PlayerLookup.nameOf(box.owner()),
                            "&7Livello: &e" + box.level(),
                            "&7Size: &e" + box.sizeLabel()).build());
        }

        Optional<Box> own = ctx.boxService().store().boxOf(viewer().getUniqueId());
        own.ifPresent(box -> {
            int rank = ctx.boxService().store().rankOf(box.id());
            display(49, ItemBuilder.of(Material.PLAYER_HEAD)
                    .head(Bukkit.getOfflinePlayer(box.owner()))
                    .name("&aLa tua BOX")
                    .lore("&7" + box.name(),
                            "&7Posizione: &e#" + rank,
                            "&7Livello: &e" + box.level()).build());
        });
    }
}
