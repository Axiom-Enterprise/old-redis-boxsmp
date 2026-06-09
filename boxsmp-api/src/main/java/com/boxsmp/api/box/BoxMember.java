package com.boxsmp.api.box;

import java.time.Instant;
import java.util.Objects;
import java.util.UUID;

public record BoxMember(UUID playerId, BoxRole role, Instant joinedAt) {

    public BoxMember {
        Objects.requireNonNull(playerId, "playerId");
        Objects.requireNonNull(role, "role");
        Objects.requireNonNull(joinedAt, "joinedAt");
    }

    public BoxMember withRole(BoxRole newRole) {
        return new BoxMember(playerId, newRole, joinedAt);
    }

    public boolean isOwner() {
        return role == BoxRole.OWNER;
    }
}
