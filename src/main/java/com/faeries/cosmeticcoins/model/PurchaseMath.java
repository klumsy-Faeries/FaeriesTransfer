package com.faeries.cosmeticcoins.model;

public final class PurchaseMath {

    private PurchaseMath() {
    }

    public static long total(long unitPrice, int quantity) {
        if (unitPrice < 0 || quantity <= 0) {
            throw new IllegalArgumentException("price and quantity must be positive");
        }
        return Math.multiplyExact(unitPrice, (long) quantity);
    }

    public static long missing(long balance, long total) {
        return Math.max(0, total - balance);
    }

    public static int maxAffordable(long balance, long unitPrice, int max) {
        if (unitPrice <= 0) {
            return Math.max(1, max);
        }
        long q = balance / unitPrice;
        return (int) Math.max(1, Math.min(max, q));
    }

    public static int clampQuantity(int quantity, int max) {
        return Math.max(1, Math.min(Math.max(1, max), quantity));
    }
}
