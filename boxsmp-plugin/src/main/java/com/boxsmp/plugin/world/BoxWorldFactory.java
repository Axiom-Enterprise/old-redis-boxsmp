package com.boxsmp.plugin.world;

import com.boxsmp.plugin.util.Sync;
import com.boxsmp.plugin.world.bukkit.BukkitBoxWorldManager;
import com.boxsmp.plugin.world.slime.SlimeBoxWorldManager;
import com.boxsmp.plugin.world.slime.SqliteSlimeLoader;
import com.infernalsuite.asp.api.AdvancedSlimePaperAPI;
import com.infernalsuite.asp.api.loaders.SlimeLoader;

import java.util.concurrent.Executor;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class BoxWorldFactory {

    private static final String SLIME_API_CLASS = "com.infernalsuite.asp.api.AdvancedSlimePaperAPI";

    private BoxWorldFactory() {
    }

    public static BoxWorldManager create(WorldSettings settings, String slimeFilePath, Sync sync,
                                         Executor executor, Logger logger) {
        boolean preferSlime = !"bukkit".equalsIgnoreCase(settings.backend());
        if (preferSlime && slimeApiPresent()) {
            try {
                return createSlime(settings, slimeFilePath, sync, executor, logger);
            } catch (Throwable t) {
                logger.log(Level.WARNING, "Slime backend unavailable, falling back to per-world Bukkit worlds.", t);
            }
        } else if (preferSlime) {
            logger.warning("Advanced Slime Paper not detected; using per-world Bukkit worlds instead.");
        }
        return new BukkitBoxWorldManager(settings, sync, executor, logger);
    }

    private static BoxWorldManager createSlime(WorldSettings settings, String slimeFilePath, Sync sync,
                                               Executor executor, Logger logger) throws Exception {
        AdvancedSlimePaperAPI api = AdvancedSlimePaperAPI.instance();
        SlimeLoader loader = new SqliteSlimeLoader(slimeFilePath);
        logger.info("Using Advanced Slime Paper backend (SQLite slime loader).");
        return new SlimeBoxWorldManager(api, loader, settings, sync, executor, logger);
    }

    private static boolean slimeApiPresent() {
        try {
            Class.forName(SLIME_API_CLASS);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
