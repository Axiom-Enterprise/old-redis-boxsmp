package com.boxsmp.plugin.invite;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.invite.BoxInvite;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class InviteService {

    private final int expirySeconds;

    private final Map<UUID, Map<UUID, BoxInvite>> byTarget = new ConcurrentHashMap<>();

    public InviteService(int expirySeconds) {
        this.expirySeconds = expirySeconds;
    }

    public BoxInvite create(Box box, UUID inviter, UUID target) {
        BoxInvite invite = new BoxInvite(box.id(), box.name(), inviter, target,
                Instant.now().plusSeconds(expirySeconds));
        byTarget.computeIfAbsent(target, k -> new ConcurrentHashMap<>()).put(box.id(), invite);
        return invite;
    }

    public Optional<BoxInvite> find(UUID target, String boxName) {
        Map<UUID, BoxInvite> invites = byTarget.get(target);
        if (invites == null) {
            return Optional.empty();
        }
        Instant now = Instant.now();
        invites.values().removeIf(i -> i.isExpired(now));
        return invites.values().stream()
                .filter(i -> i.boxName().equalsIgnoreCase(boxName))
                .findFirst();
    }

    public void remove(UUID target, UUID boxId) {
        Map<UUID, BoxInvite> invites = byTarget.get(target);
        if (invites != null) {
            invites.remove(boxId);
            if (invites.isEmpty()) {
                byTarget.remove(target);
            }
        }
    }

    public void clearTarget(UUID target) {
        byTarget.remove(target);
    }

    public void sweep() {
        Instant now = Instant.now();
        byTarget.values().forEach(m -> m.values().removeIf(i -> i.isExpired(now)));
        byTarget.values().removeIf(Map::isEmpty);
    }
}
