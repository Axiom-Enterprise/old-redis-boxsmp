package com.boxsmp.plugin.world;

import com.boxsmp.api.geometry.Region;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.plugin.Plugin;
import org.bukkit.scheduler.BukkitRunnable;

import java.util.concurrent.CompletableFuture;

public final class RegionWorker {

    @FunctionalInterface
    public interface BlockOp {
        Material apply(Block block);
    }

    private RegionWorker() {
    }

    public static CompletableFuture<Void> process(Plugin plugin, World world, Region region,
                                                  int minY, int maxY, int blocksPerTick, BlockOp op) {
        CompletableFuture<Void> done = new CompletableFuture<>();
        new BukkitRunnable() {
            int x = region.minX();
            int z = region.minZ();
            int y = minY;

            @Override
            public void run() {
                try {
                    int budget = blocksPerTick;
                    while (budget-- > 0) {
                        if (x > region.maxX()) {
                            cancel();
                            done.complete(null);
                            return;
                        }
                        Block block = world.getBlockAt(x, y, z);
                        Material target = op.apply(block);
                        if (target != null && block.getType() != target) {
                            block.setType(target, false);
                        }
                        advance(region, maxY);
                    }
                } catch (Throwable t) {
                    cancel();
                    done.completeExceptionally(t);
                }
            }

            private void advance(Region region, int maxY) {
                if (++y > maxY) {
                    y = minY;
                    if (++z > region.maxZ()) {
                        z = region.minZ();
                        x++;
                    }
                }
            }
        }.runTaskTimer(plugin, 1L, 1L);
        return done;
    }
}
