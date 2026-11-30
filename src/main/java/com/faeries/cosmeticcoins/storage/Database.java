package com.faeries.cosmeticcoins.storage;

import com.faeries.cosmeticcoins.config.Settings;
import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class Database implements AutoCloseable {

    @FunctionalInterface
    public interface SqlFunction<T> {
        T apply(Connection connection) throws SQLException;
    }

    // keeps its future so a forced shutdown can fail it instead of dropping it
    private record Job(CompletableFuture<?> future, Runnable body) implements Runnable {
        @Override
        public void run() {
            body.run();
        }
    }

    private static final int DEADLOCK_RETRIES = 3;

    private final HikariDataSource dataSource;
    private final ExecutorService executor;
    private final Logger logger;
    private volatile boolean closed;

    public Database(Settings.Database cfg, Logger logger) {
        this.logger = logger;
        HikariConfig hc = new HikariConfig();
        hc.setPoolName("CosmeticCoins");
        hc.setJdbcUrl(cfg.effectiveJdbcUrl());
        hc.setDriverClassName(cfg.driverClass());
        hc.setUsername(cfg.username());
        hc.setPassword(cfg.password());
        hc.setMaximumPoolSize(cfg.poolSize());
        hc.setMinimumIdle(Math.min(2, cfg.poolSize()));
        hc.setConnectionTimeout(cfg.connectionTimeoutMs());
        hc.setMaxLifetime(TimeUnit.MINUTES.toMillis(25));
        hc.setKeepaliveTime(TimeUnit.MINUTES.toMillis(5));
        hc.setAutoCommit(true);
        hc.addDataSourceProperty("cachePrepStmts", "true");
        hc.addDataSourceProperty("prepStmtCacheSize", "250");
        hc.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        this.dataSource = new HikariDataSource(hc);

        AtomicInteger counter = new AtomicInteger();
        ThreadFactory factory = runnable -> {
            Thread thread = new Thread(runnable, "CosmeticCoins-DB-" + counter.incrementAndGet());
            thread.setDaemon(true);
            return thread;
        };
        this.executor = Executors.newFixedThreadPool(cfg.poolSize(), factory);
    }

    public Connection connection() throws SQLException {
        return dataSource.getConnection();
    }

    public boolean isClosed() {
        return closed;
    }

    public <T> CompletableFuture<T> supply(SqlFunction<T> fn) {
        CompletableFuture<T> future = new CompletableFuture<>();
        Runnable body = () -> {
            T result;
            try (Connection connection = connection()) {
                result = fn.apply(connection);
            } catch (Throwable t) {
                future.completeExceptionally(t);
                return;
            }
            // complete after the conn is back in the pool, dependent stages may want one
            future.complete(result);
        };
        try {
            executor.execute(new Job(future, body));
        } catch (RejectedExecutionException rejected) {
            future.completeExceptionally(rejected);
        }
        return future;
    }

    public <T> CompletableFuture<T> transaction(SqlFunction<T> fn) {
        return supply(connection -> runTransaction(connection, fn));
    }

    // runs on the current thread, db executor only
    public <T> T transactionNow(SqlFunction<T> fn) throws SQLException {
        try (Connection connection = connection()) {
            return runTransaction(connection, fn);
        }
    }

    public <T> T supplyNow(SqlFunction<T> fn) throws SQLException {
        try (Connection connection = connection()) {
            return fn.apply(connection);
        }
    }

    private <T> T runTransaction(Connection connection, SqlFunction<T> fn) throws SQLException {
        boolean previous = connection.getAutoCommit();
        connection.setAutoCommit(false);
        try {
            for (int attempt = 1; ; attempt++) {
                try {
                    T result = fn.apply(connection);
                    connection.commit();
                    return result;
                } catch (Throwable t) {
                    try {
                        connection.rollback();
                    } catch (SQLException rollback) {
                        t.addSuppressed(rollback);
                    }
                    if (t instanceof SQLException sql && isRetryable(sql) && attempt < DEADLOCK_RETRIES) {
                        logger.fine("Retrying transaction after " + sql.getSQLState() + " (attempt " + attempt + ")");
                        sleepBackoff(attempt);
                        continue;
                    }
                    throw t;
                }
            }
        } finally {
            connection.setAutoCommit(previous);
        }
    }

    private static boolean isRetryable(SQLException e) {
        // 40001/1213 = deadlock, 1205 = lock wait timeout
        return "40001".equals(e.getSQLState()) || e.getErrorCode() == 1213 || e.getErrorCode() == 1205;
    }

    private static void sleepBackoff(int attempt) {
        try {
            Thread.sleep(25L * attempt + (long) (Math.random() * 50));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Override
    public void close() {
        closed = true;
        executor.shutdown();
        List<Runnable> dropped = List.of();
        try {
            if (!executor.awaitTermination(15, TimeUnit.SECONDS)) {
                logger.warning("Database executor did not finish within 15s; forcing shutdown.");
                dropped = executor.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            dropped = executor.shutdownNow();
        }
        for (Runnable runnable : dropped) {
            if (runnable instanceof Job job) {
                job.future().completeExceptionally(new RejectedExecutionException("database shut down"));
            }
        }
        try {
            dataSource.close();
        } catch (RuntimeException e) {
            logger.log(Level.WARNING, "Error closing the connection pool", e);
        }
    }
}
