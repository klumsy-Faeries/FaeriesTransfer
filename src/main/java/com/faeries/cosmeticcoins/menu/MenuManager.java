package com.faeries.cosmeticcoins.menu;

import com.faeries.cosmeticcoins.CosmeticCoinsPlugin;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class MenuManager {

    private final CosmeticCoinsPlugin plugin;
    private final Map<UUID, Menu> open = new ConcurrentHashMap<>();

    public MenuManager(CosmeticCoinsPlugin plugin) {
        this.plugin = plugin;
    }

    void register(Menu menu) {
        Menu previous = open.put(menu.player().getUniqueId(), menu);
        if (previous != null && previous != menu && !previous.isClosed()) {
            // old inv's close event could get skipped, hand items back anyway
            previous.forceClose();
        }
    }

    void unregister(Menu menu) {
        open.remove(menu.player().getUniqueId(), menu);
    }

    public Menu get(UUID uuid) {
        return open.get(uuid);
    }

    public int openCount() {
        return open.size();
    }

    public void closeAllAsync(String messageKey) {
        for (Menu menu : new ArrayList<>(open.values())) {
            Player player = menu.player();
            plugin.scheduling().player(player, () -> {
                menu.forceClose();
                if (messageKey != null) {
                    plugin.config().messages().send(player, messageKey);
                }
            });
        }
    }

    // shutdown: plugins get disabled before players are saved
    public void closeAllNow() {
        List<Menu> menus = new ArrayList<>(open.values());
        open.clear();
        for (Menu menu : menus) {
            try {
                menu.forceClose();
            } catch (RuntimeException e) {
                plugin.getLogger().warning("Could not close menu of " + menu.player().getName() + ": " + e);
            }
        }
    }

    public void refreshBalance(UUID uuid) {
        Menu menu = open.get(uuid);
        if (menu == null) {
            return;
        }
        plugin.scheduling().player(menu.player(), () -> {
            if (!menu.isClosed()) {
                menu.refreshBalance();
            }
        });
    }
}
