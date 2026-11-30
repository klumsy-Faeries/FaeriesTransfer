package com.faeries.cosmeticcoins.model;

import java.util.List;

public record IconSpec(String material, String nexoId, String name, List<String> lore, int amount,
                       boolean glow, String itemModel) {

    public IconSpec {
        lore = lore == null ? List.of() : List.copyOf(lore);
        amount = Math.max(1, amount);
    }

    public static IconSpec material(String material, String name, List<String> lore) {
        return new IconSpec(material, null, name, lore, 1, false, null);
    }

    public IconSpec withLore(List<String> newLore) {
        return new IconSpec(material, nexoId, name, newLore, amount, glow, itemModel);
    }

    public IconSpec withName(String newName) {
        return new IconSpec(material, nexoId, newName, lore, amount, glow, itemModel);
    }
}
