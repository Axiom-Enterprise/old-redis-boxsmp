package com.boxsmp.plugin.gui;

import com.boxsmp.plugin.box.BoxService;
import com.boxsmp.plugin.config.GuiConfig;
import com.boxsmp.plugin.config.Messages;
import org.bukkit.plugin.java.JavaPlugin;

public record GuiContext(JavaPlugin plugin, BoxService boxService, Messages messages, GuiConfig gui) {
}
