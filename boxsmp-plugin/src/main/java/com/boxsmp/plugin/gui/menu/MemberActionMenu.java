package com.boxsmp.plugin.gui.menu;

import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.ItemBuilder;
import com.boxsmp.plugin.gui.Menu;
import com.boxsmp.plugin.util.PlayerLookup;
import org.bukkit.Bukkit;
import org.bukkit.Material;

import java.util.UUID;

public final class MemberActionMenu extends Menu {

    private final Menu parent;
    private final UUID target;

    public MemberActionMenu(GuiContext ctx, Menu parent, UUID target) {
        super(ctx, 3, "&8» &bGestisci membro");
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
                .name("&e" + PlayerLookup.nameOf(target)).build());

        set(11, ItemBuilder.of(Material.RED_WOOL).name("&cRIMUOVI")
                        .lore("&7Rimuovi questo giocatore dalla box.").build(),
                (player, e) -> {
                    ctx.boxService().removeMember(player, target);
                    parent.open(player);
                });

        set(15, ItemBuilder.of(Material.LIME_WOOL).name("&aTIENI")
                        .lore("&7Mantieni questo giocatore nella box.").build(),
                (player, e) -> {
                    ctx.messages().send(player, "team.kept", "player", PlayerLookup.nameOf(target));
                    parent.open(player);
                });
    }
}
