package com.faeries.cosmeticcoins.service;

import com.faeries.cosmeticcoins.config.ConfigManager;
import com.faeries.cosmeticcoins.config.ItemFactory;
import com.faeries.cosmeticcoins.config.Settings;
import com.faeries.cosmeticcoins.model.PurchaseMath;
import com.faeries.cosmeticcoins.model.RewardItem;
import com.faeries.cosmeticcoins.model.ShopEntry;
import com.faeries.cosmeticcoins.storage.Database;
import com.faeries.cosmeticcoins.storage.PurchaseOutcome;
import com.faeries.cosmeticcoins.storage.PurchaseRequest;
import com.faeries.cosmeticcoins.storage.SqlStorage;
import com.faeries.cosmeticcoins.storage.TransactionRecord;
import com.faeries.cosmeticcoins.util.ItemBytes;
import com.faeries.cosmeticcoins.util.Placeholders;
import com.faeries.cosmeticcoins.util.Scheduling;
import com.faeries.cosmeticcoins.util.TimeUtil;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class ShopService {

    public static final String PERM_BYPASS_LIMITS = "cosmeticcoins.bypass.shoplimits";

    private final ConfigManager config;
    private final ItemFactory items;
    private final Database database;
    private final SqlStorage storage;
    private final AccountCache cache;
    private final DeliveryService delivery;
    private final TransactionLog log;
    private final Scheduling scheduling;
    private final Logger logger;
    private final Set<UUID> busy = ConcurrentHashMap.newKeySet();

    public ShopService(ConfigManager config, ItemFactory items, Database database, SqlStorage storage, AccountCache cache,
                       DeliveryService delivery, TransactionLog log, Scheduling scheduling, Logger logger) {
        this.config = config;
        this.items = items;
        this.database = database;
        this.storage = storage;
        this.cache = cache;
        this.delivery = delivery;
        this.log = log;
        this.scheduling = scheduling;
        this.logger = logger;
    }

    public boolean isBusy(UUID uuid) {
        return busy.contains(uuid);
    }

    // null if a reward item can't be built (bad nexo id / material)
    public List<ItemStack> rewardStacks(ShopEntry entry, int quantity) {
        List<ItemStack> out = new ArrayList<>();
        for (RewardItem reward : entry.reward().items()) {
            List<ItemStack> built = items.rewardStacks(reward, quantity);
            if (built.isEmpty()) {
                return null;
            }
            out.addAll(built);
        }
        return out;
    }

    public static int freeSlots(Player player) {
        int free = 0;
        for (ItemStack stack : player.getInventory().getStorageContents()) {
            if (stack == null || stack.isEmpty()) {
                free++;
            }
        }
        return free;
    }

    // region thread, callback runs there too
    public void purchase(Player player, ShopEntry entry, int quantity, Consumer<PurchaseOutcome> callback) {
        UUID uuid = player.getUniqueId();
        String name = player.getName();
        Settings settings = config.settings();
        long total = PurchaseMath.total(entry.price(), quantity);

        List<ItemStack> rewardItems = rewardStacks(entry, quantity);
        if (rewardItems == null) {
            logger.severe("Shop entry '" + entry.id() + "' has a reward item that cannot be created; purchase by " + name + " refused.");
            callback.accept(new PurchaseOutcome.Error("reward unavailable"));
            return;
        }
        List<String> commands = buildCommands(entry, player, quantity, total);
        byte[] itemBytes = rewardItems.isEmpty() ? null : ItemBytes.write(rewardItems);
        String commandsJson = DeliveryService.commandsToJson(commands);
        String details = quantity + "x " + entry.id() + " @ " + entry.price() + " = " + total;

        PurchaseRequest request = new PurchaseRequest(uuid, name, entry.id(), entry.name(), quantity, entry.price(), total,
                entry.perDayLimit(), entry.lifetimeLimit(), TimeUtil.dayKey(settings.dailyZone),
                player.hasPermission(PERM_BYPASS_LIMITS), settings.serverName, itemBytes, commandsJson, details);

        busy.add(uuid);
        database.transaction(c -> storage.purchase(c, request)).handle((outcome, ex) -> {
            try {
                if (ex != null) {
                    logger.log(Level.SEVERE, "Purchase transaction failed for " + name, ex);
                    return (PurchaseOutcome) new PurchaseOutcome.Error(String.valueOf(ex.getMessage()));
                }
                if (outcome instanceof PurchaseOutcome.Success success) {
                    cache.updateBalance(uuid, success.balanceAfter());
                    log.log(TransactionRecord.TYPE_PURCHASE, uuid, name, -total, success.balanceAfter(), details, null);
                }
                return outcome;
            } catch (RuntimeException e) {
                logger.log(Level.SEVERE, "Error after the purchase transaction of " + name, e);
                return outcome instanceof PurchaseOutcome.Success ? outcome : (PurchaseOutcome) new PurchaseOutcome.Error(e.toString());
            }
        }).thenAccept(outcome -> scheduling.player(player, () -> {
            busy.remove(uuid);
            if (outcome instanceof PurchaseOutcome.Success success) {
                DeliveryService.DeliveryResult result = delivery.deliverClaimed(player, success.pendingId(), rewardItems, commands);
                if (result.leftover()) {
                    config.messages().send(player, "shop.reward-stored", Placeholders.of("count", result.leftoverItems()));
                }
            }
            try {
                callback.accept(outcome);
            } catch (RuntimeException e) {
                logger.log(Level.SEVERE, "Purchase UI callback failed for " + name, e);
            }
        }, () -> {
            busy.remove(uuid);
            if (outcome instanceof PurchaseOutcome.Success success) {
                // coins taken but player left, requeue for next join
                delivery.releaseAsync(success.pendingId(), itemBytes, false);
            }
        })).exceptionally(e -> {
            busy.remove(uuid);
            logger.log(Level.SEVERE, "Purchase pipeline failed for " + name, e);
            return null;
        });
    }

    private static List<String> buildCommands(ShopEntry entry, Player player, int quantity, long total) {
        List<String> out = new ArrayList<>();
        if (!entry.reward().hasCommands()) {
            return out;
        }
        if (entry.reward().commandsPerUnit()) {
            for (int i = 0; i < quantity; i++) {
                for (String template : entry.reward().commands()) {
                    out.add(substitute(template, entry, player, 1, entry.price()));
                }
            }
        } else {
            for (String template : entry.reward().commands()) {
                out.add(substitute(template, entry, player, quantity, total));
            }
        }
        return out;
    }

    private static String substitute(String template, ShopEntry entry, Player player, int amount, long total) {
        return template
                .replace("{player}", player.getName())
                .replace("{uuid}", player.getUniqueId().toString())
                .replace("{amount}", Integer.toString(amount))
                .replace("{entry}", entry.id())
                .replace("{price}", Long.toString(entry.price()))
                .replace("{total}", Long.toString(total));
    }
}
