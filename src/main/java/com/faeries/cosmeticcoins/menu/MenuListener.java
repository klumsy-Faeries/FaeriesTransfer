package com.faeries.cosmeticcoins.menu;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;

public final class MenuListener implements Listener {

    private static Menu menuOf(Inventory top) {
        if (top == null) {
            return null;
        }
        return top.getHolder(false) instanceof MenuHolder holder ? holder.menu() : null;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onClick(InventoryClickEvent event) {
        Menu menu = menuOf(event.getView().getTopInventory());
        if (menu == null) {
            return;
        }
        event.setCancelled(true);
        if (menu.isClosed()) {
            return;
        }
        menu.onClick(event);
    }

    // in case another plugin un-cancels the click
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onClickReassert(InventoryClickEvent event) {
        if (!event.isCancelled() && menuOf(event.getView().getTopInventory()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDragReassert(InventoryDragEvent event) {
        if (!event.isCancelled() && menuOf(event.getView().getTopInventory()) != null) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrag(InventoryDragEvent event) {
        Menu menu = menuOf(event.getView().getTopInventory());
        if (menu == null) {
            return;
        }
        event.setCancelled(true);
        if (!menu.isClosed()) {
            menu.onDrag(event);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        Menu menu = menuOf(event.getView().getTopInventory());
        if (menu != null) {
            menu.handleClose(event);
        }
    }
}
