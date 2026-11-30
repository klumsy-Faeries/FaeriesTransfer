package com.faeries.cosmeticcoins.menu;

import com.faeries.cosmeticcoins.CosmeticCoinsPlugin;
import com.faeries.cosmeticcoins.model.ButtonSpec;
import com.faeries.cosmeticcoins.model.IconSpec;
import com.faeries.cosmeticcoins.util.Placeholders;
import com.faeries.cosmeticcoins.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

// every click/drag is cancelled before onClick, menus move items themselves so nothing can get smuggled out
public abstract class Menu {

    protected final CosmeticCoinsPlugin plugin;
    protected final Player player;
    protected final Inventory inventory;
    protected final int size;
    private boolean closed;

    protected Menu(CosmeticCoinsPlugin plugin, Player player, int rows, String titleTemplate, Placeholders titlePlaceholders) {
        this.plugin = plugin;
        this.player = player;
        this.size = rows * 9;
        MenuHolder holder = new MenuHolder(this);
        Component title = Text.parse(titleTemplate, titlePlaceholders);
        this.inventory = Bukkit.createInventory(holder, size, title);
        holder.setInventory(inventory);
    }

    public final Player player() {
        return player;
    }

    public final Inventory inventory() {
        return inventory;
    }

    public final boolean isClosed() {
        return closed;
    }

    public final void open() {
        render();
        plugin.menus().register(this);
        player.openInventory(inventory);
        plugin.config().messages().sound(player, "menu-open");
    }

    public abstract void render();

    public abstract void onClick(InventoryClickEvent event);

    public void onDrag(InventoryDragEvent event) {
        event.setCancelled(true);
    }

    final void handleClose(InventoryCloseEvent event) {
        if (closed) {
            return;
        }
        closed = true;
        plugin.menus().unregister(this);
        onClosed();
    }

    public final void forceClose() {
        if (closed) {
            return;
        }
        closed = true;
        plugin.menus().unregister(this);
        onClosed();
        if (player.getOpenInventory().getTopInventory() == inventory) {
            player.closeInventory();
        }
    }

    protected void onClosed() {
    }

    public void refreshBalance() {
        render();
    }

    protected void fill(IconSpec filler) {
        if (filler == null) {
            return;
        }
        ItemStack item = plugin.items().build(filler, null);
        for (int i = 0; i < size; i++) {
            inventory.setItem(i, item);
        }
    }

    protected void button(ButtonSpec button, Placeholders placeholders) {
        if (button == null || !button.visible(size)) {
            return;
        }
        inventory.setItem(button.slot(), plugin.items().build(button.icon(), placeholders));
    }

    protected boolean isButton(ButtonSpec button, int slot) {
        return button != null && button.visible(size) && button.slot() == slot;
    }

    protected String coins(long amount) {
        return plugin.coinFormat().format(amount);
    }

    protected long balance() {
        return plugin.cache().balance(player.getUniqueId());
    }

    // next tick, can't open an inventory inside a click handler
    protected void switchTo(java.util.function.Supplier<Menu> next) {
        plugin.scheduling().player(player, () -> {
            if (player.isOnline()) {
                next.get().open();
            }
        });
    }
}
