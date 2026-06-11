package com.boxsmp.plugin.box;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.box.BoxMember;
import com.boxsmp.api.repository.BoxRepository;
import com.boxsmp.plugin.world.WorldName;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public final class BoxStore {

    private static final Comparator<Box> RANKING =
            Comparator.<Box>comparingInt(Box::level).reversed().thenComparing(Box::createdAt);

    private final BoxRepository repository;

    private final ConcurrentHashMap<UUID, Box> byId = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, UUID> byOwner = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<UUID, UUID> byMember = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, UUID> byWorld = new ConcurrentHashMap<>();

    public BoxStore(BoxRepository repository) {
        this.repository = repository;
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

    public Optional<Box> boxByWorld(String world) {
        UUID id = byWorld.get(world);
        return id == null ? Optional.empty() : byId(id);
    }

    public Optional<Box> findAt(String world, int x, int z) {
        UUID id = byWorld.get(world);
        if (id == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(byId.get(id));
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
        byId.put(box.id(), box);
        byOwner.put(box.owner(), box.id());
        if (WorldName.isBoxWorld(box.world())) {
            byWorld.put(box.world(), box.id());
        }
        for (BoxMember member : box.members()) {
            byMember.put(member.playerId(), box.id());
        }
        byMember.put(box.owner(), box.id());
    }

    public void unindex(Box box) {
        byId.remove(box.id());
        byOwner.remove(box.owner());
        byWorld.remove(box.world());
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
