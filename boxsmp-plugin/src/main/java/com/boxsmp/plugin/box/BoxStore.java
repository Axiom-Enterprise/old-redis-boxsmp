package com.boxsmp.plugin.box;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.box.BoxMember;
import com.boxsmp.api.repository.BoxRepository;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

public final class BoxStore {

    private final BoxRepository repository;
    private final GridSpace grid;

    private final ConcurrentHashMap<UUID, Box> byId = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, UUID> byOwner = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, UUID> byMember = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, UUID> byCell = new ConcurrentHashMap<>();

    public BoxStore(BoxRepository repository, GridSpace grid) {
        this.repository = repository;
        this.grid = grid;
    }

    public CompletableFuture<Void> loadAll() {
        return repository.findAll().thenAccept(boxes -> boxes.forEach(this::index));
    }

    public Optional<Box> byId(UUID id) {
        return Optional.ofNullable(byId.get(id));
    }

    public Optional<Box> ownerBox(UUID owner) {
        UUID id = byOwner.get(owner);
        return id == null ? Optional.empty() : byId(id);
    }

    public Optional<Box> boxOf(UUID player) {
        UUID id = byMember.get(player);
        return id == null ? Optional.empty() : byId(id);
    }

    public boolean hasBox(UUID player) {
        return byMember.containsKey(player);
    }

    public Optional<Box> findAt(String world, int x, int z) {
        UUID id = byCell.get(GridSpace.key(grid.cellX(x), grid.cellZ(z)));
        if (id == null) {
            return Optional.empty();
        }
        Box box = byId.get(id);
        return box != null && box.region().contains(world, x, z) ? Optional.of(box) : Optional.empty();
    }

    public Set<Long> occupiedCells() {
        return new HashSet<>(byCell.keySet());
    }

    public List<Box> all() {
        return List.copyOf(byId.values());
    }

    public List<Box> leaderboard(int limit) {
        return byId.values().stream()
                .sorted(Comparator.<Box>comparingInt(Box::level).reversed()
                        .thenComparing(Box::createdAt))
                .limit(limit)
                .collect(Collectors.toList());
    }

    public int rankOf(UUID boxId) {
        List<Box> ordered = byId.values().stream()
                .sorted(Comparator.<Box>comparingInt(Box::level).reversed()
                        .thenComparing(Box::createdAt))
                .toList();
        for (int i = 0; i < ordered.size(); i++) {
            if (ordered.get(i).id().equals(boxId)) {
                return i + 1;
            }
        }
        return -1;
    }

    public int size() {
        return byId.size();
    }

    public void index(Box box) {
        byId.put(box.id(), box);
        byOwner.put(box.owner(), box.id());
        byCell.put(GridSpace.key(box.gridX(), box.gridZ()), box.id());
        for (BoxMember member : box.members()) {
            byMember.put(member.playerId(), box.id());
        }
        byMember.put(box.owner(), box.id());
    }

    public void unindex(Box box) {
        byId.remove(box.id());
        byOwner.remove(box.owner());
        byCell.remove(GridSpace.key(box.gridX(), box.gridZ()));
        byMember.values().removeIf(id -> id.equals(box.id()));
    }

    public void linkMember(UUID player, Box box) {
        byMember.put(player, box.id());
    }

    public void unlinkMember(UUID player) {
        byMember.remove(player);
    }

    public void reindexOwner(UUID oldOwner, Box box) {
        byOwner.remove(oldOwner);
        byOwner.put(box.owner(), box.id());
    }

    public CompletableFuture<Void> save(Box box) {
        return repository.save(box);
    }

    public CompletableFuture<Void> deletePersistent(UUID boxId) {
        return repository.delete(boxId);
    }
}
