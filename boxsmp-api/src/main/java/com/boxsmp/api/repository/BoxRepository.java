package com.boxsmp.api.repository;

import com.boxsmp.api.box.Box;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface BoxRepository extends AutoCloseable {

    CompletableFuture<Void> initialize();

    CompletableFuture<Void> save(Box box);

    CompletableFuture<Void> delete(UUID boxId);

    /**
     * Records a grid cell as permanently consumed: a box once stood on it, so it
     * may have been dug into or built on below the natural floor. The allocator
     * never reuses a consumed cell, guaranteeing every new or reset box lands on
     * untouched, ungriefed terrain (Paper 1.21 cannot regenerate a chunk in place).
     */
    CompletableFuture<Void> saveConsumedCell(long cellKey);

    /** All grid cells ever vacated by a box; never handed out again. */
    CompletableFuture<Set<Long>> findConsumedCells();

    CompletableFuture<Optional<Box>> findById(UUID boxId);

    CompletableFuture<Optional<Box>> findByOwner(UUID ownerId);

    CompletableFuture<Optional<Box>> findByMember(UUID playerId);

    CompletableFuture<List<Box>> findAll();

    CompletableFuture<List<Box>> topByLevel(int limit);

    CompletableFuture<Long> count();

    @Override
    void close();
}
