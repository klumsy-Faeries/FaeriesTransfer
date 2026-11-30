package com.faeries.cosmeticcoins.storage;

import java.util.UUID;

public record TurnInRequest(UUID uuid, String name, long coins, int itemCount, String details, long cooldownMillis,
                            long dailyCap, int dayKey, boolean bypassCooldown, boolean bypassCap, String server) {
}
