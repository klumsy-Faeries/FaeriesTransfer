package com.faeries.cosmeticcoins.storage;

import java.util.UUID;

public record PurchaseRequest(UUID uuid, String name, String entryId, String entryName, int quantity, long unitPrice,
                              long total, int perDayLimit, int lifetimeLimit, int dayKey, boolean bypassLimits,
                              String server, byte[] rewardItems, String rewardCommandsJson, String details) {
}
