package com.boxsmp.plugin;

import com.boxsmp.api.repository.BoxRepository;
import com.boxsmp.persistence.RepositoryFactory;
import com.boxsmp.plugin.box.BoxAllocator;
import com.boxsmp.plugin.box.BoxService;
import com.boxsmp.plugin.box.BoxStore;
import com.boxsmp.plugin.command.CommandRegistrar;
import com.boxsmp.plugin.config.GuiConfig;
import com.boxsmp.plugin.config.Messages;
import com.boxsmp.plugin.config.PluginConfig;
import com.boxsmp.plugin.economy.EconomyHook;
import com.boxsmp.plugin.gui.GuiContext;
import com.boxsmp.plugin.gui.GuiListener;
import com.boxsmp.plugin.invite.InviteService;
import com.boxsmp.plugin.placeholder.BoxPlaceholders;
import com.boxsmp.plugin.region.BoxPresenceListener;
import com.boxsmp.plugin.region.BypassService;
import com.boxsmp.plugin.region.PlayerSessionListener;
import com.boxsmp.plugin.region.ProtectionListener;
import com.boxsmp.plugin.util.Sync;
import com.boxsmp.plugin.world.BorderService;
import com.boxsmp.plugin.world.BoxChunkService;
import com.boxsmp.plugin.world.TerrainService;
import com.github.retrooper.packetevents.PacketEvents;
import io.github.retrooper.packetevents.factory.spigot.SpigotPacketEventsBuilder;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;

public final class BoxSmpPlugin extends JavaPlugin {

    private PluginConfig config;
    private Messages messages;
    private GuiConfig guiConfig;
    private ExecutorService storageExecutor;
    private BoxRepository repository;
    private BoxStore store;
    private InviteService invites;
    private EconomyHook economy;

    @Override
    public void onLoad() {
        // PacketEvents must be built and loaded in onLoad; init() happens in onEnable.
        PacketEvents.setAPI(SpigotPacketEventsBuilder.build(this));
        PacketEvents.getAPI().load();
    }

    @Override
    public void onEnable() {
        PacketEvents.getAPI().init();
        this.config = new PluginConfig(this);
        this.messages = new Messages(this);
        this.guiConfig = new GuiConfig(this);
        ensureBoxWorld(config.boxWorld());
        this.storageExecutor = newStorageExecutor(config.storageThreads());

        this.repository = RepositoryFactory.create(config.storageSettings(), storageExecutor);
        try {
            repository.initialize().join();
        } catch (Exception e) {
            getLogger().severe("Failed to initialise storage: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        BoxAllocator allocator = new BoxAllocator(config);
        this.store = new BoxStore(repository, allocator.grid());
        store.loadAll().join();
        int purged = store.purgeForeignWorlds(config.boxWorld());
        if (purged > 0) {
            getLogger().info("Purged " + purged + " orphaned box(es) from a previous world backend.");
        }
        getLogger().info("Loaded " + store.size() + " boxes.");

        Sync sync = new Sync(this);
        TerrainService terrain = new TerrainService(this, config);
        BoxChunkService chunkService = new BoxChunkService(this);
        BorderService borders = new BorderService();
        this.economy = new EconomyHook();
        economy.setup(this);
        this.invites = new InviteService(config.inviteExpirySeconds());
        BypassService bypass = new BypassService();

        BoxService boxService = new BoxService(this, config, store, allocator, terrain,
                borders, economy, invites, messages, sync);
        GuiContext gui = new GuiContext(this, boxService, messages, guiConfig);

        registerListeners(store, bypass, invites, boxService, chunkService, borders);
        registerCommands(boxService, gui, store, bypass, sync);
        registerPlaceholders();

        getServer().getScheduler().runTaskTimer(this, invites::sweep, 600L, 600L);

        getLogger().info("BoxSMP enabled (storage=" + config.storageSettings().type() + ").");
    }

    @Override
    public void onDisable() {
        if (PacketEvents.getAPI() != null) {
            PacketEvents.getAPI().terminate();
        }
        if (repository != null) {
            repository.close();
        }
        if (storageExecutor != null) {
            storageExecutor.shutdown();
            try {
                if (!storageExecutor.awaitTermination(10, TimeUnit.SECONDS)) {
                    storageExecutor.shutdownNow();
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }
    }

    private void registerListeners(BoxStore store, BypassService bypass, InviteService invites,
                                   BoxService boxService, BoxChunkService chunkService, BorderService borders) {
        var pm = getServer().getPluginManager();
        pm.registerEvents(new GuiListener(), this);
        pm.registerEvents(new ProtectionListener(store, bypass, messages), this);
        pm.registerEvents(new PlayerSessionListener(bypass, invites), this);
        pm.registerEvents(new BoxPresenceListener(store, chunkService, borders, config, this), this);
    }

    private void ensureBoxWorld(String name) {
        World world = getServer().getWorld(name);
        if (world != null) {
            return;
        }
        getLogger().info("Box world '" + name + "' is not loaded; creating it as a normal world...");
        World created = new WorldCreator(name)
                .environment(World.Environment.NORMAL)
                .createWorld();
        if (created == null) {
            getLogger().severe("Could not create box world '" + name + "'.");
        }
    }

    private void registerCommands(BoxService boxService, GuiContext gui, BoxStore store,
                                  BypassService bypass, Sync sync) {
        CommandRegistrar.register(this, boxService, store, messages, gui, bypass, invites, sync, () -> {
            config.reload();
            messages.reload();
            guiConfig.reload();
        });
    }

    private void registerPlaceholders() {
        if (getServer().getPluginManager().getPlugin("PlaceholderAPI") != null) {
            new BoxPlaceholders(store, config, economy, getPluginMeta().getVersion()).register();
            getLogger().info("Registered PlaceholderAPI expansion 'boxsmp'.");
        }
    }

    private ExecutorService newStorageExecutor(int threads) {
        ThreadFactory factory = new ThreadFactory() {
            private int counter = 0;

            @Override
            public synchronized Thread newThread(Runnable r) {
                Thread thread = new Thread(r, "BoxSMP-Storage-" + (++counter));
                thread.setDaemon(true);
                return thread;
            }
        };
        return Executors.newFixedThreadPool(threads, factory);
    }
}
