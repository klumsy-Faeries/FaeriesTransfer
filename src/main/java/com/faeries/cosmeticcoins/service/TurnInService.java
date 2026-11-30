package com.faeries.cosmeticcoins.service;

import com.faeries.cosmeticcoins.config.ConfigManager;
import com.faeries.cosmeticcoins.config.Settings;
import com.faeries.cosmeticcoins.model.Eligibility;
import com.faeries.cosmeticcoins.nexo.NexoHook;
import com.faeries.cosmeticcoins.storage.Database;
import com.faeries.cosmeticcoins.storage.SqlStorage;
import com.faeries.cosmeticcoins.storage.TransactionRecord;
import com.faeries.cosmeticcoins.storage.TurnInOutcome;
import com.faeries.cosmeticcoins.storage.TurnInRequest;
import com.faeries.cosmeticcoins.util.ItemBytes;
import com.faeries.cosmeticcoins.util.Scheduling;
import com.faeries.cosmeticcoins.util.TimeUtil;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class TurnInService {

    public static final String PERM_BYPASS_COOLDOWN = "cosmeticcoins.bypass.cooldown";
    public static final String PERM_BYPASS_DAILY_CAP = "cosmeticcoins.bypass.dailycap";

    // nexoId null = not a nexo item
    public record Evaluation(String nexoId, Eligibility eligibility) {
        public boolean isNexo() {
            return nexoId != null;
        }

        public boolean isEligible() {
            return nexoId != null && eligibility.isEligible();
        }
    }

    private final ConfigManager config;
    private final NexoHook nexo;
    private final Database database;
    private final SqlStorage storage;
    private final AccountCache cache;
    private final DeliveryService delivery;
    private final TransactionLog log;
    private final Scheduling scheduling;
    private final Logger logger;
    private final Set<UUID> busy = ConcurrentHashMap.newKeySet();

    public TurnInService(ConfigManager config, NexoHook nexo, Database database, SqlStorage storage, AccountCache cache,
                         DeliveryService delivery, TransactionLog log, Scheduling scheduling, Logger logger) {
        this.config = config;
        this.nexo = nexo;
        this.database = database;
        this.storage = storage;
        this.cache = cache;
        this.delivery = delivery;
        this.log = log;
        this.scheduling = scheduling;
        this.logger = logger;
    }

    public Evaluation evaluate(ItemStack item) {
        Optional<String> id = nexo.idOf(item);
        if (id.isEmpty()) {
            return new Evaluation(null, Eligibility.NO_VALUE);
        }
        String fileKey = nexo.fileOf(id.get()).orElse(null);
        return new Evaluation(id.get(), config.values().evaluate(id.get(), fileKey, item.getType().name()));
    }

    public boolean isBusy(UUID uuid) {
        return busy.contains(uuid);
    }

    // owns the items from here on: anything not credited goes back to the player or gets parked
    public void process(Player player, List<ItemStack> items, long total, int count, String details,
                        Consumer<TurnInOutcome> callback) {
        UUID uuid = player.getUniqueId();
        String name = player.getName();
        Settings settings = config.settings();
        byte[] bytes = ItemBytes.write(items);
        TurnInRequest request = new TurnInRequest(uuid, name, total, count, details, settings.cooldownMillis,
                settings.dailyCap, TimeUtil.dayKey(settings.dailyZone),
                player.hasPermission(PERM_BYPASS_COOLDOWN), player.hasPermission(PERM_BYPASS_DAILY_CAP), settings.serverName);
        busy.add(uuid);
        database.transaction(c -> storage.turnIn(c, request)).handle((outcome, ex) -> {
            try {
                if (ex != null) {
                    logger.log(Level.SEVERE, "Turn-in transaction failed for " + name, ex);
                    boolean stored = delivery.storeReturnBlocking(uuid, bytes, "turnin-failed");
                    return (TurnInOutcome) new TurnInOutcome.Error(stored, String.valueOf(ex.getMessage()));
                }
                if (outcome instanceof TurnInOutcome.Success success) {
                    cache.update(uuid, account -> account.afterTurnIn(success.balanceAfter(), success.turnInTime(),
                            success.dayKey(), success.dailyEarned()));
                    log.log(TransactionRecord.TYPE_TURN_IN, uuid, name, total, success.balanceAfter(), details, null);
                }
                return outcome;
            } catch (RuntimeException e) {
                logger.log(Level.SEVERE, "Error after the turn-in transaction of " + name, e);
                if (outcome instanceof TurnInOutcome.Success) {
                    return outcome; // coins are in, only bookkeeping failed
                }
                return (TurnInOutcome) new TurnInOutcome.Error(delivery.storeReturnBlocking(uuid, bytes, "turnin-bookkeeping"), e.toString());
            }
        }).thenAccept(outcome -> scheduling.player(player, () -> {
            busy.remove(uuid);
            settle(player, items, outcome);
            try {
                callback.accept(outcome);
            } catch (RuntimeException e) {
                logger.log(Level.SEVERE, "Turn-in UI callback failed for " + name, e);
            }
        }, () -> {
            busy.remove(uuid);
            if (needsStoring(outcome)) {
                delivery.storeReturnAsync(uuid, bytes, "turnin-player-left");
            }
        })).exceptionally(e -> {
            busy.remove(uuid);
            logger.log(Level.SEVERE, "Turn-in pipeline failed for " + name, e);
            return null;
        });
    }

    private void settle(Player player, List<ItemStack> items, TurnInOutcome outcome) {
        switch (outcome) {
            case TurnInOutcome.Success ignored -> {
            }
            case TurnInOutcome.Error error -> {
                if (error.itemsStored()) {
                    delivery.deliverAll(player, false);
                } else {
                    delivery.giveOrStore(player, items, "turnin-error");
                }
            }
            default -> delivery.giveOrStore(player, items, "turnin-refused");
        }
    }

    private static boolean needsStoring(TurnInOutcome outcome) {
        return !(outcome instanceof TurnInOutcome.Success)
                && !(outcome instanceof TurnInOutcome.Error error && error.itemsStored());
    }
}
