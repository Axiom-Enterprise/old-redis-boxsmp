package com.boxsmp.plugin.box;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.box.BoxMember;
import com.boxsmp.api.repository.BoxRepository;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public final class BoxStore {

    private static final Comparator<Box> RANKING =
            Comparator.<Box>comparingInt(Box::level).reversed().thenComparing(Box::createdAt);

    private final BoxRepository repository;
    private final GridSpace grid;

    private final ConcurrentHashMap<UUID, Box> byId = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, UUID> byOwner = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, UUID> byMember = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<Long, UUID> byCell = new ConcurrentHashMap<>();
    // Cells claimed by an in-flight creation/reset. Only ever touched on the main
    // server thread (allocation, async chunk callbacks and indexing all run there),
    // so a plain set is enough — no atomics needed.
    private final Set<Long> reservedCells = new HashSet<>();

    public BoxStore(BoxRepository repository, GridSpace grid) {
        this.repository = repository;
        this.grid = grid;
    }

    public CompletableFuture<Void> loadAll() {
        return repository.findAll().thenAccept(boxes -> {
            for (Box box : boxes) {
                index(box);
            }
        });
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

    /** Occupied cells plus those reserved by an in-flight creation. */
    public Set<Long> occupiedOrReservedCells() {
        Set<Long> snapshot = new HashSet<>(byCell.keySet());
        snapshot.addAll(reservedCells);
        return snapshot;
    }

    /**
     * Reserves a free cell. Returns {@code false} if the cell is already occupied
     * by a box or reserved by another in-flight creation. Main-thread only.
     */
    public boolean reserveCell(long key) {
        if (byCell.containsKey(key)) {
            return false;
        }
        return reservedCells.add(key);
    }

    public void releaseCell(long key) {
        reservedCells.remove(key);
    }

    /**
     * Removes boxes that do not belong to the configured shared box world. These
     * are leftovers from the obsolete per-box world backend (each stored under a
     * synthetic {@code box_<uuid>} world); they are unindexed and deleted from
     * persistent storage. Returns the number of boxes purged.
     */
    public int purgeForeignWorlds(String boxWorld) {
        int removed = 0;
        for (Box box : new ArrayList<>(byId.values())) {
            if (!box.world().equals(boxWorld)) {
                unindex(box);
                deletePersistent(box.id());
                removed++;
            }
        }
        return removed;
    }

    public List<Box> all() {
        return List.copyOf(byId.values());
    }

    public List<Box> leaderboard(int limit) {
        List<Box> ordered = ranked();
        if (ordered.size() <= limit) {
            return ordered;
        }
        return new ArrayList<>(ordered.subList(0, limit));
    }

    public int rankOf(UUID boxId) {
        List<Box> ordered = ranked();
        for (int i = 0; i < ordered.size(); i++) {
            if (ordered.get(i).id().equals(boxId)) {
                return i + 1;
            }
        }
        return -1;
    }

    private List<Box> ranked() {
        List<Box> ordered = new ArrayList<>(byId.values());
        ordered.sort(RANKING);
        return ordered;
    }

    public int size() {
        return byId.size();
    }

    public void index(Box box) {
        long cellKey = GridSpace.key(box.gridX(), box.gridZ());
        byId.put(box.id(), box);
        byOwner.put(box.owner(), box.id());
        byCell.put(cellKey, box.id());
        reservedCells.remove(cellKey); // the cell is now occupied for real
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
