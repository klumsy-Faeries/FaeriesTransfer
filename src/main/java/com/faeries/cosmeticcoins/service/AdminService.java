package com.faeries.cosmeticcoins.service;

import com.faeries.cosmeticcoins.config.ConfigManager;
import com.faeries.cosmeticcoins.storage.Database;
import com.faeries.cosmeticcoins.storage.PlayerAccount;
import com.faeries.cosmeticcoins.storage.SqlStorage;
import com.faeries.cosmeticcoins.storage.TransactionRecord;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class AdminService {

    public static final int HISTORY_PAGE_SIZE = 10;

    public record Target(UUID uuid, String name) {
    }

    public record HistoryPage(List<TransactionRecord> records, int page, int pages, int total) {
    }

    private final ConfigManager config;
    private final Database database;
    private final SqlStorage storage;
    private final AccountCache cache;
    private final TransactionLog log;

    public AdminService(ConfigManager config, Database database, SqlStorage storage, AccountCache cache, TransactionLog log) {
        this.config = config;
        this.database = database;
        this.storage = storage;
        this.cache = cache;
        this.log = log;
    }

    // online first, then our table, then the server's offline cache
    public CompletableFuture<Optional<Target>> resolve(String name) {
        Player online = Bukkit.getPlayerExact(name);
        if (online != null) {
            return CompletableFuture.completedFuture(Optional.of(new Target(online.getUniqueId(), online.getName())));
        }
        return database.supply(c -> storage.findUuidByName(c, name)).thenApply(found -> {
            if (found.isPresent()) {
                return Optional.of(new Target(found.get(), name));
            }
            OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(name);
            if (cached != null && cached.getUniqueId() != null) {
                return Optional.of(new Target(cached.getUniqueId(), cached.getName() == null ? name : cached.getName()));
            }
            return Optional.empty();
        });
    }

    public CompletableFuture<Optional<PlayerAccount>> account(UUID uuid) {
        return database.supply(c -> storage.load(c, uuid));
    }

    public CompletableFuture<Long> adjust(Target target, String type, long amount, String actor) {
        String server = config.settings().serverName;
        return database.transaction(c -> storage.adminAdjust(c, target.uuid(), target.name(), type, amount, actor, server))
                .thenApply(balance -> {
                    cache.updateBalance(target.uuid(), balance);
                    log.log(type, target.uuid(), target.name(), amount, balance, null, actor);
                    return balance;
                });
    }

    public CompletableFuture<HistoryPage> history(UUID uuid, int page) {
        int safePage = Math.max(1, page);
        return database.supply(c -> {
            int total = storage.historyCount(c, uuid);
            int pages = Math.max(1, (total + HISTORY_PAGE_SIZE - 1) / HISTORY_PAGE_SIZE);
            int current = Math.min(safePage, pages);
            return new HistoryPage(storage.history(c, uuid, current, HISTORY_PAGE_SIZE), current, pages, total);
        });
    }
}
