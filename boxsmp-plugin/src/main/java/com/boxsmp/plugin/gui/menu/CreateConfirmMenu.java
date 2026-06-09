package com.boxsmp.plugin.gui.menu;

import com.boxsmp.plugin.gui.AnvilNamePrompt;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.ItemBuilder;
import com.boxsmp.plugin.gui.Menu;
import org.bukkit.Material;

public final class CreateConfirmMenu extends Menu {

    public CreateConfirmMenu(GuiContext ctx) {
        super(ctx, 6, "&8» &bCrea la tua BOX");
    }

    @Override
    protected void redraw() {
        clear();
        drawBorder();
        set(center(2), ItemBuilder.of(Material.GRASS_BLOCK)
                        .name("&a&lCrea la tua BOX")
                        .lore("&7Non possiedi ancora una box.",
                                "&7Clicca per sceglierne il nome",
                                "&7e avviare la generazione.",
                                "",
                                "&eClicca per continuare").build(),
                (player, e) -> new AnvilNamePrompt(ctx, "&8Nome della BOX", "&7Scrivi il nome...",
                        name -> ctx.boxService().createBox(player, name)).open(player));
    }
}
