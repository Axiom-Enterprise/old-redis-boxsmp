package com.boxsmp.plugin.gui.menu;

import com.boxsmp.plugin.gui.AnvilNamePrompt;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.Menu;

import java.util.Map;

public final class CreateConfirmMenu extends Menu {

    public CreateConfirmMenu(GuiContext ctx) {
        super(ctx, "create");
    }

    @Override
    protected void redraw() {
        clear();
        drawBorder();

        String anvilTitle = layout.string("anvil-title", "&8Nome della BOX");
        String placeholder = layout.string("anvil-placeholder", "&7Scrivi il nome...");

        button("create", Map.of(), (player, e) -> {
            AnvilNamePrompt prompt = new AnvilNamePrompt(ctx, anvilTitle, placeholder,
                    name -> ctx.boxService().createBox(player, name));
            runNextTick(() -> prompt.open(player));
        });
    }
}
