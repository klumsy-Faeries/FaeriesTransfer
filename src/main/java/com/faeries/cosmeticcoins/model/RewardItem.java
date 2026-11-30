package com.faeries.cosmeticcoins.model;

import java.util.Locale;

public record RewardItem(String nexoId, String material, int amount) {

    public RewardItem {
        amount = Math.max(1, amount);
    }

    public boolean isNexo() {
        return nexoId != null;
    }

    public static RewardItem parse(String line) {
        if (line == null || line.isBlank()) {
            return null;
        }
        String[] parts = line.trim().split("\\s+");
        String ref = parts[0];
        int amount = 1;
        if (parts.length > 1) {
            try {
                amount = Integer.parseInt(parts[1]);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        String lower = ref.toLowerCase(Locale.ROOT);
        if (lower.startsWith("nexo:")) {
            String id = ref.substring("nexo:".length());
            return id.isBlank() ? null : new RewardItem(id, null, amount);
        }
        if (lower.startsWith("minecraft:")) {
            ref = ref.substring("minecraft:".length());
        }
        return new RewardItem(null, ref.toUpperCase(Locale.ROOT), amount);
    }

    public String describe() {
        return (isNexo() ? "nexo:" + nexoId : material) + " x" + amount;
    }
}
