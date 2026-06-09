package com.boxsmp.api.invite;

import java.time.Instant;
import java.util.UUID;

public record BoxInvite(UUID boxId, String boxName, UUID inviter, UUID target, Instant expiresAt) {

    public boolean isExpired(Instant now) {
        return now.isAfter(expiresAt);
    }
}
