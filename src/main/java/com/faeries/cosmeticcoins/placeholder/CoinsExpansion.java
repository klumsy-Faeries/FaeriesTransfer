package com.faeries.cosmeticcoins.placeholder;

import com.faeries.cosmeticcoins.CosmeticCoinsPlugin;
import com.faeries.cosmeticcoins.config.Settings;
import com.faeries.cosmeticcoins.storage.PlayerAccount;
import com.faeries.cosmeticcoins.util.TimeUtil;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.jetbrains.annotations.NotNull;

import java.util.Locale;
import java.util.Optional;

public final class CoinsExpansion extends PlaceholderExpansion {

    private final CosmeticCoinsPlugin plugin;

    public CoinsExpansion(CosmeticCoinsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "cosmeticcoins";
    }

    @Override
    public @NotNull String getAuthor() {
        return "Faeries";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) {
            return "";
        }
        Optional<PlayerAccount> account = plugin.cache().get(player.getUniqueId());
        Settings settings = plugin.config().settings();
        switch (params.toLowerCase(Locale.ROOT)) {
            case "balance" -> {
                return plugin.coinFormat().format(account.map(PlayerAccount::balance).orElse(0L));
            }
            case "balance_raw" -> {
                return Long.toString(account.map(PlayerAccount::balance).orElse(0L));
            }
            case "daily_earned" -> {
                int day = TimeUtil.dayKey(settings.dailyZone);
                return plugin.coinFormat().format(account.map(a -> a.dailyEarnedOn(day)).orElse(0L));
            }
            case "daily_remaining" -> {
                if (settings.dailyCap < 0) {
                    return "∞";
                }
                int day = TimeUtil.dayKey(settings.dailyZone);
                long earned = account.map(a -> a.dailyEarnedOn(day)).orElse(0L);
                return plugin.coinFormat().format(Math.max(0, settings.dailyCap - earned));
            }
            case "daily_cap" -> {
                return settings.dailyCap < 0 ? "∞" : plugin.coinFormat().format(settings.dailyCap);
            }
            case "cooldown" -> {
                if (settings.cooldownMillis <= 0 || account.isEmpty()) {
                    return "Ready";
                }
                long remaining = settings.cooldownMillis - (System.currentTimeMillis() - account.get().lastTurnIn());
                return remaining <= 0 ? "Ready" : TimeUtil.formatDuration(remaining);
            }
            default -> {
                return null;
            }
        }
    }
}
