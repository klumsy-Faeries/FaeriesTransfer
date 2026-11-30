package com.faeries.cosmeticcoins.storage;

import java.util.UUID;

public record TransactionRecord(long id, UUID uuid, String name, String type, long delta, long balanceAfter,
                                String details, String actor, String server, long createdAt) {

    public static final String TYPE_TURN_IN = "TURN_IN";
    public static final String TYPE_PURCHASE = "PURCHASE";
    public static final String TYPE_ADMIN_GIVE = "ADMIN_GIVE";
    public static final String TYPE_ADMIN_TAKE = "ADMIN_TAKE";
    public static final String TYPE_ADMIN_SET = "ADMIN_SET";
}
