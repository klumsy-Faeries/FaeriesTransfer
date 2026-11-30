package com.faeries.cosmeticcoins;

import com.faeries.cosmeticcoins.command.AdminCommand;
import com.faeries.cosmeticcoins.command.CoinsCommand;
import com.faeries.cosmeticcoins.command.ShopCommand;
import com.faeries.cosmeticcoins.command.TurnInCommand;
import com.faeries.cosmeticcoins.config.ConfigManager;
import com.faeries.cosmeticcoins.config.ItemFactory;
import com.faeries.cosmeticcoins.config.Settings;
import com.faeries.cosmeticcoins.listener.ConnectionListener;
import com.faeries.cosmeticcoins.listener.NpcListener;
import com.faeries.cosmeticcoins.menu.MenuListener;
import com.faeries.cosmeticcoins.menu.MenuManager;
import com.faeries.cosmeticcoins.nexo.NexoApiHook;
import com.faeries.cosmeticcoins.nexo.NexoHook;
import com.faeries.cosmeticcoins.placeholder.CoinsExpansion;
import com.faeries.cosmeticcoins.service.AccountCache;
import com.faeries.cosmeticcoins.service.AdminService;
import com.faeries.cosmeticcoins.service.DeliveryService;
import com.faeries.cosmeticcoins.service.LocalFallbackStore;
import com.faeries.cosmeticcoins.service.ShopService;
import com.faeries.cosmeticcoins.service.TransactionLog;
import com.faeries.cosmeticcoins.service.TurnInService;
import com.faeries.cosmeticcoins.storage.Database;
import com.faeries.cosmeticcoins.storage.PlayerAccount;
import com.faeries.cosmeticcoins.storage.SqlStorage;
import com.faeries.cosmeticcoins.util.CoinFormat;
import com.faeries.cosmeticcoins.util.Scheduling;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;

public final class CosmeticCoinsPlugin extends JavaPlugin {

    private ConfigManager config;
    private final CoinFormat coinFormat = new CoinFormat();
    private Scheduling scheduling;
    private NexoApiHook nexo;
    private ItemFactory items;
    private Database database;
    private SqlStorage storage;
    private AccountCache cache;
    private TransactionLog log;
    private LocalFallbackStore fallback;
    private DeliveryService delivery;
    private TurnInService turnIn;
    private ShopService shop;
    private AdminService admin;
    private MenuManager menus;
    private CoinsExpansion expansion;
    private ScheduledTask refreshTask;
    private ScheduledTask sweepTask;
    private volatile boolean storageReady;

    @Override
    public void onEnable() {
        config = new ConfigManager(this);
        try {
            config.load();
        } catch (RuntimeException e) {
            getLogger().log(Level.SEVERE, "Could not load configuration; disabling.", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        coinFormat.setGrouping(config.settings().coinGrouping);
        scheduling = new Scheduling(this);
        nexo = new NexoApiHook(getLogger());
        items = new ItemFactory(nexo, getLogger());

        Settings settings = config.settings();
        try {
            database = new Database(settings.database, getLogger());
            storage = new SqlStorage(settings.database.tablePrefix());
            database.supplyNow(c -> {
                storage.createSchema(c);
                return null;
            });
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Could not connect to the database (" + settings.database.effectiveJdbcUrl()
                    + "). Check config.yml; disabling.", e);
            if (database != null) {
                database.close();
            }
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        storageReady = true;

        cache = new AccountCache();
        log = new TransactionLog(config, getLogger(), getDataFolder());
        fallback = new LocalFallbackStore(getDataFolder(), getLogger());
        delivery = new DeliveryService(config, database, storage, fallback, scheduling, getLogger());
        turnIn = new TurnInService(config, nexo, database, storage, cache, delivery, log, scheduling, getLogger());
        shop = new ShopService(config, items, database, storage, cache, delivery, log, scheduling, getLogger());
        admin = new AdminService(config, database, storage, cache, log);
        menus = new MenuManager(this);

        getServer().getPluginManager().registerEvents(nexo, this);
        getServer().getPluginManager().registerEvents(new MenuListener(), this);
        getServer().getPluginManager().registerEvents(new ConnectionListener(this), this);
        getServer().getPluginManager().registerEvents(new NpcListener(this), this);

        registerCommand("turnin", new TurnInCommand(this));
        registerCommand("coinshop", new ShopCommand(this));
        registerCommand("coins", new CoinsCommand(this));
        registerCommand("cosmeticcoins", new AdminCommand(this));

        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            try {
                expansion = new CoinsExpansion(this);
                expansion.register();
                getLogger().info("Registered PlaceholderAPI expansion %cosmeticcoins_...%");
            } catch (LinkageError | RuntimeException e) {
                getLogger().warning("Could not register the PlaceholderAPI expansion: " + e);
                expansion = null;
            }
        }

        // release rows we claimed before a crash
        String server = settings.serverName;
        database.supply(c -> storage.releaseClaimedBy(c, server, 0)).whenComplete((released, ex) -> {
            if (ex != null) {
                getLogger().log(Level.WARNING, "Could not release stale pending deliveries", ex);
            } else if (released > 0) {
                getLogger().info("Released " + released + " pending deliveries left over from the last run.");
            }
        });

        long refresh = settings.cacheRefreshSeconds;
        refreshTask = scheduling.asyncRepeating(refresh, refresh, TimeUnit.SECONDS, this::refreshCache);
        // every 5 min: retry failed closes first, then release stale claims
        sweepTask = scheduling.asyncRepeating(5, 5, TimeUnit.MINUTES, () ->
                delivery.retryUnfinished().thenCompose(v -> database.supply(c ->
                                storage.releaseClaimedBy(c, config.settings().serverName, TimeUnit.MINUTES.toMillis(10))))
                        .whenComplete((released, ex) -> {
                            if (ex == null && released > 0) {
                                getLogger().warning("Released " + released + " pending deliveries that were stuck for over 10 minutes.");
                            }
                        }));

        // hot reload, players already online
        for (Player player : Bukkit.getOnlinePlayers()) {
            loadAccount(player);
            scheduling.playerDelayed(player, settings.pendingDeliveryDelayTicks, () -> {
                if (player.isOnline() && isStorageReady()) {
                    delivery.deliverAll(player, false);
                }
            }, null);
        }
        getLogger().info("CosmeticCoins enabled on server '" + server + "'.");
    }

    @Override
    public void onDisable() {
        if (refreshTask != null) {
            refreshTask.cancel();
        }
        if (sweepTask != null) {
            sweepTask.cancel();
        }
        if (menus != null) {
            menus.closeAllNow();
        }
        if (expansion != null) {
            try {
                expansion.unregister();
            } catch (LinkageError | RuntimeException ignored) {
                // PlaceholderAPI may already be gone
            }
        }
        storageReady = false;
        if (database != null) {
            database.close();
        }
        if (log != null) {
            log.close();
        }
    }

    private void registerCommand(String name, TabExecutor executor) {
        PluginCommand command = getCommand(name);
        if (command == null) {
            getLogger().severe("Command '" + name + "' is missing from plugin.yml");
            return;
        }
        command.setExecutor(executor);
        command.setTabCompleter(executor);
    }

    public void reload() {
        config.load();
        coinFormat.setGrouping(config.settings().coinGrouping);
        menus.closeAllAsync("general.menus-closed-for-reload");
    }

    public void loadAccount(Player player) {
        UUID uuid = player.getUniqueId();
        String name = player.getName();
        database.supply(c -> storage.loadOrCreate(c, uuid, name)).whenComplete((account, ex) -> {
            if (ex != null) {
                getLogger().log(Level.WARNING, "Could not load the account of " + name, ex);
                return;
            }
            if (player.isOnline()) {
                cache.put(account);
                menus.refreshBalance(uuid);
            }
        });
    }

    private void refreshCache() {
        List<UUID> online = new ArrayList<>();
        for (Player player : Bukkit.getOnlinePlayers()) {
            online.add(player.getUniqueId());
        }
        if (online.isEmpty()) {
            return;
        }
        long readStamp = AccountCache.now();
        database.supply(c -> storage.loadMany(c, online)).whenComplete((accounts, ex) -> {
            if (ex != null) {
                getLogger().log(Level.WARNING, "Balance refresh failed", ex);
                return;
            }
            for (Map.Entry<UUID, PlayerAccount> entry : accounts.entrySet()) {
                // skip players who quit and entries written since the read started
                if (cache.refresh(entry.getKey(), entry.getValue(), readStamp)) {
                    menus.refreshBalance(entry.getKey());
                }
            }
        });
    }

    public boolean isStorageReady() {
        return storageReady && database != null && !database.isClosed();
    }

    public ConfigManager config() {
        return config;
    }

    public CoinFormat coinFormat() {
        return coinFormat;
    }

    public Scheduling scheduling() {
        return scheduling;
    }

    public NexoHook nexo() {
        return nexo;
    }

    public ItemFactory items() {
        return items;
    }

    public Database database() {
        return database;
    }

    public SqlStorage storage() {
        return storage;
    }

    public AccountCache cache() {
        return cache;
    }

    public DeliveryService delivery() {
        return delivery;
    }

    public TurnInService turnIn() {
        return turnIn;
    }

    public ShopService shop() {
        return shop;
    }

    public AdminService admin() {
        return admin;
    }

    public MenuManager menus() {
        return menus;
    }
}
