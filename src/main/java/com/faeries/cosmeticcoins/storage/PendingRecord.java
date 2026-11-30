package com.faeries.cosmeticcoins.storage;

import java.util.UUID;

// PENDING -> CLAIMED -> DELIVERED, crash-stuck CLAIMED rows get released on startup
public record PendingRecord(long id, UUID uuid, String kind, String status, String claimedBy, byte[] items,
                            String commandsJson, String reference, long createdAt) {

    public static final String KIND_RETURN = "RETURN";
    public static final String KIND_REWARD = "REWARD";

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_CLAIMED = "CLAIMED";
    public static final String STATUS_DELIVERED = "DELIVERED";
}
