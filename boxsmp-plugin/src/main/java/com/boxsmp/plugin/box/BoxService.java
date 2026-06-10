package com.boxsmp.plugin.box;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.box.BoxDimensions;
import com.boxsmp.api.box.BoxRole;
import com.boxsmp.api.geometry.BoxHome;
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
        // Async: find a dry, sky-lit site, then build, persist, teleport and
        // place the starter content — never blocks the server.
        terrain.findSite(allocator, store.occupiedCells()).thenAccept(site -> {
            Box box = new Box(UUID.randomUUID(), boxName, uuid, 1, config.boxWorld(),
                    site.gridX(), site.gridZ(), site.centerX(), site.centerZ(), Instant.now());
            box.addMember(uuid, BoxRole.OWNER);
            store.index(box);
            store.save(box);

            terrain.placeStarter(box, site.spawn());
            if (player.isOnline()) {
                player.teleportAsync(site.spawn());
                borders.show(player, box);
                messages.send(player, "box.created", "name", box.name());
            }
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
        messages.send(player, "box.clearing");
        // Allocate a fresh cell (current one is still occupied, so a different
        // location is chosen), then move the box there and teleport.
        terrain.findSite(allocator, store.occupiedCells()).thenAccept(site -> {
            store.unindex(box);
            box.relocate(site.gridX(), site.gridZ(), site.centerX(), site.centerZ());
            box.level(1);
            store.index(box);
            store.save(box);

            terrain.placeStarter(box, site.spawn());
            if (player.isOnline()) {
                player.teleportAsync(site.spawn());
                borders.show(player, box);
            }
            messages.send(player, "box.reset");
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
