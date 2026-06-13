package com.boxsmp.plugin.box;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.box.BoxDimensions;
import com.boxsmp.api.box.BoxRole;
import com.boxsmp.api.geometry.BoxHome;
import com.boxsmp.api.geometry.Region;
import com.boxsmp.api.invite.BoxInvite;
import com.boxsmp.plugin.config.Messages;
import com.boxsmp.plugin.config.PluginConfig;
import com.boxsmp.plugin.economy.EconomyHook;
import com.boxsmp.plugin.invite.InviteService;
import com.boxsmp.plugin.util.PlayerLookup;
import com.boxsmp.plugin.util.Sync;
import com.boxsmp.plugin.world.BorderService;
import com.boxsmp.plugin.world.TerrainService;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.permissions.PermissionAttachmentInfo;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public final class BoxService {

    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final BoxStore store;
    private final BoxAllocator allocator;
    private final TerrainService terrain;
    private final BorderService borders;
    private final EconomyHook economy;
    private final InviteService invites;
    private final Messages messages;
    private final Sync sync;
    private final Map<UUID, Long> pendingReset = new ConcurrentHashMap<>();
    private final Map<UUID, ResetUsage> resetUsage = new ConcurrentHashMap<>();

    /** Per-player daily reset tally; rolls over when the calendar day changes. */
    private static final class ResetUsage {
        private LocalDate day;
        private int used;

        ResetUsage(LocalDate day) {
            this.day = day;
        }
    }

    public BoxService(JavaPlugin plugin, PluginConfig config, BoxStore store, BoxAllocator allocator, TerrainService terrain, BorderService borders, EconomyHook economy, InviteService invites, Messages messages, Sync sync) {
        this.plugin = plugin;
        this.config = config;
        this.store = store;
        this.allocator = allocator;
        this.terrain = terrain;
        this.borders = borders;
        this.economy = economy;
        this.invites = invites;
        this.messages = messages;
        this.sync = sync;
    }

    public BoxStore store() {
        return store;
    }

    public PluginConfig config() {
        return config;
    }

    public EconomyHook economy() {
        return economy;
    }

    public void createBox(Player player, String name) {
        UUID uuid = player.getUniqueId();
        if (store.hasBox(uuid)) {
            messages.send(player, "box.already-have");
            return;
        }
        String trimmed = name == null ? "" : name.trim();
        if (trimmed.isEmpty() || trimmed.length() > 32) {
            trimmed = player.getName() + "'s Box";
        }
        messages.send(player, "box.creating");

        String boxName = trimmed;
        // Async: find a dry, sky-lit site (atomically reserving its cell so two
        // simultaneous creations can't settle on the same patch), build, persist,
        // then teleport — never blocks the server.
        terrain.findSite(allocator, store.occupiedOrReservedCells(), reservation()).thenAccept(site -> {
            Box box = new Box(UUID.randomUUID(), boxName, uuid, 1, config.boxWorld(),
                    site.gridX(), site.gridZ(), site.centerX(), site.centerZ(), Instant.now());
            box.addMember(uuid, BoxRole.OWNER);
            box.home(homeAt(site.spawn())); // /box home works immediately; anchors reset floor
            store.index(box);               // marks the cell occupied, releases the reservation
            store.save(box);

            // Build the starter content before teleporting so the client is sent
            // the finished chunk — no blocks left "invisible" until a relog.
            terrain.placeStarter(box, site.spawn());
            if (player.isOnline()) {
                player.teleportAsync(site.spawn()).thenRun(() -> {
                    borders.show(player, box);
                    messages.send(player, "box.created", "name", box.name());
                });
            }
        }).exceptionally(error -> {
            plugin.getLogger().severe("Box creation failed for " + player.getName() + ": " + error.getMessage());
            if (player.isOnline()) {
                messages.send(player, "box.create-failed");
            }
            return null;
        });
    }

    public void expand(Player player) {
        Optional<Box> owned = requireOwner(player);
        if (owned.isEmpty()) {
            return;
        }
        Box box = owned.get();
        int nextLevel = box.level() + 1;
        int nextSide = BoxDimensions.sideForLevel(nextLevel,
                config.expansionBaseSide(), config.expansionStep(), config.expansionMaxLevel());
        int nextChunks = BoxDimensions.chunksForSide(nextSide);
        // Apply whichever cap (level or chunk span) bites first.
        if (nextLevel > config.expansionMaxLevel()) {
            messages.send(player, "expand.maxed");
            return;
        }
        if (nextChunks > config.expansionMaxChunks()) {
            messages.send(player, "expand.chunk-cap", "chunks", config.expansionMaxChunks());
            return;
        }
        double cost = config.expansionCost(box.level());
        if (config.economyEnabled()) {
            if (!economy.available()) {
                messages.send(player, "expand.economy-missing");
                return;
            }
            if (!economy.has(player, cost)) {
                messages.send(player, "expand.no-money", "cost", economy.format(cost));
                return;
            }
            economy.withdraw(player, cost);
        }
        box.level(box.level() + 1);
        refreshBordersInside(box); // the bigger border must reach every member inside, not just the owner
        store.save(box);
        messages.send(player, "expand.success",
                "size", box.sizeLabel(), "level", box.level(), "cost", economy.format(cost));
    }

    public void disband(Player player) {
        Optional<Box> owned = requireOwner(player);
        if (owned.isEmpty()) {
            return;
        }
        eraseBox(owned.get());
        messages.send(player, "box.disbanded");
    }

    /**
     * Removes a box for good: evacuates everyone inside to spawn, strips the build
     * back to natural ground (same wipe as reset) and deletes the box — index,
     * persistence and name — so nothing of it remains.
     */
    private void eraseBox(Box box) {
        World world = Bukkit.getWorld(box.world());
        Location spawn = holdingSpawn();
        Region region = box.region();
        // resetFloorY reads the stored home now (still indexed); its corner chunk
        // loads are async, so the rest runs in the continuation. Stored-home boxes
        // complete inline (synchronously) — only the legacy fallback defers.
        CompletableFuture<Integer> floorFuture = world == null
                ? CompletableFuture.completedFuture(0)
                : resetFloorY(world, box);
        floorFuture.thenAccept(floorY -> {
            for (var m : box.members()) {
                Player member = Bukkit.getPlayer(m.playerId());
                if (member != null) {
                    borders.clear(member);
                    if (insideBox(member, box)) {
                        member.teleport(spawn);
                    }
                }
            }
            if (world != null) {
                terrain.clearAbove(world, region, floorY); // wipe the abandoned build (background)
            }
            long cell = store.cellKeyOf(box);
            store.unindex(box);
            store.markConsumed(cell); // never reuse this patch — it may be dug below the floor
            store.deletePersistent(box.id());
        });
    }

    public void reset(Player player) {
        Optional<Box> owned = requireOwner(player);
        if (owned.isEmpty()) {
            return;
        }
        int limit = dailyResetLimit(player);
        if (limit >= 0 && resetsUsedToday(player.getUniqueId()) >= limit) {
            messages.send(player, "box.reset-limit", "limit", limit);
            return;
        }
        long window = config.resetConfirmSeconds() * 1000L;
        pendingReset.put(player.getUniqueId(), System.currentTimeMillis() + window);
        int remaining = limit < 0 ? -1 : limit - resetsUsedToday(player.getUniqueId());
        messages.send(player, "box.reset-confirm",
                "seconds", config.resetConfirmSeconds(),
                "remaining", remaining < 0 ? "∞" : String.valueOf(remaining));
    }

    /**
     * Effective resets a player may perform per day: the highest
     * {@code boxsmp.reset.<n>} permission they hold (or {@code boxsmp.reset.unlimited}),
     * falling back to the config default. A negative result means unlimited.
     */
    private int dailyResetLimit(Player player) {
        int limit = config.resetDailyLimit();
        boolean overridden = false;
        for (PermissionAttachmentInfo info : player.getEffectivePermissions()) {
            if (!info.getValue()) {
                continue;
            }
            String perm = info.getPermission().toLowerCase(java.util.Locale.ROOT);
            if (!perm.startsWith("boxsmp.reset.")) {
                continue;
            }
            String suffix = perm.substring("boxsmp.reset.".length());
            if (suffix.equals("unlimited") || suffix.equals("*")) {
                return -1;
            }
            try {
                int value = Integer.parseInt(suffix);
                limit = overridden ? Math.max(limit, value) : value;
                overridden = true;
            } catch (NumberFormatException ignored) {
                // non-numeric reset permission node; skip it
            }
        }
        return limit;
    }

    private int resetsUsedToday(UUID playerId) {
        ResetUsage usage = resetUsage.get(playerId);
        LocalDate today = LocalDate.now();
        if (usage == null || !usage.day.equals(today)) {
            return 0;
        }
        return usage.used;
    }

    private void recordReset(UUID playerId) {
        LocalDate today = LocalDate.now();
        ResetUsage usage = resetUsage.get(playerId);
        if (usage == null || !usage.day.equals(today)) {
            usage = new ResetUsage(today);
            resetUsage.put(playerId, usage);
        }
        usage.used++;
    }

    public void resetConfirm(Player player) {
        Long expiry = pendingReset.remove(player.getUniqueId());
        if (expiry == null || expiry < System.currentTimeMillis()) {
            messages.send(player, "box.reset-no-pending");
            return;
        }
        Optional<Box> owned = requireOwner(player);
        if (owned.isEmpty()) {
            return;
        }
        Box box = owned.get();
        World world = Bukkit.getWorld(box.world());
        if (world == null) {
            messages.send(player, "box.reset-failed");
            return;
        }
        // Re-check the daily cap at confirm time (it may have been hit meanwhile),
        // then count this reset against today's allowance.
        int limit = dailyResetLimit(player);
        if (limit >= 0 && resetsUsedToday(player.getUniqueId()) >= limit) {
            messages.send(player, "box.reset-limit", "limit", limit);
            return;
        }
        recordReset(player.getUniqueId());
        messages.send(player, "box.clearing");
        relocateBox(box, world, player);
    }

    /**
     * Moves a box to a fresh, untouched natural site so it always sits on normal
     * terrain (Paper 1.21 can't regenerate a chunk in place), strips the old build
     * back to natural ground, drops the level to 1, and marks the old cell consumed
     * so it is never reused. The new cell is reserved atomically, so a reset can
     * never collide with another box. {@code initiator} (may be null) is the player
     * to teleport in and message on success; otherwise the box owner is used.
     */
    private void relocateBox(Box box, World world, Player initiator) {
        terrain.findSite(allocator, store.occupiedOrReservedCells(), reservation()).thenCompose(site -> {
            Region oldRegion = box.region();
            // resetFloorY reads the stored home now (before relocate() clears it);
            // its corner chunk loads are async, so the relocate body runs in the
            // continuation. thenCompose keeps the failure visible to exceptionally.
            return resetFloorY(world, box).thenAccept(oldFloorY -> {
                long oldCell = store.cellKeyOf(box);
                Location holding = holdingSpawn();
                for (var m : box.members()) {
                    Player member = Bukkit.getPlayer(m.playerId());
                    if (member != null && insideBox(member, box)) {
                        borders.clear(member);
                        member.teleport(holding);
                    }
                }
                terrain.clearAbove(world, oldRegion, oldFloorY); // remove the abandoned build (background)

                store.unindex(box);
                store.markConsumed(oldCell); // old patch may be dug below the floor — never reuse it
                box.relocate(site.gridX(), site.gridZ(), site.centerX(), site.centerZ());
                box.level(1);
                box.home(homeAt(site.spawn()));
                store.index(box); // claims the new cell, releases the reservation
                store.save(box);

                terrain.placeStarter(box, site.spawn());
                Player target = initiator != null ? initiator : Bukkit.getPlayer(box.owner());
                if (target != null && target.isOnline()) {
                    target.teleportAsync(site.spawn()).thenRun(() -> {
                        borders.show(target, box);
                        messages.send(target, "box.reset");
                    });
                }
            });
        }).exceptionally(error -> {
            plugin.getLogger().severe("Box reset failed for box " + box.name() + ": " + error.getMessage());
            if (initiator != null && initiator.isOnline()) {
                messages.send(initiator, "box.reset-failed");
            }
            return null;
        });
    }

    /** Holding/teleport-out point: the configured server spawn, else the world spawn. */
    private Location holdingSpawn() {
        Location spawn = config.serverSpawn();
        return spawn != null ? spawn : Bukkit.getWorlds().getFirst().getSpawnLocation();
    }

    public void leave(Player player) {
        Optional<Box> current = store.boxOf(player.getUniqueId());
        if (current.isEmpty()) {
            messages.send(player, "box.not-member");
            return;
        }
        Box box = current.get();
        if (box.isOwner(player.getUniqueId())) {
            messages.send(player, "box.owner-cannot-leave");
            return;
        }
        box.removeMember(player.getUniqueId());
        store.unlinkMember(player.getUniqueId());
        store.save(box);
        borders.clear(player);
        if (insideBox(player, box)) {
            player.teleport(Bukkit.getWorlds().getFirst().getSpawnLocation());
        }
        messages.send(player, "box.left");
    }

    public void removeMember(Player owner, UUID target) {
        Optional<Box> owned = requireOwner(owner);
        if (owned.isEmpty()) {
            return;
        }
        Box box = owned.get();
        if (box.isOwner(target)) {
            messages.send(owner, "team.cannot-remove-owner");
            return;
        }
        box.removeMember(target);
        store.unlinkMember(target);
        store.save(box);
        Player member = Bukkit.getPlayer(target);
        if (member != null) {
            borders.clear(member);
            if (insideBox(member, box)) {
                member.teleport(Bukkit.getWorlds().getFirst().getSpawnLocation());
            }
        }
        messages.send(owner, "team.removed", "player", PlayerLookup.nameOf(target));
    }

    public void transfer(Player owner, String targetName) {
        Optional<Box> owned = requireOwner(owner);
        if (owned.isEmpty()) {
            return;
        }
        Box box = owned.get();
        sync.accept(PlayerLookup.resolve(targetName), opt -> {
            if (opt.isEmpty()) {
                messages.send(owner, "general.player-not-found", "player", targetName);
                return;
            }
            UUID target = opt.get();
            if (target.equals(owner.getUniqueId())) {
                messages.send(owner, "transfer.cannot-self");
                return;
            }
            if (!box.isMember(target)) {
                messages.send(owner, "transfer.not-member");
                return;
            }
            UUID old = box.owner();
            box.transferOwnership(target);
            store.reindexOwner(old, box);
            store.save(box);
            messages.send(owner, "transfer.done", "player", PlayerLookup.nameOf(target));
        });
    }

    public void ban(Player owner, String targetName) {
        Optional<Box> owned = requireOwner(owner);
        if (owned.isEmpty()) {
            return;
        }
        Box box = owned.get();
        sync.accept(PlayerLookup.resolve(targetName), opt -> {
            if (opt.isEmpty()) {
                messages.send(owner, "general.player-not-found", "player", targetName);
                return;
            }
            UUID target = opt.get();
            if (target.equals(owner.getUniqueId())) {
                messages.send(owner, "ban.cannot-self");
                return;
            }
            if (box.isOwner(target)) {
                messages.send(owner, "ban.cannot-owner");
                return;
            }
            if (box.isBanned(target)) {
                messages.send(owner, "ban.already-banned", "player", PlayerLookup.nameOf(target));
                return;
            }
            if (box.isMember(target)) {
                box.removeMember(target);
                store.unlinkMember(target);
            }
            box.ban(target);
            store.save(box);
            Player victim = Bukkit.getPlayer(target);
            if (victim != null && insideBox(victim, box)) {
                victim.teleport(Bukkit.getWorlds().getFirst().getSpawnLocation());
            }
            messages.send(owner, "ban.banned", "player", PlayerLookup.nameOf(target));
        });
    }

    public void unban(Player owner, UUID target) {
        Optional<Box> owned = requireOwner(owner);
        if (owned.isEmpty()) {
            return;
        }
        Box box = owned.get();
        if (!box.isBanned(target)) {
            messages.send(owner, "ban.not-banned");
            return;
        }
        box.unban(target);
        store.save(box);
        messages.send(owner, "ban.unbanned", "player", PlayerLookup.nameOf(target));
    }

    public void unbanByName(Player owner, String targetName) {
        sync.accept(PlayerLookup.resolve(targetName), opt -> {
            if (opt.isEmpty()) {
                messages.send(owner, "general.player-not-found", "player", targetName);
                return;
            }
            unban(owner, opt.get());
        });
    }

    public void setHome(Player player) {
        Optional<Box> owned = requireOwner(player);
        if (owned.isEmpty()) {
            return;
        }
        Box box = owned.get();
        if (!insideBox(player, box)) {
            messages.send(player, "protection.denied");
            return;
        }
        Location l = player.getLocation();
        box.home(new BoxHome(l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch()));
        store.save(box);
        messages.send(player, "box.home-set");
    }

    public void home(Player player) {
        Optional<Box> current = store.boxOf(player.getUniqueId());
        if (current.isEmpty()) {
            messages.send(player, "box.not-member");
            return;
        }
        Optional<BoxHome> home = current.get().home();
        if (home.isEmpty()) {
            messages.send(player, "box.home-not-set");
            return;
        }
        BoxHome h = home.get();
        Location loc = new Location(Bukkit.getWorld(h.world()), h.x(), h.y(), h.z(), h.yaw(), h.pitch());
        Box box = current.get();
        player.teleportAsync(loc).thenRun(() -> showBorderAfterTeleport(player, box));
        messages.send(player, "box.home-teleported");
    }

    public void teleportToBox(Player player) {
        Optional<Box> current = store.boxOf(player.getUniqueId());
        if (current.isEmpty()) {
            messages.send(player, "box.not-member");
            return;
        }
        Box box = current.get();
        Optional<BoxHome> home = box.home();
        if (home.isPresent()) {
            BoxHome h = home.get();
            player.teleportAsync(new Location(Bukkit.getWorld(h.world()), h.x(), h.y(), h.z(), h.yaw(), h.pitch()))
                    .thenRun(() -> showBorderAfterTeleport(player, box));
            messages.send(player, "box.teleported");
            return;
        }
        terrain.safeLocationAsync(box).thenAccept(loc -> {
            player.teleportAsync(loc).thenRun(() -> showBorderAfterTeleport(player, box));
            messages.send(player, "box.teleported");
        });
    }

    /**
     * Sends the box border one tick after the teleport future resolves. The vanilla
     * client drops the per-player world border while it processes the teleport's
     * position + chunk sync, so a border pushed before that completes gets wiped —
     * deferring a tick guarantees ours is the last packet the client applies.
     */
    private void showBorderAfterTeleport(Player player, Box box) {
        sync.later(1L, () -> {
            if (player.isOnline()) {
                borders.show(player, box);
            }
        });
    }

    /**
     * Loads the player's box on demand: pre-generates its chunks asynchronously
     * so the world is ready, then teleports in. Box chunks are never force-loaded
     * at join, so this is the entry point that brings an island online.
     */
    public void go(Player player) {
        Optional<Box> current = store.boxOf(player.getUniqueId());
        if (current.isEmpty()) {
            messages.send(player, "box.not-member");
            return;
        }
        Box box = current.get();
        World world = Bukkit.getWorld(box.world());
        if (world == null) {
            messages.send(player, "box.reset-failed");
            return;
        }
        messages.send(player, "box.loading");
        Region r = box.region();
        List<CompletableFuture<?>> pending = new ArrayList<>();
        for (int cx = r.minX() >> 4; cx <= (r.maxX() >> 4); cx++) {
            for (int cz = r.minZ() >> 4; cz <= (r.maxZ() >> 4); cz++) {
                pending.add(world.getChunkAtAsync(cx, cz));
            }
        }
        CompletableFuture.allOf(pending.toArray(new CompletableFuture[0])).whenComplete((v, err) -> sync.run(() -> {
            if (player.isOnline()) {
                // Presence listener adds the chunk ticket + border on arrival;
                // teleportToBox handles home/safe-spot resolution and messaging.
                teleportToBox(player);
            }
        }));
    }

    /** Teleports a player to the configured global spawn (or world spawn fallback). */
    public void spawn(Player player) {
        Location target = config.serverSpawn();
        if (target == null) {
            target = Bukkit.getWorlds().getFirst().getSpawnLocation();
        }
        Location destination = target;
        destination.getWorld().getChunkAtAsync(destination).whenComplete((c, err) -> sync.run(() -> {
            if (player.isOnline()) {
                player.teleportAsync(destination);
                borders.clear(player);
                messages.send(player, "spawn.teleported");
            }
        }));
    }

    /** Admin: stores the player's current location as the global server spawn. */
    public void setServerSpawn(Player player) {
        config.setServerSpawn(player.getLocation());
        messages.send(player, "spawn.set");
    }

    public void invite(Player owner, String targetName) {
        Optional<Box> owned = requireOwner(owner);
        if (owned.isEmpty()) {
            return;
        }
        Box box = owned.get();
        Player target = Bukkit.getPlayerExact(targetName);
        if (target == null) {
            messages.send(owner, "general.player-not-found", "player", targetName);
            return;
        }
        if (target.getUniqueId().equals(owner.getUniqueId())) {
            messages.send(owner, "invite.cannot-self");
            return;
        }
        if (box.isMember(target.getUniqueId())) {
            messages.send(owner, "invite.already-member", "player", target.getName());
            return;
        }
        if (box.isBanned(target.getUniqueId())) {
            messages.send(owner, "invite.banned", "player", target.getName());
            return;
        }
        invites.create(box, owner.getUniqueId(), target.getUniqueId());
        messages.send(owner, "invite.sent", "player", target.getName());
        if (store.hasBox(target.getUniqueId())) {
            messages.send(target, "invite.target-has-box", "name", box.name());
        } else {
            messages.send(target, "invite.received",
                    "owner", owner.getName(), "name", box.name(),
                    "seconds", config.inviteExpirySeconds());
        }
    }

    public void acceptInvite(Player player, String boxName) {
        Optional<BoxInvite> invite = invites.find(player.getUniqueId(), boxName);
        if (invite.isEmpty()) {
            messages.send(player, "invite.expired");
            return;
        }
        if (store.hasBox(player.getUniqueId())) {
            messages.send(player, "invite.target-has-box", "name", invite.get().boxName());
            return;
        }
        Optional<Box> box = store.byId(invite.get().boxId());
        if (box.isEmpty()) {
            messages.send(player, "invite.expired");
            invites.remove(player.getUniqueId(), invite.get().boxId());
            return;
        }
        Box target = box.get();
        target.addMember(player.getUniqueId(), BoxRole.MEMBER);
        store.linkMember(player.getUniqueId(), target);
        store.save(target);
        invites.clearTarget(player.getUniqueId());
        messages.send(player, "invite.accepted", "name", target.name());
    }

    public void refuseInvite(Player player, String boxName) {
        Optional<BoxInvite> invite = invites.find(player.getUniqueId(), boxName);
        if (invite.isEmpty()) {
            messages.send(player, "invite.none");
            return;
        }
        invites.remove(player.getUniqueId(), invite.get().boxId());
        messages.send(player, "invite.refused");
    }

    public void adminSetLevel(Box box, int newLevel) {
        box.level(Math.max(1, newLevel));
        store.save(box);
    }

    public void adminDelete(Box box) {
        eraseBox(box);
    }

    /**
     * Admin reset: same as a player's {@code /box reset} — relocates the box to a
     * fresh natural site, wipes the old build and drops it to level 1 — so the box
     * actually moves to clean terrain instead of merely resetting its level.
     */
    public void adminReset(Box box) {
        World world = Bukkit.getWorld(box.world());
        if (world == null) {
            plugin.getLogger().warning("Admin reset skipped: box world not loaded for " + box.name());
            return;
        }
        relocateBox(box, world, null);
    }

    public void teleportTo(Player player, Box box) {
        terrain.safeLocationAsync(box).thenAccept(player::teleportAsync);
    }

    private TerrainService.CellReservation reservation() {
        return new TerrainService.CellReservation() {
            @Override
            public boolean reserve(long cellKey) {
                return store.reserveCell(cellKey);
            }

            @Override
            public void release(long cellKey) {
                store.releaseCell(cellKey);
            }
        };
    }

    private BoxHome homeAt(Location l) {
        return new BoxHome(l.getWorld().getName(), l.getX(), l.getY(), l.getZ(), l.getYaw(), l.getPitch());
    }

    /**
     * The Y to rebuild a reset platform at: the ground beneath the box's stored
     * spawn (set when the box was created), falling back to the natural surface
     * just outside the claim for legacy boxes that predate stored homes.
     *
     * <p>The stored-home path is instant. The legacy fallback probes the four
     * claim corners with {@code getHighestBlockYAt}; those columns sit just
     * outside the box and are often in chunks the player abandoned long ago, so
     * the corner chunks are loaded asynchronously first — reading them straight
     * off the main thread would force-load and stall the tick. The async-chunk
     * future resolves on the main thread, so the height reads stay main-thread
     * with the chunks resident.</p>
     */
    private CompletableFuture<Integer> resetFloorY(World world, Box box) {
        Optional<BoxHome> home = box.home();
        if (home.isPresent()) {
            return CompletableFuture.completedFuture((int) Math.floor(home.get().y()) - 1);
        }
        Region r = box.region();
        int[][] corners = {
                {r.minX() - 2, r.minZ() - 2}, {r.maxX() + 2, r.minZ() - 2},
                {r.minX() - 2, r.maxZ() + 2}, {r.maxX() + 2, r.maxZ() + 2}
        };
        List<CompletableFuture<?>> loads = new ArrayList<>(corners.length);
        for (int[] c : corners) {
            loads.add(world.getChunkAtAsync(c[0] >> 4, c[1] >> 4));
        }
        return CompletableFuture.allOf(loads.toArray(new CompletableFuture[0])).thenApply(v ->
                Math.min(
                        Math.min(world.getHighestBlockYAt(corners[0][0], corners[0][1]),
                                world.getHighestBlockYAt(corners[1][0], corners[1][1])),
                        Math.min(world.getHighestBlockYAt(corners[2][0], corners[2][1]),
                                world.getHighestBlockYAt(corners[3][0], corners[3][1]))));
    }

    private Optional<Box> requireOwner(Player player) {
        Optional<Box> box = store.ownerBox(player.getUniqueId());
        if (box.isEmpty()) {
            messages.send(player, "box.none");
            return Optional.empty();
        }
        return box;
    }

    public boolean insideBox(Player player, Box box) {
        Location l = player.getLocation();
        return box.region().contains(l.getWorld().getName(), l.getBlockX(), l.getBlockZ());
    }

    /** Re-show the border to every online member currently standing in the box. */
    private void refreshBordersInside(Box box) {
        for (var m : box.members()) {
            Player member = Bukkit.getPlayer(m.playerId());
            if (member != null && insideBox(member, box)) {
                borders.show(member, box);
            }
        }
    }
}
