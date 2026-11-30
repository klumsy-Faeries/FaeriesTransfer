package com.faeries.cosmeticcoins.command;

import com.faeries.cosmeticcoins.CosmeticCoinsPlugin;
import com.faeries.cosmeticcoins.config.Messages;
import com.faeries.cosmeticcoins.util.Placeholders;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

public final class CoinsCommand implements TabExecutor {

    public static final String PERM_BALANCE = "cosmeticcoins.balance";
    public static final String PERM_BALANCE_OTHERS = "cosmeticcoins.balance.others";
    public static final String PERM_CLAIM = "cosmeticcoins.claim";

    private final CosmeticCoinsPlugin plugin;

    public CoinsCommand(CosmeticCoinsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String[] args) {
        Messages messages = plugin.config().messages();
        if (args.length >= 1 && args[0].equalsIgnoreCase("claim")) {
            if (!(sender instanceof Player player)) {
                messages.send(sender, "general.players-only");
                return true;
            }
            if (!player.hasPermission(PERM_CLAIM)) {
                messages.send(player, "general.no-permission");
                return true;
            }
            if (!plugin.isStorageReady()) {
                messages.send(player, "general.storage-unavailable");
                return true;
            }
            plugin.delivery().deliverAll(player, true);
            return true;
        }
        if (args.length == 0) {
            if (!(sender instanceof Player player)) {
                messages.send(sender, "general.players-only");
                return true;
            }
            if (!player.hasPermission(PERM_BALANCE)) {
                messages.send(player, "general.no-permission");
                return true;
            }
            messages.send(player, "balance.own", Placeholders.of("balance", plugin.coinFormat().format(plugin.cache().balance(player.getUniqueId()))));
            return true;
        }
        if (!sender.hasPermission(PERM_BALANCE_OTHERS)) {
            messages.send(sender, "general.no-permission");
            return true;
        }
        String name = args[0];
        plugin.admin().resolve(name).thenCompose(target -> {
            if (target.isEmpty()) {
                messages.send(sender, "general.player-not-found", Placeholders.of("player", name));
                return java.util.concurrent.CompletableFuture.completedFuture(null);
            }
            return plugin.admin().account(target.get().uuid()).thenAccept(account -> {
                long balance = account.map(a -> a.balance()).orElse(0L);
                messages.send(sender, "balance.other", Placeholders.of("player", target.get().name())
                        .add("balance", plugin.coinFormat().format(balance)));
            });
        }).exceptionally(ex -> {
            plugin.getLogger().warning("Balance lookup failed: " + ex);
            messages.send(sender, "general.storage-unavailable");
            return null;
        });
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, String[] args) {
        if (args.length != 1) {
            return List.of();
        }
        String prefix = args[0].toLowerCase(Locale.ROOT);
        List<String> out = new ArrayList<>();
        if ("claim".startsWith(prefix)) {
            out.add("claim");
        }
        if (sender.hasPermission(PERM_BALANCE_OTHERS)) {
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (online.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    out.add(online.getName());
                }
            }
        }
        return out;
    }
}
