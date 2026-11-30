package com.faeries.cosmeticcoins.command;

import com.faeries.cosmeticcoins.CosmeticCoinsPlugin;
import com.faeries.cosmeticcoins.menu.ShopMenu;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;

import java.util.List;

public final class ShopCommand implements TabExecutor {

    private final CosmeticCoinsPlugin plugin;

    public ShopCommand(CosmeticCoinsPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, String[] args) {
        if (!(sender instanceof Player player)) {
            plugin.config().messages().send(sender, "general.players-only");
            return true;
        }
        if (!player.hasPermission(ShopMenu.PERM_SHOP)) {
            plugin.config().messages().send(player, "general.no-permission");
            return true;
        }
        if (!plugin.isStorageReady()) {
            plugin.config().messages().send(player, "general.storage-unavailable");
            return true;
        }
        new ShopMenu(plugin, player, 1).open();
        return true;
    }

    @Override
    public List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, String[] args) {
        return List.of();
    }
}
