package com.faeries.cosmeticcoins.model;

import java.util.List;

public record ShopEntry(String id, int page, int slot, String name, List<String> description, IconSpec icon,
                        long price, int maxPerPurchase, String permission, int perDayLimit, int lifetimeLimit,
                        Reward reward) {

    public ShopEntry {
        description = description == null ? List.of() : List.copyOf(description);
        maxPerPurchase = Math.max(1, maxPerPurchase);
    }

    public boolean hasPermission() {
        return permission != null && !permission.isBlank();
    }

    public boolean hasDailyLimit() {
        return perDayLimit >= 0;
    }

    public boolean hasLifetimeLimit() {
        return lifetimeLimit >= 0;
    }
}
