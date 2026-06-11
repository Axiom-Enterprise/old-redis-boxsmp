package com.boxsmp.plugin.util;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;

public final class Sync {

    private final Plugin plugin;

    public Sync(Plugin plugin) {
        this.plugin = plugin;
    }

    public void run(Runnable runnable) {
        if (Bukkit.isPrimaryThread()) {
            runnable.run();
        } else {
            Bukkit.getScheduler().runTask(plugin, runnable);
        }
    }

    public <T> void accept(CompletableFuture<T> future, Consumer<T> consumer) {
        future.whenComplete((value, error) -> run(() -> {
            if (error != null) {
                plugin.getLogger().severe("Async operation failed: " + error.getMessage());
                return;
            }
            consumer.accept(value);
        }));
    }

    public <T> CompletableFuture<T> callMain(Callable<T> callable) {
        CompletableFuture<T> result = new CompletableFuture<>();
        run(() -> {
            try {
                result.complete(callable.call());
            } catch (Throwable t) {
                result.completeExceptionally(t);
            }
        });
        return result;
    }

    public <T, R> CompletableFuture<R> map(CompletableFuture<T> future, Function<T, R> mapper) {
        CompletableFuture<R> result = new CompletableFuture<>();
        future.whenComplete((value, error) -> run(() -> {
            if (error != null) {
                result.completeExceptionally(error);
            } else {
                try {
                    result.complete(mapper.apply(value));
                } catch (Throwable t) {
                    result.completeExceptionally(t);
                }
            }
        }));
        return result;
    }
}
