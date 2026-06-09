package com.boxsmp.plugin.region;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class BypassService {

    private final Set<UUID> bypassing = ConcurrentHashMap.newKeySet();

    public boolean toggle(UUID player) {
        if (bypassing.contains(player)) {
            bypassing.remove(player);
            return false;
        }
        bypassing.add(player);
        return true;
    }

    public boolean isBypassing(UUID player) {
        return bypassing.contains(player);
    }

    public void clear(UUID player) {
        bypassing.remove(player);
    }
}
