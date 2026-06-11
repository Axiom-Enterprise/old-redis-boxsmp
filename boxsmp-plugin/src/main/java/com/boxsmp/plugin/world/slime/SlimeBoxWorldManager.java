package com.boxsmp.plugin.world.slime;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.util.Sync;
import com.boxsmp.plugin.world.BoxWorldManager;
import com.boxsmp.plugin.world.WorldName;
import com.boxsmp.plugin.world.WorldSettings;
import com.infernalsuite.asp.api.AdvancedSlimePaperAPI;
import com.infernalsuite.asp.api.exceptions.UnknownWorldException;
import com.infernalsuite.asp.api.loaders.SlimeLoader;
import com.infernalsuite.asp.api.world.SlimeWorld;
import com.infernalsuite.asp.api.world.SlimeWorldInstance;
import com.infernalsuite.asp.api.world.properties.SlimeProperties;
import com.infernalsuite.asp.api.world.properties.SlimePropertyMap;
import org.bukkit.Bukkit;
import org.bukkit.World;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.logging.Logger;

public final class SlimeBoxWorldManager implements BoxWorldManager {

    private final AdvancedSlimePaperAPI api;
    private final SlimeLoader loader;
    private final WorldSettings settings;
    private final Sync sync;
    private final Executor executor;
    private final Logger logger;

    public SlimeBoxWorldManager(AdvancedSlimePaperAPI api, SlimeLoader loader, WorldSettings settings,
                                Sync sync, Executor executor, Logger logger) {
        this.api = api;
        this.loader = loader;
        this.settings = settings;
        this.sync = sync;
        this.executor = executor;
        this.logger = logger;
    }

    @Override
    public boolean isAvailable() {
        return true;
    }

    @Override
    public String backendName() {
        return "slime";
    }

    @Override
    public CompletableFuture<World> provision(Box box) {
        String name = WorldName.of(box);
        return CompletableFuture
                .supplyAsync(() -> api.createEmptyWorld(name, false, buildProperties(), loader), executor)
                .thenCompose(slimeWorld -> sync.callMain(() -> api.loadWorld(slimeWorld, true)))
                .thenCompose(instance -> persist(instance).thenApply(ignored -> instance.getBukkitWorld()));
    }

    @Override
    public CompletableFuture<World> load(Box box) {
        String name = WorldName.of(box);
        SlimeWorldInstance loaded = api.getLoadedWorld(name);
        if (loaded != null) {
            return CompletableFuture.completedFuture(loaded.getBukkitWorld());
        }
        return CompletableFuture
                .supplyAsync(() -> readWorld(name), executor)
                .thenCompose(slimeWorld -> sync.callMain(() -> api.loadWorld(slimeWorld, true).getBukkitWorld()));
    }

    @Override
    public CompletableFuture<Void> unload(Box box, boolean save) {
        String name = WorldName.of(box);
        SlimeWorldInstance instance = api.getLoadedWorld(name);
        if (instance == null) {
            return CompletableFuture.completedFuture(null);
        }
        CompletableFuture<Void> saveStep = save ? persist(instance) : CompletableFuture.completedFuture(null);
        return saveStep.thenCompose(ignored -> sync.callMain(() -> {
            World world = instance.getBukkitWorld();
            Bukkit.unloadWorld(world, false);
            return null;
        }));
    }

    @Override
    public CompletableFuture<Void> delete(Box box) {
        String name = WorldName.of(box);
        return unload(box, false).thenCompose(ignored -> CompletableFuture.runAsync(() -> {
            try {
                if (loader.worldExists(name)) {
                    loader.deleteWorld(name);
                }
            } catch (IOException | UnknownWorldException e) {
                throw new CompletionException(e);
            }
        }, executor));
    }

    @Override
    public Optional<World> activeWorld(Box box) {
        SlimeWorldInstance instance = api.getLoadedWorld(WorldName.of(box));
        return instance == null ? Optional.empty() : Optional.of(instance.getBukkitWorld());
    }

    @Override
    public boolean isActive(Box box) {
        return api.getLoadedWorld(WorldName.of(box)) != null;
    }

    @Override
    public CompletableFuture<Void> shutdown() {
        List<SlimeWorldInstance> worlds = api.getLoadedWorlds();
        CompletableFuture<Void> chain = CompletableFuture.completedFuture(null);
        for (SlimeWorldInstance instance : worlds) {
            if (!WorldName.isBoxWorld(instance.getName())) {
                continue;
            }
            chain = chain.thenCompose(ignored -> persist(instance).thenCompose(saved -> sync.callMain(() -> {
                Bukkit.unloadWorld(instance.getBukkitWorld(), false);
                return null;
            })));
        }
        return chain;
    }

    private CompletableFuture<Void> persist(SlimeWorldInstance instance) {
        if (instance.isReadOnly()) {
            return CompletableFuture.completedFuture(null);
        }
        return CompletableFuture.runAsync(() -> {
            try {
                api.saveWorld(instance);
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }, executor);
    }

    private SlimeWorld readWorld(String name) {
        try {
            return api.readWorld(loader, name, false, buildProperties());
        } catch (Exception e) {
            throw new CompletionException(e);
        }
    }

    private SlimePropertyMap buildProperties() {
        SlimePropertyMap map = new SlimePropertyMap();
        map.setValue(SlimeProperties.SPAWN_X, settings.spawnX());
        map.setValue(SlimeProperties.SPAWN_Y, settings.spawnY());
        map.setValue(SlimeProperties.SPAWN_Z, settings.spawnZ());
        map.setValue(SlimeProperties.DIFFICULTY, settings.difficulty());
        map.setValue(SlimeProperties.ENVIRONMENT, environmentName());
        map.setValue(SlimeProperties.DEFAULT_BIOME, settings.defaultBiome());
        map.setValue(SlimeProperties.PVP, settings.pvp());
        map.setValue(SlimeProperties.ALLOW_MONSTERS, settings.allowMonsters());
        map.setValue(SlimeProperties.ALLOW_ANIMALS, settings.allowAnimals());
        return map;
    }

    private String environmentName() {
        return switch (settings.environment()) {
            case NETHER -> "nether";
            case THE_END -> "the_end";
            default -> "normal";
        };
    }
}
