package com.boxsmp.api.box;

import com.boxsmp.api.geometry.BoxHome;
import com.boxsmp.api.geometry.Region;

import java.time.Instant;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class Box {

    private final UUID id;
    private final String world;
    private int gridX;
    private int gridZ;
    private int centerX;
    private int centerZ;
    private final Instant createdAt;

    private volatile String name;
    private volatile UUID owner;
    private volatile int level;
    private volatile BoxHome home;

    private final Map<UUID, BoxMember> members = new ConcurrentHashMap<>();
    private final Map<UUID, Instant> bans = new ConcurrentHashMap<>();

    public Box(UUID id, String name, UUID owner, int level, String world,
               int gridX, int gridZ, int centerX, int centerZ, Instant createdAt) {
        this.id = Objects.requireNonNull(id, "id");
        this.name = Objects.requireNonNull(name, "name");
        this.owner = Objects.requireNonNull(owner, "owner");
        this.level = Math.max(1, level);
        this.world = Objects.requireNonNull(world, "world");
        this.gridX = gridX;
        this.gridZ = gridZ;
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.createdAt = Objects.requireNonNull(createdAt, "createdAt");
    }

    public UUID id() {
        return id;
    }

    public String name() {
        return name;
    }

    public void name(String name) {
        this.name = Objects.requireNonNull(name, "name");
    }

    public UUID owner() {
        return owner;
    }

    public int level() {
        return level;
    }

    public void level(int level) {
        this.level = Math.max(1, level);
    }

    public String world() {
        return world;
    }

    public int gridX() {
        return gridX;
    }

    public int gridZ() {
        return gridZ;
    }

    public int centerX() {
        return centerX;
    }

    public int centerZ() {
        return centerZ;
    }

    /** Moves the box to a new grid cell. The home is cleared since it no longer applies. */
    public void relocate(int gridX, int gridZ, int centerX, int centerZ) {
        this.gridX = gridX;
        this.gridZ = gridZ;
        this.centerX = centerX;
        this.centerZ = centerZ;
        this.home = null;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Optional<BoxHome> home() {
        return Optional.ofNullable(home);
    }

    public void home(BoxHome home) {
        this.home = home;
    }

    public int side() {
        return BoxDimensions.sideForLevel(level);
    }

    public long blocks() {
        return BoxDimensions.blocksForLevel(level);
    }

    public String sizeLabel() {
        int side = side();
        return side + "x" + side;
    }

    public Region region() {
        return Region.square(world, centerX, centerZ, side());
    }

    public Region maxRegion() {
        return Region.square(world, centerX, centerZ, BoxDimensions.sideForLevel(BoxDimensions.MAX_LEVEL));
    }

    public Collection<BoxMember> members() {
        return Collections.unmodifiableCollection(members.values());
    }

    public Optional<BoxMember> member(UUID playerId) {
        return Optional.ofNullable(members.get(playerId));
    }

    public boolean isMember(UUID playerId) {
        return members.containsKey(playerId);
    }

    public boolean isOwner(UUID playerId) {
        return owner.equals(playerId);
    }

    public void addMember(UUID playerId, BoxRole role) {
        members.put(playerId, new BoxMember(playerId, role, Instant.now()));
    }

    public void putMember(BoxMember member) {
        members.put(member.playerId(), member);
    }

    public void removeMember(UUID playerId) {
        members.remove(playerId);
    }

    public int memberCount() {
        return members.size();
    }

    public void transferOwnership(UUID newOwner) {
        Objects.requireNonNull(newOwner, "newOwner");
        UUID previous = this.owner;
        members.put(previous, new BoxMember(previous, BoxRole.MEMBER, Instant.now()));
        this.owner = newOwner;
        members.put(newOwner, new BoxMember(newOwner, BoxRole.OWNER,
                member(newOwner).map(BoxMember::joinedAt).orElse(Instant.now())));
    }

    public Collection<UUID> bans() {
        return Collections.unmodifiableCollection(bans.keySet());
    }

    public boolean isBanned(UUID playerId) {
        return bans.containsKey(playerId);
    }

    public void ban(UUID playerId) {
        bans.put(playerId, Instant.now());
    }

    public void unban(UUID playerId) {
        bans.remove(playerId);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof Box other && id.equals(other.id);
    }

    @Override
    public int hashCode() {
        return id.hashCode();
    }

    @Override
    public String toString() {
        return "Box{" + name + " #" + id + " lvl=" + level + " owner=" + owner + '}';
    }
}
