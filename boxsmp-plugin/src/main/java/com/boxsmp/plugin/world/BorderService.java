package com.boxsmp.plugin.world;

import com.boxsmp.api.box.Box;
import org.bukkit.Bukkit;
import org.bukkit.WorldBorder;
import org.bukkit.entity.Player;

public final class BorderService {

    public void show(Player player, Box box) {
        WorldBorder border = Bukkit.createWorldBorder();
        border.setCenter(box.centerX() + 0.5, box.centerZ() + 0.5);
        border.setSize(box.side());
        border.setWarningDistance(0);
        player.setWorldBorder(border);
    }

    public void clear(Player player) {
        player.setWorldBorder(null);
    }
}
