package com.faeries.cosmeticcoins.service;

import com.faeries.cosmeticcoins.config.ConfigManager;
import com.faeries.cosmeticcoins.storage.Database;
import com.faeries.cosmeticcoins.storage.PendingRecord;
import com.faeries.cosmeticcoins.storage.SqlStorage;
import com.faeries.cosmeticcoins.util.ItemBytes;
import com.faeries.cosmeticcoins.util.Placeholders;
import com.faeries.cosmeticcoins.util.Scheduling;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class DeliveryService {

    private static final Gson GSON = new Gson();
    private static final java.lang.reflect.Type STRING_LIST = new TypeToken<List<String>>() { }.getType();
    private static final int FINALIZE_RETRIES = 6;

    // retried until it sticks so a db blip can't turn a delivered reward back into PENDING
    private record Finalization(long id, boolean delivered, byte[] remaining, boolean clearCommands) {
    }

    public record DeliveryResult(int deliveredItems, int leftoverItems) {
        public boolean leftover() {
            return leftoverItems > 0;
        }
    }

    private final ConfigManager config;
    private final Database database;
    private final SqlStorage storage;
    private final LocalFallbackStore fallback;
    private final Scheduling scheduling;
    private final Logger logger;
    private final Map<Long, Finalization> unfinished = new ConcurrentHashMap<>();

    public DeliveryService(ConfigManager config, Database database, SqlStorage storage, LocalFallbackStore fallback,
                           Scheduling scheduling, Logger logger) {
        this.config = config;
        this.database = database;
        this.storage = storage;
        this.fallback = fallback;
        this.scheduling = scheduling;
        this.logger = logger;
    }

    public static String commandsToJson(List<String> commands) {
        return commands == null || commands.isEmpty() ? null : GSON.toJson(commands);
    }

    public static List<String> commandsFromJson(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> list = GSON.fromJson(json, STRING_LIST);
            return list == null ? List.of() : list;
        } catch (RuntimeException e) {
            return List.of();
        }
    }

    public List<ItemStack> give(Player player, List<ItemStack> items) {
        List<ItemStack> leftovers = new ArrayList<>();
        for (ItemStack item : items) {
            if (item == null || item.isEmpty()) {
                continue;
            }
            var rest = player.getInventory().addItem(item.clone());
            leftovers.addAll(rest.values());
        }
        return leftovers;
    }

    public void giveOrStore(Player player, List<ItemStack> items, String reference) {
        if (items.isEmpty()) {
            return;
        }
        List<ItemStack> leftovers = give(player, items);
        if (leftovers.isEmpty()) {
            return;
        }
        byte[] bytes = ItemBytes.write(leftovers);
        storeReturnAsync(player.getUniqueId(), bytes, reference);
        config.messages().send(player, "turn-in.items-stored", Placeholders.of("count", count(leftovers)));
    }

    // blocking, don't call this on a region thread
    public boolean storeReturnBlocking(UUID uuid, byte[] items, String reference) {
        if (items == null || items.length == 0) {
            return true;
        }
        try {
            database.supplyNow(c -> storage.insertPending(c, uuid, PendingRecord.KIND_RETURN, PendingRecord.STATUS_PENDING,
                    null, items, null, reference, System.currentTimeMillis()));
            return true;
        } catch (SQLException | RuntimeException e) {
            logger.log(Level.SEVERE, "Could not store returned items for " + uuid + " in the database; using local fallback.", e);
            return fallback.store(uuid, items, reference);
        }
    }

    public void storeReturnAsync(UUID uuid, byte[] items, String reference) {
        if (items == null || items.length == 0) {
            return;
        }
        database.supply(c -> storage.insertPending(c, uuid, PendingRecord.KIND_RETURN, PendingRecord.STATUS_PENDING,
                null, items, null, reference, System.currentTimeMillis()))
                .whenComplete((id, ex) -> {
                    if (ex != null) {
                        logger.log(Level.SEVERE, "Could not store returned items for " + uuid + "; using local fallback.", ex);
                        fallback.store(uuid, items, reference);
                    }
                });
    }

    public void deliverAll(Player player, boolean notifyWhenNothing) {
        UUID uuid = player.getUniqueId();
        String server = config.settings().serverName;
        List<byte[]> local = fallback.take(uuid);
        database.supply(c -> storage.claimPending(c, uuid, server)).whenComplete((records, ex) -> {
            boolean dbFailed = ex != null;
            if (dbFailed) {
                logger.log(Level.WARNING, "Could not load pending deliveries for " + player.getName(), ex);
            }
            List<PendingRecord> claimed = records == null ? List.of() : records;
            scheduling.player(player, () -> {
                int delivered = 0;
                boolean anyStuck = false;
                for (byte[] payload : local) {
                    List<ItemStack> items = ItemBytes.read(payload);
                    List<ItemStack> leftovers = give(player, items);
                    delivered += count(items) - count(leftovers);
                    if (!leftovers.isEmpty()) {
                        anyStuck = true;
                        storeReturnAsync(uuid, ItemBytes.write(leftovers), "fallback-redeliver");
                    }
                }
                for (PendingRecord record : claimed) {
                    DeliveryResult result = deliverClaimed(player, record.id(), ItemBytes.read(record.items()),
                            commandsFromJson(record.commandsJson()));
                    delivered += result.deliveredItems();
                    anyStuck |= result.leftover();
                }
                if (delivered > 0) {
                    config.messages().send(player, "pending.delivered", Placeholders.of("count", delivered));
                }
                if (anyStuck) {
                    config.messages().send(player, "pending.inventory-full");
                } else if (notifyWhenNothing && delivered == 0 && claimed.isEmpty()) {
                    config.messages().send(player, dbFailed ? "general.storage-unavailable" : "pending.nothing");
                }
            }, () -> {
                // player left, release so another server can deliver
                for (PendingRecord record : claimed) {
                    releaseAsync(record.id(), record.items(), false);
                }
                for (byte[] payload : local) {
                    fallback.store(uuid, payload, "player-left");
                }
            });
        });
    }

    public DeliveryResult deliverClaimed(Player player, long pendingId, List<ItemStack> items, List<String> commands) {
        List<ItemStack> leftovers = give(player, items);
        int delivered = count(items) - count(leftovers);
        runCommands(player, commands);
        if (leftovers.isEmpty()) {
            finish(new Finalization(pendingId, true, null, false), 0);
            return new DeliveryResult(delivered, 0);
        }
        finish(new Finalization(pendingId, false, ItemBytes.write(leftovers), true), 0);
        return new DeliveryResult(delivered, count(leftovers));
    }

    public void releaseAsync(long pendingId, byte[] remainingItems, boolean clearCommands) {
        finish(new Finalization(pendingId, false, remainingItems, clearCommands), 0);
    }

    private CompletableFuture<Void> finish(Finalization f, int attempt) {
        unfinished.put(f.id(), f);
        return database.supply(c -> {
            if (f.delivered()) {
                storage.markDelivered(c, f.id());
            } else {
                storage.release(c, f.id(), f.remaining(), f.clearCommands());
            }
            return null;
        }).handle((v, ex) -> {
            if (ex == null) {
                unfinished.remove(f.id(), f);
                return null;
            }
            logger.log(Level.WARNING, "Could not " + (f.delivered() ? "mark pending #" + f.id() + " delivered"
                    : "release pending #" + f.id()) + " (attempt " + (attempt + 1) + "); will retry.", ex);
            if (attempt + 1 < FINALIZE_RETRIES && !database.isClosed()) {
                scheduling.asyncDelayed(10L * (attempt + 1), TimeUnit.SECONDS, () -> finish(f, attempt + 1));
            }
            return null;
        });
    }

    public CompletableFuture<Void> retryUnfinished() {
        List<CompletableFuture<Void>> futures = new ArrayList<>();
        for (Finalization f : List.copyOf(unfinished.values())) {
            futures.add(finish(f, FINALIZE_RETRIES));
        }
        return CompletableFuture.allOf(futures.toArray(new CompletableFuture[0]));
    }

    public int unfinishedCount() {
        return unfinished.size();
    }

    public void runCommands(Player player, List<String> commands) {
        if (commands == null || commands.isEmpty()) {
            return;
        }
        for (String command : commands) {
            try {
                Bukkit.dispatchCommand(Bukkit.getConsoleSender(), command);
            } catch (RuntimeException e) {
                logger.log(Level.SEVERE, "Reward command failed for " + player.getName() + ": " + command, e);
            }
        }
    }

    public static int count(List<ItemStack> items) {
        int total = 0;
        for (ItemStack item : items) {
            if (item != null && !item.isEmpty()) {
                total += item.getAmount();
            }
        }
        return total;
    }
}
