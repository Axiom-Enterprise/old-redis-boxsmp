package com.boxsmp.plugin;

import com.boxsmp.api.repository.BoxRepository;
import com.boxsmp.persistence.RepositoryFactory;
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
import com.boxsmp.plugin.region.BoxRejoinListener;
import com.boxsmp.plugin.region.BypassService;
import com.boxsmp.plugin.region.PlayerSessionListener;
import com.boxsmp.plugin.region.ProtectionListener;
import com.boxsmp.plugin.util.Sync;
import com.boxsmp.plugin.world.BorderService;
import com.boxsmp.plugin.world.BoxBuilder;
import com.boxsmp.plugin.world.BoxWorldFactory;
import com.boxsmp.plugin.world.BoxWorldManager;
import com.boxsmp.plugin.world.WorldSettings;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

public final class BoxSmpPlugin extends JavaPlugin {

    private PluginConfig config;
    private Messages messages;
    private GuiConfig guiConfig;
    private ExecutorService storageExecutor;
    private BoxRepository repository;
    private BoxStore store;
    private InviteService invites;
    private EconomyHook economy;
    private BoxWorldManager worldManager;

    @Override
    public void onEnable() {
        this.config = new PluginConfig(this);
        this.messages = new Messages(this);
        this.guiConfig = new GuiConfig(this);
        this.storageExecutor = newStorageExecutor(config.storageThreads());

        this.repository = RepositoryFactory.create(config.storageSettings(), storageExecutor);
        try {
            repository.initialize().join();
        } catch (Exception e) {
            getLogger().severe("Failed to initialise storage: " + e.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

        this.store = new BoxStore(repository);
        store.loadAll().join();
        getLogger().info("Loaded " + store.size() + " boxes.");

        Sync sync = new Sync(this);
        WorldSettings worldSettings = config.worldSettings();
        this.worldManager = BoxWorldFactory.create(worldSettings, config.slimeFilePath(), sync,
                storageExecutor, getLogger());
        getLogger().info("Box world backend: " + worldManager.backendName() + ".");

        BoxBuilder builder = new BoxBuilder(this, worldSettings);
        BorderService borders = new BorderService();
        this.economy = new EconomyHook();
        economy.setup(this);
        this.invites = new InviteService(config.inviteExpirySeconds());
        BypassService bypass = new BypassService();

        BoxService boxService = new BoxService(this, config, store, worldManager, builder,
                borders, economy, invites, messages, sync);
        GuiContext gui = new GuiContext(this, boxService, messages, guiConfig);

        registerListeners(store, bypass, borders, boxService);
        registerCommands(boxService, gui, store, bypass, sync);
        registerPlaceholders();

        getServer().getScheduler().runTaskTimer(this, invites::sweep, 600L, 600L);

        getLogger().info("BoxSMP enabled (storage=" + config.storageSettings().type() + ").");
    }

    @Override
    public void onDisable() {
        if (worldManager != null) {
            try {
                worldManager.shutdown().get(30, TimeUnit.SECONDS);
            } catch (Exception e) {
                getLogger().warning("Failed to cleanly shut down box worlds: " + e.getMessage());
            }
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

    private void registerListeners(BoxStore store, BypassService bypass, BorderService borders, BoxService boxService) {
        var pm = getServer().getPluginManager();
        pm.registerEvents(new GuiListener(), this);
        pm.registerEvents(new ProtectionListener(store, bypass, messages), this);
        pm.registerEvents(new PlayerSessionListener(bypass, invites), this);
        pm.registerEvents(new BoxPresenceListener(store, worldManager, borders), this);
        pm.registerEvents(new BoxRejoinListener(this, boxService), this);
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
            new BoxPlaceholders(store, getPluginMeta().getVersion()).register();
            getLogger().info("Registered PlaceholderAPI expansion 'boxsmp'.");
        }
    }

    private ExecutorService newStorageExecutor(int threads) {
        ThreadFactory factory = new ThreadFactory() {
            private final AtomicInteger counter = new AtomicInteger();

            @Override
            public Thread newThread(Runnable r) {
                Thread thread = new Thread(r, "BoxSMP-Storage-" + counter.incrementAndGet());
                thread.setDaemon(true);
                return thread;
            }
        };
        return Executors.newFixedThreadPool(threads, factory);
    }
}
