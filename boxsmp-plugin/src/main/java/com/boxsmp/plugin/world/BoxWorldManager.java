package com.boxsmp.plugin.world;

import com.boxsmp.api.box.Box;
import org.bukkit.World;

import java.util.Optional;
import java.util.concurrent.CompletableFuture;

public interface BoxWorldManager {

    boolean isAvailable();

    String backendName();

    CompletableFuture<World> provision(Box box);

    CompletableFuture<World> load(Box box);

    CompletableFuture<Void> unload(Box box, boolean save);

    CompletableFuture<Void> delete(Box box);

    Optional<World> activeWorld(Box box);

    boolean isActive(Box box);

    default CompletableFuture<World> reset(Box box) {
        return delete(box).thenCompose(ignored -> provision(box));
    }

    CompletableFuture<Void> shutdown();
}
