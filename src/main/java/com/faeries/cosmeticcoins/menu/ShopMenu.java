package com.faeries.cosmeticcoins.menu;

import com.faeries.cosmeticcoins.CosmeticCoinsPlugin;
import com.faeries.cosmeticcoins.config.Messages;
import com.faeries.cosmeticcoins.config.ShopCatalog;
import com.faeries.cosmeticcoins.model.IconSpec;
import com.faeries.cosmeticcoins.model.MenuLayouts;
import com.faeries.cosmeticcoins.model.PurchaseMath;
import com.faeries.cosmeticcoins.model.ShopEntry;
import com.faeries.cosmeticcoins.util.Placeholders;
import com.faeries.cosmeticcoins.util.TimeUtil;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class ShopMenu extends Menu {

    public static final String PERM_SHOP = "cosmeticcoins.shop";
    public static final String PERM_TURN_IN = "cosmeticcoins.turnin";

    private final MenuLayouts.Shop layout;
    private final ShopCatalog catalog;
    private final Messages messages;
    private int page;
    // id -> {today, ever}, loaded async
    private final Map<String, long[]> counts = new HashMap<>();

    public ShopMenu(CosmeticCoinsPlugin plugin, Player player, int page) {
        super(plugin, player, plugin.config().menus().shop().rows(), plugin.config().menus().shop().title(),
                Placeholders.of("balance", plugin.coinFormat().format(plugin.cache().balance(player.getUniqueId()))));
        this.layout = plugin.config().menus().shop();
        this.catalog = plugin.config().shop();
        this.messages = plugin.config().messages();
        this.page = Math.max(1, Math.min(page, catalog.pages()));
        loadCounts();
    }

    private void loadCounts() {
        List<ShopEntry> limited = new ArrayList<>();
        for (ShopEntry entry : catalog.all()) {
            if (entry.hasDailyLimit() || entry.hasLifetimeLimit()) {
                limited.add(entry);
            }
        }
        if (limited.isEmpty()) {
            return;
        }
        int dayKey = TimeUtil.dayKey(plugin.config().settings().dailyZone);
        plugin.database().supply(c -> {
            Map<String, long[]> out = new HashMap<>();
            for (ShopEntry entry : limited) {
                out.put(entry.id(), plugin.storage().purchaseCounts(c, player.getUniqueId(), entry.id(), dayKey));
            }
            return out;
        }).whenComplete((loaded, ex) -> {
            if (ex != null || loaded == null) {
                return;
            }
            plugin.scheduling().player(player, () -> {
                if (!isClosed()) {
                    counts.putAll(loaded);
                    render();
                }
            });
        });
    }

    @Override
    public void render() {
        fill(layout.filler());
        long balance = balance();
        for (ShopEntry entry : catalog.page(page)) {
            if (entry.slot() < 0 || entry.slot() >= size) {
                continue;
            }
            if (entry.hasPermission() && !player.hasPermission(entry.permission())) {
                continue;
            }
            List<String> lore = new ArrayList<>(entry.icon().lore().isEmpty() ? entry.description() : entry.icon().lore());
            long missing = PurchaseMath.missing(balance, entry.price());
            if (missing > 0) {
                lore.addAll(layout.cannotAffordLore());
            }
            if (limitReached(entry)) {
                lore.addAll(layout.limitReachedLore());
            }
            IconSpec icon = entry.icon().withLore(lore);
            if (icon.name() == null || icon.name().isBlank() || icon.name().equals(entry.id())) {
                icon = icon.withName(entry.name());
            }
            Placeholders ph = Placeholders.of("price", coins(entry.price()))
                    .add("name", entry.name())
                    .add("missing", coins(missing))
                    .add("balance", coins(balance));
            inventory.setItem(entry.slot(), plugin.items().build(icon, ph));
        }
        button(layout.turnIn(), null);
        button(layout.balance(), Placeholders.of("balance", coins(balance)));
        if (catalog.pages() > 1) {
            if (page > 1) {
                button(layout.previousPage(), Placeholders.of("page", page - 1));
            }
            if (page < catalog.pages()) {
                button(layout.nextPage(), Placeholders.of("page", page + 1));
            }
        }
    }

    private boolean limitReached(ShopEntry entry) {
        long[] c = counts.get(entry.id());
        if (c == null) {
            return false;
        }
        return (entry.hasDailyLimit() && c[0] >= entry.perDayLimit()) || (entry.hasLifetimeLimit() && c[1] >= entry.lifetimeLimit());
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        if (event.getClickedInventory() != inventory) {
            return;
        }
        int slot = event.getSlot();
        if (isButton(layout.turnIn(), slot)) {
            if (!player.hasPermission(PERM_TURN_IN)) {
                messages.send(player, "general.no-permission");
                return;
            }
            messages.sound(player, "click");
            switchTo(() -> new TurnInMenu(plugin, player));
            return;
        }
        if (catalog.pages() > 1 && isButton(layout.previousPage(), slot) && page > 1) {
            page--;
            messages.sound(player, "click");
            render();
            return;
        }
        if (catalog.pages() > 1 && isButton(layout.nextPage(), slot) && page < catalog.pages()) {
            page++;
            messages.sound(player, "click");
            render();
            return;
        }
        for (ShopEntry entry : catalog.page(page)) {
            if (entry.slot() != slot) {
                continue;
            }
            if (entry.hasPermission() && !player.hasPermission(entry.permission())) {
                messages.send(player, "general.no-permission");
                return;
            }
            messages.sound(player, "click");
            switchTo(() -> new PurchaseConfirmMenu(plugin, player, entry, page));
            return;
        }
    }
}
