package com.faeries.cosmeticcoins.storage;

public sealed interface TurnInOutcome {

    record Success(long balanceAfter, long dailyEarned, long transactionId, long turnInTime, int dayKey) implements TurnInOutcome {
    }

    record Cooldown(long remainingMillis) implements TurnInOutcome {
    }

    record DailyCap(long cap, long remaining) implements TurnInOutcome {
    }

    // itemsStored = items were already parked durably
    record Error(boolean itemsStored, String message) implements TurnInOutcome {
    }
}
