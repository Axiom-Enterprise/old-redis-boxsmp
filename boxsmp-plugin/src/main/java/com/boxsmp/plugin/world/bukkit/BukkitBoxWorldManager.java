package com.boxsmp.plugin.world.bukkit;

import com.boxsmp.api.box.Box;
import com.boxsmp.plugin.util.Sync;
import com.boxsmp.plugin.world.BoxWorldManager;
import com.boxsmp.plugin.world.WorldName;
import com.boxsmp.plugin.world.WorldSettings;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldCreator;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.logging.Logger;

public final class BukkitBoxWorldManager implements BoxWorldManager {

    private final WorldSettings settings;
    private final Sync sync;
    private final Executor executor;
    private final Logger logger;
    private final VoidChunkGenerator generator = new VoidChunkGenerator();

    public BukkitBoxWorldManager(WorldSettings settings, Sync sync, Executor executor, Logger logger) {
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
        return "bukkit";
    }

    @Override
    public CompletableFuture<World> provision(Box box) {
        return load(box);
    }

    @Override
    public CompletableFuture<World> load(Box box) {
        String name = WorldName.of(box);
        return sync.callMain(() -> {
            World existing = Bukkit.getWorld(name);
            if (existing != null) {
                return existing;
            }
            WorldCreator creator = new WorldCreator(name)
                    .environment(settings.environment())
                    .generator(generator)
                    .generateStructures(false);
            World world = creator.createWorld();
            if (world == null) {
                throw new IllegalStateException("Failed to create box world '" + name + "'.");
            }
            world.setSpawnLocation(settings.spawnX(), settings.spawnY(), settings.spawnZ());
            return world;
        });
    }

    @Override
    public CompletableFuture<Void> unload(Box box, boolean save) {
        String name = WorldName.of(box);
        return sync.callMain(() -> {
            World world = Bukkit.getWorld(name);
            if (world != null) {
                Bukkit.unloadWorld(world, save);
            }
            return null;
        });
    }

    @Override
    public CompletableFuture<Void> delete(Box box) {
        String name = WorldName.of(box);
        Path container = Bukkit.getWorldContainer().toPath();
        return unload(box, false).thenCompose(ignored -> CompletableFuture.runAsync(() -> {
            Path folder = container.resolve(name);
            if (!Files.exists(folder)) {
                return;
            }
            try {
                deleteRecursively(folder);
            } catch (IOException e) {
                throw new CompletionException(e);
            }
        }, executor));
    }

    @Override
    public Optional<World> activeWorld(Box box) {
        return Optional.ofNullable(Bukkit.getWorld(WorldName.of(box)));
    }

    @Override
    public boolean isActive(Box box) {
        return Bukkit.getWorld(WorldName.of(box)) != null;
    }

    @Override
    public CompletableFuture<Void> shutdown() {
        return sync.callMain(() -> {
            for (World world : Bukkit.getWorlds()) {
                if (WorldName.isBoxWorld(world.getName())) {
                    Bukkit.unloadWorld(world, true);
                }
            }
            return null;
        });
    }

    private void deleteRecursively(Path root) throws IOException {
        Files.walkFileTree(root, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.deleteIfExists(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException failure) throws IOException {
                Files.deleteIfExists(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }
}
