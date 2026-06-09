package com.boxsmp.api.repository;

import com.boxsmp.api.box.Box;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public interface BoxRepository extends AutoCloseable {

    CompletableFuture<Void> initialize();

    CompletableFuture<Void> save(Box box);

    CompletableFuture<Void> delete(UUID boxId);

    CompletableFuture<Optional<Box>> findById(UUID boxId);

    CompletableFuture<Optional<Box>> findByOwner(UUID ownerId);

    CompletableFuture<Optional<Box>> findByMember(UUID playerId);

    CompletableFuture<List<Box>> findAll();

    CompletableFuture<List<Box>> topByLevel(int limit);

    CompletableFuture<Long> count();

    @Override
    void close();
}
