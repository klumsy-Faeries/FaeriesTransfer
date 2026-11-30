package com.faeries.cosmeticcoins.storage;

public sealed interface PurchaseOutcome {

    record Success(long balanceAfter, long pendingId, long transactionId) implements PurchaseOutcome {
    }

    record Insufficient(long balance, long missing) implements PurchaseOutcome {
    }

    record LimitReached(boolean daily, int limit, int remaining) implements PurchaseOutcome {
    }

    record Error(String message) implements PurchaseOutcome {
    }
}
