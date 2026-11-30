package com.faeries.cosmeticcoins.storage;

import java.util.UUID;

public record PlayerAccount(UUID uuid, String name, long balance, long lastTurnIn, int dailyDay, long dailyEarned) {

    public long dailyEarnedOn(int dayKey) {
        return dailyDay == dayKey ? dailyEarned : 0;
    }

    public PlayerAccount withBalance(long newBalance) {
        return new PlayerAccount(uuid, name, newBalance, lastTurnIn, dailyDay, dailyEarned);
    }

    public PlayerAccount afterTurnIn(long newBalance, long turnInTime, int dayKey, long newDailyEarned) {
        return new PlayerAccount(uuid, name, newBalance, turnInTime, dayKey, newDailyEarned);
    }

    public static PlayerAccount fresh(UUID uuid, String name) {
        return new PlayerAccount(uuid, name, 0, 0, 0, 0);
    }
}
