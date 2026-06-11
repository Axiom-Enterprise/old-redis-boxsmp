package com.boxsmp.plugin.box;

import com.boxsmp.api.box.Box;
import com.boxsmp.api.box.BoxDimensions;
import com.boxsmp.api.box.BoxMember;
import com.boxsmp.api.box.BoxRole;
import com.boxsmp.api.event.BoxCreateEvent;
import com.boxsmp.api.event.BoxDeleteEvent;
import com.boxsmp.api.event.BoxExpandEvent;
import com.boxsmp.api.event.BoxResetEvent;
import com.boxsmp.api.event.BoxWorldLoadEvent;
import com.boxsmp.api.geometry.BoxHome;
import com.boxsmp.api.invite.BoxInvite;
import com.boxsmp.plugin.config.Messages;
import com.boxsmp.plugin.config.PluginConfig;
import com.boxsmp.plugin.economy.EconomyHook;
import com.boxsmp.plugin.invite.InviteService;
import com.boxsmp.plugin.util.PlayerLookup;
import com.boxsmp.plugin.util.Sync;
import com.boxsmp.plugin.world.BorderService;
import com.boxsmp.plugin.world.BoxBuilder;
import com.boxsmp.plugin.world.BoxWorldManager;
import com.boxsmp.plugin.world.WorldName;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.plugin.java.JavaPlugin;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;

public final class BoxService {

    private final JavaPlugin plugin;
    private final PluginConfig config;
    private final BoxStore store;
    private final BoxWorldManager worlds;
    private final BoxBuilder builder;
    private final BorderService borders;
    private final EconomyHook economy;
    private final InviteService invites;
    private final Messages messages;
    private final Sync sync;
    private final Map<UUID, Long> pendingReset = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> pendingReturn = new ConcurrentHashMap<>();

    public BoxService(JavaPlugin plugin, PluginConfig config, BoxStore store, BoxWorldManager worlds,
                      BoxBuilder builder, BorderService borders, EconomyHook economy, InviteService invites,
                      Messages messages, Sync sync) {
        this.plugin = plugin;
        this.config = config;
        this.store = store;
        this.worlds = worlds;
        this.builder = builder;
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

    public BoxWorldManager worlds() {
        return worlds;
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

        UUID id = UUID.randomUUID();
        Box box = new Box(id, trimmed, uuid, 1, WorldName.of(id),
                0, 0, config.worldSettings().spawnX(), config.worldSettings().spawnZ(), Instant.now());
        box.addMember(uuid, BoxRole.OWNER);
        store.index(box);
        store.save(box);

        worlds.provision(box).whenComplete((world, error) -> sync.run(() -> {
            if (error != null || world == null) {
                store.unindex(box);
                store.deletePersistent(box.id());
                plugin.getLogger().log(Level.SEVERE, "Failed to provision box world for " + player.getName(),
                        error);
                messages.send(player, "box.create-failed");
                return;
            }
            builder.buildStarter(world);
            borders.apply(world, box);
            if (player.isOnline()) {
                player.teleportAsync(builder.spawnLocation(world));
                messages.send(player, "box.created", "name", box.name());
            }
            fire(new BoxCreateEvent(box, uuid));
        }));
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
        int previous = box.level();
        box.level(previous + 1);
        store.save(box);
        worlds.activeWorld(box).ifPresent(world -> borders.apply(world, box));
        messages.send(player, "expand.success",
                "size", box.sizeLabel(), "level", box.level(), "cost", economy.format(cost));
        fire(new BoxExpandEvent(box, previous, box.level()));
    }

    public void disband(Player player) {
        Optional<Box> owned = requireOwner(player);
        if (owned.isEmpty()) {
            return;
        }
        Box box = owned.get();
        evacuate(box);
        store.unindex(box);
        store.deletePersistent(box.id());
        worlds.delete(box).whenComplete((ignored, error) -> reportWorldError(error, "delete", box));
        messages.send(player, "box.disbanded");
        fire(new BoxDeleteEvent(box));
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
        performReset(box, player);
    }

    private void performReset(Box box, Player notify) {
        evacuate(box);
        box.level(1);
        box.home(null);
        store.save(box);
        worlds.reset(box).whenComplete((world, error) -> sync.run(() -> {
            if (error != null || world == null) {
                plugin.getLogger().log(Level.SEVERE, "Failed to reset box world " + box.world(), error);
                if (notify != null && notify.isOnline()) {
                    messages.send(notify, "box.create-failed");
                }
                return;
            }
            builder.buildStarter(world);
            borders.apply(world, box);
            if (notify != null && notify.isOnline()) {
                notify.teleportAsync(builder.spawnLocation(world));
                messages.send(notify, "box.reset");
            }
            fire(new BoxResetEvent(box));
        }));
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
        if (insideBox(player, box)) {
            player.teleport(mainSpawn());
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
        if (member != null && insideBox(member, box)) {
            member.teleport(mainSpawn());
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
                victim.teleport(mainSpawn());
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
        enterBox(player, current.get(), "box.home-teleported");
    }

    public void teleportToBox(Player player) {
        Optional<Box> current = store.boxOf(player.getUniqueId());
        if (current.isEmpty()) {
            messages.send(player, "box.not-member");
            return;
        }
        enterBox(player, current.get(), "box.teleported");
    }

    public void teleportTo(Player player, Box box) {
        enterBox(player, box, "box.teleported");
    }

    public void rememberReturn(Player player) {
        store.boxByWorld(player.getWorld().getName())
                .ifPresent(box -> pendingReturn.put(player.getUniqueId(), box.id()));
    }

    public void restoreReturn(Player player) {
        UUID boxId = pendingReturn.remove(player.getUniqueId());
        if (boxId == null) {
            return;
        }
        store.byId(boxId).ifPresent(box -> enterBox(player, box, "box.welcome-back"));
    }

    private void enterBox(Player player, Box box, String successKey) {
        if (box.isBanned(player.getUniqueId())) {
            messages.send(player, "box.banned-enter");
            return;
        }
        worlds.load(box).whenComplete((world, error) -> sync.run(() -> {
            if (error != null || world == null) {
                plugin.getLogger().log(Level.SEVERE, "Failed to load box world " + box.world(), error);
                messages.send(player, "box.load-failed");
                return;
            }
            borders.apply(world, box);
            if (player.isOnline()) {
                player.teleportAsync(targetLocation(world, box));
                messages.send(player, successKey);
            }
            fire(new BoxWorldLoadEvent(box, world));
        }));
    }

    private Location targetLocation(World world, Box box) {
        Optional<BoxHome> home = box.home();
        if (home.isPresent()) {
            BoxHome h = home.get();
            return new Location(world, h.x(), h.y(), h.z(), h.yaw(), h.pitch());
        }
        return builder.spawnLocation(world);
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
        int previous = box.level();
        box.level(Math.max(1, newLevel));
        store.save(box);
        worlds.activeWorld(box).ifPresent(world -> borders.apply(world, box));
        fire(new BoxExpandEvent(box, previous, box.level()));
    }

    public void adminDelete(Box box) {
        evacuate(box);
        store.unindex(box);
        store.deletePersistent(box.id());
        worlds.delete(box).whenComplete((ignored, error) -> reportWorldError(error, "delete", box));
        fire(new BoxDeleteEvent(box));
    }

    public void adminReset(Box box) {
        performReset(box, Bukkit.getPlayer(box.owner()));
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
        return player.getWorld().getName().equals(box.world());
    }

    private void evacuate(Box box) {
        Location spawn = mainSpawn();
        for (BoxMember member : box.members()) {
            Player online = Bukkit.getPlayer(member.playerId());
            if (online != null && insideBox(online, box)) {
                online.teleport(spawn);
            }
        }
        for (Player online : Bukkit.getOnlinePlayers()) {
            if (online.getWorld().getName().equals(box.world())) {
                online.teleport(spawn);
            }
        }
    }

    private Location mainSpawn() {
        World world = Bukkit.getWorld(config.spawnWorld());
        if (world == null) {
            world = Bukkit.getWorlds().getFirst();
        }
        return world.getSpawnLocation();
    }

    private void reportWorldError(Throwable error, String action, Box box) {
        if (error != null) {
            plugin.getLogger().log(Level.SEVERE, "Failed to " + action + " box world " + box.world(), error);
        }
    }

    private void fire(Event event) {
        sync.run(() -> Bukkit.getPluginManager().callEvent(event));
    }
}
