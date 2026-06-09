package com.boxsmp.plugin.gui.menu;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.ItemBuilder;
import com.boxsmp.plugin.gui.Menu;
import com.boxsmp.plugin.util.PlayerLookup;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.util.Optional;

public final class MainMenu extends Menu {

    public MainMenu(GuiContext ctx) {
        super(ctx, 6, "&8» &bBoxSMP");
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

        display(4, ItemBuilder.of(Material.PLAYER_HEAD)
                .head(Bukkit.getOfflinePlayer(box.owner()))
                .name("&b" + box.name())
                .lore("&7Owner: &e" + PlayerLookup.nameOf(box.owner()),
                        "&7Classifica: &e#" + rank)
                .build());

        set(13, ItemBuilder.of(Material.ENDER_PEARL)
                .name("&aTeletrasporto alla BOX")
                .lore("&7Clicca per teletrasportarti.").build(),
                (player, e) -> {
                    player.closeInventory();
                    ctx.boxService().teleportToBox(player);
                });

        set(20, ItemBuilder.of(Material.PLAYER_HEAD).name("&bTeam")
                .lore("&7Gestisci i membri della box.").build(),
                (player, e) -> new TeamMenu(ctx, this).open(player));
        set(22, ItemBuilder.of(Material.BOOK).name("&bInfo")
                .lore("&7Statistiche della box.").build(),
                (player, e) -> new InfoMenu(ctx, this).open(player));
        set(24, ItemBuilder.of(Material.IRON_BARS).name("&bBan")
                .lore("&7Giocatori bannati dalla box.").build(),
                (player, e) -> new BansMenu(ctx, this).open(player));

        set(29, ItemBuilder.of(Material.EMERALD).name("&aEspandi")
                .lore("&7Aumenta il livello e la dimensione.").build(),
                (player, e) -> new ExpandMenu(ctx, this).open(player));
        set(31, ItemBuilder.of(Material.WRITABLE_BOOK).name("&aInvita")
                .lore("&7Invita un giocatore nella box.").build(),
                (player, e) -> {
                    player.closeInventory();
                    ctx.messages().send(player, "invite.usage");
                });
        set(33, ItemBuilder.of(Material.GOLD_INGOT).name("&6Classifica")
                .lore("&7Le migliori box del server.").build(),
                (player, e) -> new LeaderboardMenu(ctx, this).open(player));

        set(40, ItemBuilder.of(Material.OAK_DOOR).name("&cEsci")
                .lore("&7Lascia o elimina la box.").build(),
                (player, e) -> new ExitMenu(ctx, this).open(player));

        set(49, ItemBuilder.of(Material.BARRIER).name("&cCHIUDI")
                .lore("&7Chiudi la GUI.").build(),
                (player, e) -> player.closeInventory());
    }
}
