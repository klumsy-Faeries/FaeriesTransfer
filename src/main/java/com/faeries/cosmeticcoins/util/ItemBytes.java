package com.faeries.cosmeticcoins.util;

import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

public final class ItemBytes {

    private ItemBytes() {
    }

    public static byte[] write(Collection<ItemStack> items) {
        List<ItemStack> clean = new ArrayList<>();
        for (ItemStack item : items) {
            if (item != null && !item.isEmpty()) {
                clean.add(item);
            }
        }
        if (clean.isEmpty()) {
            return null;
        }
        return ItemStack.serializeItemsAsBytes(clean);
    }

    public static List<ItemStack> read(byte[] bytes) {
        List<ItemStack> out = new ArrayList<>();
        if (bytes == null || bytes.length == 0) {
            return out;
        }
        for (ItemStack item : ItemStack.deserializeItemsFromBytes(bytes)) {
            if (item != null && !item.isEmpty()) {
                out.add(item);
            }
        }
        return out;
    }
}
