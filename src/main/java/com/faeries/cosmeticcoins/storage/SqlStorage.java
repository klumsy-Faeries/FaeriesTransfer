package com.faeries.cosmeticcoins.storage;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class SqlStorage {

    private final String players;
    private final String transactions;
    private final String purchaseCounts;
    private final String pending;

    public SqlStorage(String prefix) {
        this.players = prefix + "players";
        this.transactions = prefix + "transactions";
        this.purchaseCounts = prefix + "purchase_counts";
        this.pending = prefix + "pending";
    }

    public void createSchema(Connection c) throws SQLException {
        try (Statement st = c.createStatement()) {
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + players + " ("
                    + "uuid CHAR(36) NOT NULL PRIMARY KEY,"
                    + "name VARCHAR(16) NOT NULL,"
                    + "balance BIGINT NOT NULL DEFAULT 0,"
                    + "last_turnin BIGINT NOT NULL DEFAULT 0,"
                    + "daily_day INT NOT NULL DEFAULT 0,"
                    + "daily_earned BIGINT NOT NULL DEFAULT 0,"
                    + "created_at BIGINT NOT NULL,"
                    + "updated_at BIGINT NOT NULL,"
                    + "INDEX idx_" + players + "_name (name)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + transactions + " ("
                    + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,"
                    + "uuid CHAR(36) NOT NULL,"
                    + "name VARCHAR(16) NOT NULL,"
                    + "type VARCHAR(16) NOT NULL,"
                    + "delta BIGINT NOT NULL,"
                    + "balance_after BIGINT NOT NULL,"
                    + "details TEXT NULL,"
                    + "actor VARCHAR(64) NULL,"
                    + "server VARCHAR(64) NOT NULL,"
                    + "created_at BIGINT NOT NULL,"
                    + "INDEX idx_" + transactions + "_uuid (uuid, id)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + purchaseCounts + " ("
                    + "uuid CHAR(36) NOT NULL,"
                    + "entry_id VARCHAR(64) NOT NULL,"
                    + "period_key INT NOT NULL,"
                    + "count BIGINT NOT NULL DEFAULT 0,"
                    + "PRIMARY KEY (uuid, entry_id, period_key)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
            st.executeUpdate("CREATE TABLE IF NOT EXISTS " + pending + " ("
                    + "id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,"
                    + "uuid CHAR(36) NOT NULL,"
                    + "kind VARCHAR(16) NOT NULL,"
                    + "status VARCHAR(16) NOT NULL,"
                    + "claimed_by VARCHAR(64) NULL,"
                    + "items MEDIUMBLOB NULL,"
                    + "commands TEXT NULL,"
                    + "reference VARCHAR(128) NULL,"
                    + "created_at BIGINT NOT NULL,"
                    + "updated_at BIGINT NOT NULL,"
                    + "INDEX idx_" + pending + "_uuid (uuid, status),"
                    + "INDEX idx_" + pending + "_claim (status, claimed_by)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
        }
    }

    public PlayerAccount loadOrCreate(Connection c, UUID uuid, String name) throws SQLException {
        long now = System.currentTimeMillis();
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO " + players
                + " (uuid, name, balance, last_turnin, daily_day, daily_earned, created_at, updated_at)"
                + " VALUES (?, ?, 0, 0, 0, 0, ?, ?) ON DUPLICATE KEY UPDATE name = ?, updated_at = ?")) {
            ps.setString(1, uuid.toString());
            ps.setString(2, name);
            ps.setLong(3, now);
            ps.setLong(4, now);
            ps.setString(5, name);
            ps.setLong(6, now);
            ps.executeUpdate();
        }
        return load(c, uuid).orElse(PlayerAccount.fresh(uuid, name));
    }

    public Optional<PlayerAccount> load(Connection c, UUID uuid) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT uuid, name, balance, last_turnin, daily_day, daily_earned FROM "
                + players + " WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(readAccount(rs)) : Optional.empty();
            }
        }
    }

    public Map<UUID, PlayerAccount> loadMany(Connection c, Collection<UUID> uuids) throws SQLException {
        Map<UUID, PlayerAccount> out = new HashMap<>();
        if (uuids.isEmpty()) {
            return out;
        }
        List<UUID> list = new ArrayList<>(uuids);
        int chunk = 300;
        for (int start = 0; start < list.size(); start += chunk) {
            List<UUID> part = list.subList(start, Math.min(list.size(), start + chunk));
            StringBuilder sql = new StringBuilder("SELECT uuid, name, balance, last_turnin, daily_day, daily_earned FROM ")
                    .append(players).append(" WHERE uuid IN (");
            for (int i = 0; i < part.size(); i++) {
                sql.append(i == 0 ? "?" : ",?");
            }
            sql.append(')');
            try (PreparedStatement ps = c.prepareStatement(sql.toString())) {
                for (int i = 0; i < part.size(); i++) {
                    ps.setString(i + 1, part.get(i).toString());
                }
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        PlayerAccount account = readAccount(rs);
                        out.put(account.uuid(), account);
                    }
                }
            }
        }
        return out;
    }

    public Optional<UUID> findUuidByName(Connection c, String name) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT uuid FROM " + players
                + " WHERE name = ? ORDER BY updated_at DESC LIMIT 1")) {
            ps.setString(1, name);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(UUID.fromString(rs.getString(1))) : Optional.empty();
            }
        }
    }

    private static PlayerAccount readAccount(ResultSet rs) throws SQLException {
        return new PlayerAccount(UUID.fromString(rs.getString("uuid")), rs.getString("name"), rs.getLong("balance"),
                rs.getLong("last_turnin"), rs.getInt("daily_day"), rs.getLong("daily_earned"));
    }

    // insert first so this is always a row lock, never a gap lock (deadlocks between new players otherwise)
    private PlayerAccount lockAccount(Connection c, UUID uuid, String name) throws SQLException {
        long now = System.currentTimeMillis();
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO " + players
                + " (uuid, name, balance, last_turnin, daily_day, daily_earned, created_at, updated_at)"
                + " VALUES (?, ?, 0, 0, 0, 0, ?, ?) ON DUPLICATE KEY UPDATE updated_at = updated_at")) {
            ps.setString(1, uuid.toString());
            ps.setString(2, name);
            ps.setLong(3, now);
            ps.setLong(4, now);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = c.prepareStatement("SELECT uuid, name, balance, last_turnin, daily_day, daily_earned FROM "
                + players + " WHERE uuid = ? FOR UPDATE")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    throw new SQLException("Could not create player row for " + uuid);
                }
                return readAccount(rs);
            }
        }
    }

    public TurnInOutcome turnIn(Connection c, TurnInRequest req) throws SQLException {
        PlayerAccount account = lockAccount(c, req.uuid(), req.name());
        long now = System.currentTimeMillis();
        if (!req.bypassCooldown() && req.cooldownMillis() > 0) {
            long elapsed = now - account.lastTurnIn();
            if (elapsed < req.cooldownMillis()) {
                return new TurnInOutcome.Cooldown(req.cooldownMillis() - elapsed);
            }
        }
        long earnedToday = account.dailyEarnedOn(req.dayKey());
        if (!req.bypassCap() && req.dailyCap() >= 0 && earnedToday + req.coins() > req.dailyCap()) {
            return new TurnInOutcome.DailyCap(req.dailyCap(), Math.max(0, req.dailyCap() - earnedToday));
        }
        long newBalance = Math.addExact(account.balance(), req.coins());
        long newEarned = earnedToday + req.coins();
        try (PreparedStatement ps = c.prepareStatement("UPDATE " + players
                + " SET balance = ?, last_turnin = ?, daily_day = ?, daily_earned = ?, name = ?, updated_at = ? WHERE uuid = ?")) {
            ps.setLong(1, newBalance);
            ps.setLong(2, now);
            ps.setInt(3, req.dayKey());
            ps.setLong(4, newEarned);
            ps.setString(5, req.name());
            ps.setLong(6, now);
            ps.setString(7, req.uuid().toString());
            ps.executeUpdate();
        }
        long txId = insertTransaction(c, req.uuid(), req.name(), TransactionRecord.TYPE_TURN_IN, req.coins(), newBalance,
                req.details(), null, req.server(), now);
        return new TurnInOutcome.Success(newBalance, newEarned, txId, now, req.dayKey());
    }

    public PurchaseOutcome purchase(Connection c, PurchaseRequest req) throws SQLException {
        PlayerAccount account = lockAccount(c, req.uuid(), req.name());
        if (account.balance() < req.total()) {
            return new PurchaseOutcome.Insufficient(account.balance(), req.total() - account.balance());
        }
        // same deal, make sure the counter rows exist before locking
        ensureCountRow(c, req.uuid(), req.entryId(), req.dayKey());
        ensureCountRow(c, req.uuid(), req.entryId(), 0);
        if (!req.bypassLimits()) {
            if (req.perDayLimit() >= 0) {
                long bought = lockCount(c, req.uuid(), req.entryId(), req.dayKey());
                if (bought + req.quantity() > req.perDayLimit()) {
                    return new PurchaseOutcome.LimitReached(true, req.perDayLimit(), (int) Math.max(0, req.perDayLimit() - bought));
                }
            }
            if (req.lifetimeLimit() >= 0) {
                long bought = lockCount(c, req.uuid(), req.entryId(), 0);
                if (bought + req.quantity() > req.lifetimeLimit()) {
                    return new PurchaseOutcome.LimitReached(false, req.lifetimeLimit(), (int) Math.max(0, req.lifetimeLimit() - bought));
                }
            }
        }
        long now = System.currentTimeMillis();
        long newBalance = account.balance() - req.total();
        try (PreparedStatement ps = c.prepareStatement("UPDATE " + players
                + " SET balance = ?, name = ?, updated_at = ? WHERE uuid = ?")) {
            ps.setLong(1, newBalance);
            ps.setString(2, req.name());
            ps.setLong(3, now);
            ps.setString(4, req.uuid().toString());
            ps.executeUpdate();
        }
        addCount(c, req.uuid(), req.entryId(), req.dayKey(), req.quantity());
        addCount(c, req.uuid(), req.entryId(), 0, req.quantity());
        long pendingId = insertPending(c, req.uuid(), PendingRecord.KIND_REWARD, PendingRecord.STATUS_CLAIMED, req.server(),
                req.rewardItems(), req.rewardCommandsJson(), "purchase:" + req.entryId() + ":" + req.quantity(), now);
        long txId = insertTransaction(c, req.uuid(), req.name(), TransactionRecord.TYPE_PURCHASE, -req.total(), newBalance,
                req.details() + " [pending #" + pendingId + "]", null, req.server(), now);
        return new PurchaseOutcome.Success(newBalance, pendingId, txId);
    }

    private long lockCount(Connection c, UUID uuid, String entryId, int periodKey) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT count FROM " + purchaseCounts
                + " WHERE uuid = ? AND entry_id = ? AND period_key = ? FOR UPDATE")) {
            ps.setString(1, uuid.toString());
            ps.setString(2, entryId);
            ps.setInt(3, periodKey);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getLong(1) : 0;
            }
        }
    }

    private void ensureCountRow(Connection c, UUID uuid, String entryId, int periodKey) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO " + purchaseCounts
                + " (uuid, entry_id, period_key, count) VALUES (?, ?, ?, 0) ON DUPLICATE KEY UPDATE count = count")) {
            ps.setString(1, uuid.toString());
            ps.setString(2, entryId);
            ps.setInt(3, periodKey);
            ps.executeUpdate();
        }
    }

    private void addCount(Connection c, UUID uuid, String entryId, int periodKey, int amount) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE " + purchaseCounts
                + " SET count = count + ? WHERE uuid = ? AND entry_id = ? AND period_key = ?")) {
            ps.setLong(1, amount);
            ps.setString(2, uuid.toString());
            ps.setString(3, entryId);
            ps.setInt(4, periodKey);
            ps.executeUpdate();
        }
    }

    public long[] purchaseCounts(Connection c, UUID uuid, String entryId, int dayKey) throws SQLException {
        long[] out = new long[2];
        try (PreparedStatement ps = c.prepareStatement("SELECT period_key, count FROM " + purchaseCounts
                + " WHERE uuid = ? AND entry_id = ? AND period_key IN (?, 0)")) {
            ps.setString(1, uuid.toString());
            ps.setString(2, entryId);
            ps.setInt(3, dayKey);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    if (rs.getInt(1) == 0) {
                        out[1] = rs.getLong(2);
                    } else {
                        out[0] = rs.getLong(2);
                    }
                }
            }
        }
        return out;
    }

    public long adminAdjust(Connection c, UUID uuid, String name, String type, long amount, String actor, String server)
            throws SQLException {
        PlayerAccount account = lockAccount(c, uuid, name);
        long newBalance = switch (type) {
            case TransactionRecord.TYPE_ADMIN_GIVE -> Math.addExact(account.balance(), amount);
            case TransactionRecord.TYPE_ADMIN_TAKE -> Math.max(0, account.balance() - amount);
            case TransactionRecord.TYPE_ADMIN_SET -> Math.max(0, amount);
            default -> throw new SQLException("Unknown admin type " + type);
        };
        long now = System.currentTimeMillis();
        try (PreparedStatement ps = c.prepareStatement("UPDATE " + players + " SET balance = ?, updated_at = ? WHERE uuid = ?")) {
            ps.setLong(1, newBalance);
            ps.setLong(2, now);
            ps.setString(3, uuid.toString());
            ps.executeUpdate();
        }
        insertTransaction(c, uuid, account.name(), type, newBalance - account.balance(), newBalance,
                "amount=" + amount, actor, server, now);
        return newBalance;
    }

    private long insertTransaction(Connection c, UUID uuid, String name, String type, long delta, long balanceAfter,
                                   String details, String actor, String server, long now) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO " + transactions
                + " (uuid, name, type, delta, balance_after, details, actor, server, created_at) VALUES (?,?,?,?,?,?,?,?,?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, name);
            ps.setString(3, type);
            ps.setLong(4, delta);
            ps.setLong(5, balanceAfter);
            ps.setString(6, details);
            ps.setString(7, actor);
            ps.setString(8, server);
            ps.setLong(9, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1;
            }
        }
    }

    public List<TransactionRecord> history(Connection c, UUID uuid, int page, int pageSize) throws SQLException {
        List<TransactionRecord> out = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT id, uuid, name, type, delta, balance_after, details, actor, server, created_at FROM "
                + transactions + " WHERE uuid = ? ORDER BY id DESC LIMIT ? OFFSET ?")) {
            ps.setString(1, uuid.toString());
            ps.setInt(2, pageSize);
            ps.setInt(3, Math.max(0, (page - 1) * pageSize));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    out.add(new TransactionRecord(rs.getLong("id"), UUID.fromString(rs.getString("uuid")), rs.getString("name"),
                            rs.getString("type"), rs.getLong("delta"), rs.getLong("balance_after"), rs.getString("details"),
                            rs.getString("actor"), rs.getString("server"), rs.getLong("created_at")));
                }
            }
        }
        return out;
    }

    public int historyCount(Connection c, UUID uuid) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM " + transactions + " WHERE uuid = ?")) {
            ps.setString(1, uuid.toString());
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public long insertPending(Connection c, UUID uuid, String kind, String status, String claimedBy, byte[] items,
                              String commandsJson, String reference, long now) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO " + pending
                + " (uuid, kind, status, claimed_by, items, commands, reference, created_at, updated_at) VALUES (?,?,?,?,?,?,?,?,?)",
                Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, uuid.toString());
            ps.setString(2, kind);
            ps.setString(3, status);
            ps.setString(4, claimedBy);
            ps.setBytes(5, items);
            ps.setString(6, commandsJson);
            ps.setString(7, reference);
            ps.setLong(8, now);
            ps.setLong(9, now);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                return keys.next() ? keys.getLong(1) : -1;
            }
        }
    }

    public List<PendingRecord> claimPending(Connection c, UUID uuid, String server) throws SQLException {
        List<Long> ids = new ArrayList<>();
        try (PreparedStatement ps = c.prepareStatement("SELECT id FROM " + pending + " WHERE uuid = ? AND status = ? ORDER BY id")) {
            ps.setString(1, uuid.toString());
            ps.setString(2, PendingRecord.STATUS_PENDING);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getLong(1));
                }
            }
        }
        List<PendingRecord> out = new ArrayList<>();
        long now = System.currentTimeMillis();
        for (long id : ids) {
            int updated;
            try (PreparedStatement ps = c.prepareStatement("UPDATE " + pending
                    + " SET status = ?, claimed_by = ?, updated_at = ? WHERE id = ? AND status = ?")) {
                ps.setString(1, PendingRecord.STATUS_CLAIMED);
                ps.setString(2, server);
                ps.setLong(3, now);
                ps.setLong(4, id);
                ps.setString(5, PendingRecord.STATUS_PENDING);
                updated = ps.executeUpdate();
            }
            if (updated == 1) {
                loadPending(c, id).ifPresent(out::add);
            }
        }
        return out;
    }

    public Optional<PendingRecord> loadPending(Connection c, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT id, uuid, kind, status, claimed_by, items, commands, reference, created_at FROM "
                + pending + " WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(new PendingRecord(rs.getLong("id"), UUID.fromString(rs.getString("uuid")), rs.getString("kind"),
                        rs.getString("status"), rs.getString("claimed_by"), rs.getBytes("items"), rs.getString("commands"),
                        rs.getString("reference"), rs.getLong("created_at")));
            }
        }
    }

    public int countPending(Connection c, UUID uuid) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("SELECT COUNT(*) FROM " + pending + " WHERE uuid = ? AND status <> ?")) {
            ps.setString(1, uuid.toString());
            ps.setString(2, PendingRecord.STATUS_DELIVERED);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public void markDelivered(Connection c, long id) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE " + pending
                + " SET status = ?, items = NULL, commands = NULL, updated_at = ? WHERE id = ?")) {
            ps.setString(1, PendingRecord.STATUS_DELIVERED);
            ps.setLong(2, System.currentTimeMillis());
            ps.setLong(3, id);
            ps.executeUpdate();
        }
    }

    public void release(Connection c, long id, byte[] remainingItems, boolean clearCommands) throws SQLException {
        String sql = clearCommands
                ? "UPDATE " + pending + " SET status = ?, claimed_by = NULL, items = ?, commands = NULL, updated_at = ? WHERE id = ?"
                : "UPDATE " + pending + " SET status = ?, claimed_by = NULL, items = ?, updated_at = ? WHERE id = ?";
        try (PreparedStatement ps = c.prepareStatement(sql)) {
            ps.setString(1, PendingRecord.STATUS_PENDING);
            ps.setBytes(2, remainingItems);
            ps.setLong(3, System.currentTimeMillis());
            ps.setLong(4, id);
            ps.executeUpdate();
        }
    }

    public int releaseClaimedBy(Connection c, String server, long olderThanMillis) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("UPDATE " + pending
                + " SET status = ?, claimed_by = NULL, updated_at = ? WHERE status = ? AND claimed_by = ? AND updated_at < ?")) {
            ps.setString(1, PendingRecord.STATUS_PENDING);
            ps.setLong(2, System.currentTimeMillis());
            ps.setString(3, PendingRecord.STATUS_CLAIMED);
            ps.setString(4, server);
            ps.setLong(5, System.currentTimeMillis() - olderThanMillis);
            return ps.executeUpdate();
        }
    }
}
