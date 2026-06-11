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
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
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
        if (!BoxDimensions.canGrow(box.level())) {
            messages.send(player, "expand.maxed");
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
        borders.show(player, box);
        store.save(box);
        messages.send(player, "expand.success",
                "size", box.sizeLabel(), "level", box.level(), "cost", economy.format(cost));
    }

    public void disband(Player player) {
        Optional<Box> owned = requireOwner(player);
        if (owned.isEmpty()) {
            return;
        }
        Box box = owned.get();

        Location spawn = Bukkit.getWorlds().getFirst().getSpawnLocation();
        box.members().forEach(m -> {
            Player member = Bukkit.getPlayer(m.playerId());
            if (member != null) {
                borders.clear(member);
                if (insideBox(member, box)) {
                    member.teleport(spawn);
                }
            }
        });
        store.unindex(box);
        store.deletePersistent(box.id());
        messages.send(player, "box.disbanded");
    }

    public void reset(Player player) {
        Optional<Box> owned = requireOwner(player);
        if (owned.isEmpty()) {
            return;
        }
        long window = config.resetConfirmSeconds() * 1000L;
        pendingReset.put(player.getUniqueId(), System.currentTimeMillis() + window);
        messages.send(player, "box.reset-confirm", "seconds", config.resetConfirmSeconds());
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
        messages.send(player, "box.clearing");

        // Reset moves the box to a fresh, untouched natural site so it always sits
        // on normal terrain (Paper 1.21 can't regenerate a chunk in place), strips
        // the old build back to the natural ground, and drops the level to 1. The
        // new cell is reserved atomically, so a reset can never collide with another box.
        terrain.findSite(allocator, store.occupiedOrReservedCells(), reservation()).thenAccept(site -> {
            Region oldRegion = box.region();
            int oldFloorY = resetFloorY(world, box); // read before relocate() clears the home
            Location holding = Bukkit.getWorlds().getFirst().getSpawnLocation();
            box.members().forEach(m -> {
                Player member = Bukkit.getPlayer(m.playerId());
                if (member != null && insideBox(member, box)) {
                    borders.clear(member);
                    member.teleport(holding);
                }
            });
            terrain.clearAbove(world, oldRegion, oldFloorY); // remove the abandoned build (background)

            store.unindex(box);
            box.relocate(site.gridX(), site.gridZ(), site.centerX(), site.centerZ());
            box.level(1);
            box.home(homeAt(site.spawn()));
            store.index(box); // claims the new cell, releases the reservation
            store.save(box);

            terrain.placeStarter(box, site.spawn());
            if (player.isOnline()) {
                player.teleportAsync(site.spawn()).thenRun(() -> {
                    borders.show(player, box);
                    messages.send(player, "box.reset");
                });
            }
        }).exceptionally(error -> {
            plugin.getLogger().severe("Box reset failed for " + player.getName() + ": " + error.getMessage());
            if (player.isOnline()) {
                messages.send(player, "box.reset-failed");
            }
            return null;
        });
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
        player.teleportAsync(loc);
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
            player.teleportAsync(new Location(Bukkit.getWorld(h.world()), h.x(), h.y(), h.z(), h.yaw(), h.pitch()));
            borders.show(player, box);
            messages.send(player, "box.teleported");
            return;
        }
        terrain.safeLocationAsync(box).thenAccept(loc -> {
            player.teleportAsync(loc);
            borders.show(player, box);
            messages.send(player, "box.teleported");
        });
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
        Location spawn = Bukkit.getWorlds().getFirst().getSpawnLocation();
        box.members().forEach(m -> {
            Player member = Bukkit.getPlayer(m.playerId());
            if (member != null) {
                borders.clear(member);
                if (insideBox(member, box)) {
                    member.teleport(spawn);
                }
            }
        });
        store.unindex(box);
        store.deletePersistent(box.id());
    }

    public void adminReset(Box box) {
        box.level(1);
        store.save(box);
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
     */
    private int resetFloorY(World world, Box box) {
        Optional<BoxHome> home = box.home();
        if (home.isPresent()) {
            return (int) Math.floor(home.get().y()) - 1;
        }
        Region r = box.region();
        return Math.min(
                Math.min(world.getHighestBlockYAt(r.minX() - 2, r.minZ() - 2),
                        world.getHighestBlockYAt(r.maxX() + 2, r.minZ() - 2)),
                Math.min(world.getHighestBlockYAt(r.minX() - 2, r.maxZ() + 2),
                        world.getHighestBlockYAt(r.maxX() + 2, r.maxZ() + 2)));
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
}
