package com.faeries.cosmeticcoins.listener;

import com.faeries.cosmeticcoins.CosmeticCoinsPlugin;
import com.faeries.cosmeticcoins.config.Settings;
import com.faeries.cosmeticcoins.menu.ShopMenu;
import com.faeries.cosmeticcoins.menu.TurnInMenu;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.inventory.EquipmentSlot;

// only works for real entities, packet npcs should just run the command as the player
public final class NpcListener implements Listener {

    private final CosmeticCoinsPlugin plugin;

    public NpcListener(CosmeticCoinsPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onInteract(PlayerInteractEntityEvent event) {
        if (event.getHand() != EquipmentSlot.HAND) {
            return;
        }
        Settings settings = plugin.config().settings();
        Entity entity = event.getRightClicked();
        Player player = event.getPlayer();
        if (settings.turnInNpcEnabled && entity.getScoreboardTags().contains(settings.turnInNpcTag)) {
            event.setCancelled(true);
            if (!player.hasPermission(ShopMenu.PERM_TURN_IN)) {
                plugin.config().messages().send(player, "general.no-permission");
                return;
            }
            if (!plugin.isStorageReady()) {
                plugin.config().messages().send(player, "general.storage-unavailable");
                return;
            }
            new TurnInMenu(plugin, player).open();
        } else if (settings.shopNpcEnabled && entity.getScoreboardTags().contains(settings.shopNpcTag)) {
            event.setCancelled(true);
            if (!player.hasPermission(ShopMenu.PERM_SHOP)) {
                plugin.config().messages().send(player, "general.no-permission");
                return;
            }
            if (!plugin.isStorageReady()) {
                plugin.config().messages().send(player, "general.storage-unavailable");
                return;
            }
            new ShopMenu(plugin, player, 1).open();
        }
    }
}
