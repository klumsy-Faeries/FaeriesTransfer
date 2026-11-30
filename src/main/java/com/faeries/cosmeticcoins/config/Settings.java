package com.faeries.cosmeticcoins.config;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.logging.Logger;

public final class Settings {

    public record Database(String type, String host, int port, String database, String username, String password,
                           String tablePrefix, int poolSize, long connectionTimeoutMs, Map<String, String> properties,
                           String jdbcUrl) {

        public boolean isMysqlDriver() {
            return "MYSQL".equalsIgnoreCase(type);
        }

        public String effectiveJdbcUrl() {
            if (jdbcUrl != null && !jdbcUrl.isBlank()) {
                return jdbcUrl.trim();
            }
            StringBuilder sb = new StringBuilder("jdbc:")
                    .append(isMysqlDriver() ? "mysql" : "mariadb")
                    .append("://").append(host).append(':').append(port).append('/').append(database);
            boolean first = true;
            for (Map.Entry<String, String> entry : properties.entrySet()) {
                sb.append(first ? '?' : '&').append(entry.getKey()).append('=').append(entry.getValue());
                first = false;
            }
            return sb.toString();
        }

        public String driverClass() {
            return isMysqlDriver() ? "com.mysql.cj.jdbc.Driver" : "org.mariadb.jdbc.Driver";
        }
    }

    public final String serverName;
    public final Database database;
    public final int cacheRefreshSeconds;
    public final long cooldownMillis;
    public final long dailyCap;
    public final ZoneId dailyZone;
    public final boolean turnInNpcEnabled;
    public final String turnInNpcTag;
    public final boolean shopNpcEnabled;
    public final String shopNpcTag;
    public final int defaultMaxPerPurchase;
    public final boolean requireInventorySpace;
    public final long pendingDeliveryDelayTicks;
    public final boolean logDatabase;
    public final boolean logFile;
    public final boolean logConsole;
    public final String coinGrouping;

    private Settings(FileConfiguration c, Logger logger) {
        this.serverName = c.getString("server-name", "server-1");

        ConfigurationSection db = c.getConfigurationSection("database");
        Map<String, String> props = new LinkedHashMap<>();
        if (db != null) {
            ConfigurationSection ps = db.getConfigurationSection("properties");
            if (ps != null) {
                for (String key : ps.getKeys(false)) {
                    props.put(key, String.valueOf(ps.get(key)));
                }
            }
        }
        this.database = new Database(
                c.getString("database.type", "MARIADB").toUpperCase(Locale.ROOT),
                c.getString("database.host", "127.0.0.1"),
                c.getInt("database.port", 3306),
                c.getString("database.database", "cosmeticcoins"),
                c.getString("database.username", "root"),
                c.getString("database.password", ""),
                sanitizePrefix(c.getString("database.table-prefix", "cc_")),
                Math.max(1, c.getInt("database.pool-size", 8)),
                Math.max(1000, c.getLong("database.connection-timeout-ms", 8000)),
                props,
                c.getString("database.jdbc-url", ""));

        this.cacheRefreshSeconds = Math.max(5, c.getInt("balance-cache.refresh-seconds", 20));
        this.cooldownMillis = Math.max(0, c.getLong("turn-in.cooldown-seconds", 0)) * 1000L;
        this.dailyCap = c.getLong("turn-in.daily-cap", -1);
        ZoneId zone;
        try {
            zone = ZoneId.of(c.getString("turn-in.daily-reset-timezone", "UTC"));
        } catch (DateTimeException e) {
            logger.warning("Invalid turn-in.daily-reset-timezone, using UTC.");
            zone = ZoneId.of("UTC");
        }
        this.dailyZone = zone;
        this.turnInNpcEnabled = c.getBoolean("turn-in.npc.enabled", true);
        this.turnInNpcTag = c.getString("turn-in.npc.scoreboard-tag", "cosmetic_turnin");
        this.shopNpcEnabled = c.getBoolean("shop.npc.enabled", true);
        this.shopNpcTag = c.getString("shop.npc.scoreboard-tag", "cosmetic_shop");
        this.defaultMaxPerPurchase = Math.max(1, c.getInt("shop.default-max-per-purchase", 64));
        this.requireInventorySpace = c.getBoolean("shop.require-inventory-space", true);
        this.pendingDeliveryDelayTicks = Math.max(0, c.getLong("pending.delivery-delay-ticks", 60));
        this.logDatabase = c.getBoolean("logging.database", true);
        this.logFile = c.getBoolean("logging.file", true);
        this.logConsole = c.getBoolean("logging.console", false);
        this.coinGrouping = c.getString("coin-format.grouping", ",");
    }

    public static Settings load(FileConfiguration config, Logger logger) {
        return new Settings(config, logger);
    }

    private static String sanitizePrefix(String prefix) {
        if (prefix == null) {
            return "cc_";
        }
        String clean = prefix.replaceAll("[^A-Za-z0-9_]", "");
        return clean.isEmpty() ? "cc_" : clean;
    }
}
