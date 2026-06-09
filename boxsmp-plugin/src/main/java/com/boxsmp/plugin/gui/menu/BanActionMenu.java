package com.boxsmp.plugin.gui.menu;

import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.ItemBuilder;
import com.boxsmp.plugin.gui.Menu;
import com.boxsmp.plugin.util.PlayerLookup;
import org.bukkit.Bukkit;
import org.bukkit.Material;

import java.util.UUID;

public final class BanActionMenu extends Menu {

    private final Menu parent;
    private final UUID target;

    public BanActionMenu(GuiContext ctx, Menu parent, UUID target) {
        super(ctx, 3, "&8» &bGestisci ban");
        this.parent = parent;
        this.target = target;
    }

    @Override
    protected void redraw() {
        clear();
        drawBorder();
        drawBack(parent);

        display(4, ItemBuilder.of(Material.PLAYER_HEAD)
                .head(Bukkit.getOfflinePlayer(target))
                .name("&c" + PlayerLookup.nameOf(target)).build());

        set(11, ItemBuilder.of(Material.LIME_WOOL).name("&aSBANNA")
                        .lore("&7Rimuovi il ban di questo giocatore.").build(),
                (player, e) -> {
                    ctx.boxService().unban(player, target);
                    parent.open(player);
                });

        set(15, ItemBuilder.of(Material.RED_WOOL).name("&cTIENI BANNATO")
                        .lore("&7Mantieni il giocatore bannato.").build(),
                (player, e) -> parent.open(player));
    }
}
