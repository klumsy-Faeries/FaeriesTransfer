package com.faeries.cosmeticcoins.menu;

import com.faeries.cosmeticcoins.CosmeticCoinsPlugin;
import com.faeries.cosmeticcoins.config.Messages;
import com.faeries.cosmeticcoins.model.IconSpec;
import com.faeries.cosmeticcoins.model.MenuLayouts;
import com.faeries.cosmeticcoins.model.PurchaseMath;
import com.faeries.cosmeticcoins.model.ShopEntry;
import com.faeries.cosmeticcoins.service.ShopService;
import com.faeries.cosmeticcoins.storage.PurchaseOutcome;
import com.faeries.cosmeticcoins.util.Placeholders;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.List;

public final class PurchaseConfirmMenu extends Menu {

    private final MenuLayouts.Confirm layout;
    private final ShopEntry entry;
    private final ShopService service;
    private final Messages messages;
    private final int returnPage;
    private int quantity = 1;
    private boolean busy;

    public PurchaseConfirmMenu(CosmeticCoinsPlugin plugin, Player player, ShopEntry entry, int returnPage) {
        super(plugin, player, plugin.config().menus().confirm().rows(), plugin.config().menus().confirm().title(),
                Placeholders.of("name", entry.name()).add("price", plugin.coinFormat().format(entry.price())));
        this.layout = plugin.config().menus().confirm();
        this.entry = entry;
        this.service = plugin.shop();
        this.messages = plugin.config().messages();
        this.returnPage = returnPage;
    }

    private Placeholders placeholders() {
        long balance = balance();
        long total = PurchaseMath.total(entry.price(), quantity);
        return Placeholders.of("name", entry.name())
                .add("quantity", quantity)
                .add("price", coins(entry.price()))
                .add("total", coins(total))
                .add("balance", coins(balance))
                .add("after", coins(balance - total))
                .add("missing", coins(PurchaseMath.missing(balance, total)));
    }

    @Override
    public void render() {
        fill(layout.filler());
        Placeholders ph = placeholders();
        if (layout.previewSlot() >= 0 && layout.previewSlot() < size) {
            List<String> lore = new ArrayList<>(entry.icon().lore().isEmpty() ? entry.description() : entry.icon().lore());
            lore.addAll(layout.previewLore());
            IconSpec icon = entry.icon().withLore(lore);
            if (icon.name() == null || icon.name().isBlank() || icon.name().equals(entry.id())) {
                icon = icon.withName(entry.name());
            }
            inventory.setItem(layout.previewSlot(), plugin.items().build(icon, ph));
        }
        if (entry.maxPerPurchase() > 1) {
            button(layout.minusTen(), ph);
            button(layout.minusOne(), ph);
            button(layout.plusOne(), ph);
            button(layout.plusTen(), ph);
        }
        if (busy) {
            button(layout.processing(), ph);
        } else if (PurchaseMath.missing(balance(), PurchaseMath.total(entry.price(), quantity)) > 0) {
            button(layout.cannotAfford(), ph);
        } else {
            button(layout.confirm(), ph);
        }
        button(layout.cancel(), ph);
        button(layout.balance(), ph);
    }

    @Override
    public void refreshBalance() {
        if (!busy) {
            render();
        }
    }

    @Override
    public void onClick(InventoryClickEvent event) {
        if (busy || event.getClickedInventory() != inventory) {
            return;
        }
        int slot = event.getSlot();
        if (isButton(layout.cancel(), slot)) {
            messages.sound(player, "click");
            switchTo(() -> new ShopMenu(plugin, player, returnPage));
            return;
        }
        int max = entry.maxPerPurchase();
        if (max > 1) {
            int delta = 0;
            if (isButton(layout.minusTen(), slot)) {
                delta = -10;
            } else if (isButton(layout.minusOne(), slot)) {
                delta = -1;
            } else if (isButton(layout.plusOne(), slot)) {
                delta = 1;
            } else if (isButton(layout.plusTen(), slot)) {
                delta = 10;
            }
            if (delta != 0) {
                int next = PurchaseMath.clampQuantity(quantity + delta, max);
                if (next != quantity) {
                    quantity = next;
                    messages.sound(player, "click");
                    render();
                }
                return;
            }
        }
        if (isButton(layout.confirm(), slot)) {
            attemptPurchase();
        }
    }

    private void attemptPurchase() {
        if (service.isBusy(player.getUniqueId())) {
            messages.send(player, "shop.busy");
            return;
        }
        long total = PurchaseMath.total(entry.price(), quantity);
        long missing = PurchaseMath.missing(balance(), total);
        if (missing > 0) {
            messages.send(player, "shop.cannot-afford", Placeholders.of("missing", coins(missing)));
            messages.sound(player, "error");
            render();
            return;
        }
        if (plugin.config().settings().requireInventorySpace && entry.reward().hasItems()) {
            List<ItemStack> stacks = service.rewardStacks(entry, quantity);
            if (stacks == null) {
                messages.send(player, "shop.failed");
                messages.sound(player, "error");
                return;
            }
            int needed = stacks.size();
            int free = ShopService.freeSlots(player);
            if (free < needed) {
                messages.send(player, "shop.inventory-space", Placeholders.of("slots", needed - free));
                messages.sound(player, "error");
                return;
            }
        }
        busy = true;
        render();
        int qty = quantity;
        service.purchase(player, entry, qty, outcome -> {
            busy = false;
            switch (outcome) {
                case PurchaseOutcome.Success success -> {
                    messages.send(player, "shop.success", Placeholders.of("quantity", qty)
                            .add("name", entry.name())
                            .add("total", coins(total))
                            .add("balance", coins(success.balanceAfter())));
                    messages.sound(player, "purchase-success");
                }
                case PurchaseOutcome.Insufficient insufficient -> {
                    messages.send(player, "shop.cannot-afford", Placeholders.of("missing", coins(insufficient.missing())));
                    messages.sound(player, "error");
                }
                case PurchaseOutcome.LimitReached limit -> {
                    messages.send(player, limit.daily() ? "shop.limit-per-day" : "shop.limit-lifetime",
                            Placeholders.of("limit", limit.limit()).add("remaining", limit.remaining()));
                    messages.sound(player, "error");
                }
                case PurchaseOutcome.Error error -> {
                    messages.send(player, "shop.failed");
                    messages.sound(player, "error");
                }
            }
            if (!isClosed()) {
                render();
            }
        });
    }
}
