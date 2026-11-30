package com.faeries.cosmeticcoins.listener;

import com.faeries.cosmeticcoins.CosmeticCoinsPlugin;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.UUID;
import java.util.logging.Level;

public final class ConnectionListener implements Listener {

    private final CosmeticCoinsPlugin plugin;

    public ConnectionListener(CosmeticCoinsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        Player player = event.getPlayer();
        plugin.loadAccount(player);
        long delay = plugin.config().settings().pendingDeliveryDelayTicks;
        plugin.scheduling().playerDelayed(player, delay, () -> {
            if (player.isOnline() && plugin.isStorageReady()) {
                plugin.delivery().deliverAll(player, false);
            }
        }, null);
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        UUID uuid = event.getPlayer().getUniqueId();
        plugin.cache().remove(uuid);
        try {
            var menu = plugin.menus().get(uuid);
            if (menu != null) {
                menu.forceClose();
            }
        } catch (RuntimeException e) {
            plugin.getLogger().log(Level.WARNING, "Error closing menu on quit", e);
        }
    }
}
