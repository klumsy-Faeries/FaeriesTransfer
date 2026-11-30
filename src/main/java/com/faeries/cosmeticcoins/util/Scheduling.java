package com.faeries.cosmeticcoins.util;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.Plugin;

import java.util.concurrent.TimeUnit;

// entity scheduler gives null if the player is gone and throws after disable, both end up in retired
public final class Scheduling {

    private final Plugin plugin;

    public Scheduling(Plugin plugin) {
        this.plugin = plugin;
    }

    public void player(Player player, Runnable task, Runnable retired) {
        Runnable onRetired = retired == null ? () -> { } : retired;
        ScheduledTask scheduled;
        try {
            scheduled = player.getScheduler().run(plugin, t -> task.run(), onRetired);
        } catch (IllegalStateException | UnsupportedOperationException e) {
            scheduled = null;
        }
        if (scheduled == null) {
            onRetired.run();
        }
    }

    public void player(Player player, Runnable task) {
        player(player, task, null);
    }

    public void playerDelayed(Player player, long delayTicks, Runnable task, Runnable retired) {
        if (delayTicks <= 0) {
            player(player, task, retired);
            return;
        }
        Runnable onRetired = retired == null ? () -> { } : retired;
        ScheduledTask scheduled;
        try {
            scheduled = player.getScheduler().runDelayed(plugin, t -> task.run(), onRetired, delayTicks);
        } catch (IllegalStateException | UnsupportedOperationException e) {
            scheduled = null;
        }
        if (scheduled == null) {
            onRetired.run();
        }
    }

    public void global(Runnable task) {
        Bukkit.getGlobalRegionScheduler().run(plugin, t -> task.run());
    }

    public ScheduledTask asyncRepeating(long initialDelay, long period, TimeUnit unit, Runnable task) {
        return Bukkit.getAsyncScheduler().runAtFixedRate(plugin, t -> task.run(), initialDelay, period, unit);
    }

    public boolean asyncDelayed(long delay, TimeUnit unit, Runnable task) {
        try {
            Bukkit.getAsyncScheduler().runDelayed(plugin, t -> task.run(), delay, unit);
            return true;
        } catch (IllegalStateException | UnsupportedOperationException e) {
            return false;
        }
    }

    public void asyncNow(Runnable task) {
        Bukkit.getAsyncScheduler().runNow(plugin, t -> task.run());
    }
}
