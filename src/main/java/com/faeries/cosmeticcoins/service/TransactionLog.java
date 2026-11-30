package com.faeries.cosmeticcoins.service;

import com.faeries.cosmeticcoins.config.ConfigManager;
import com.faeries.cosmeticcoins.util.TimeUtil;

import java.io.BufferedWriter;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.time.ZoneId;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class TransactionLog {

    private final ConfigManager config;
    private final Logger logger;
    private final File file;
    private BufferedWriter writer;

    public TransactionLog(ConfigManager config, Logger logger, File dataFolder) {
        this.config = config;
        this.logger = logger;
        this.file = new File(new File(dataFolder, "logs"), "transactions.log");
    }

    public void log(String type, UUID uuid, String name, long delta, long balanceAfter, String details, String actor) {
        var settings = config.settings();
        if (!settings.logFile && !settings.logConsole) {
            return;
        }
        String line = "[" + TimeUtil.timestamp(System.currentTimeMillis(), ZoneId.systemDefault()) + "] "
                + type + " " + name + " (" + uuid + ") " + (delta >= 0 ? "+" : "") + delta + " -> " + balanceAfter
                + " | server=" + settings.serverName
                + (actor == null ? "" : " | by=" + actor)
                + (details == null || details.isBlank() ? "" : " | " + details);
        if (settings.logConsole) {
            logger.info(line);
        }
        if (settings.logFile) {
            writeLine(line);
        }
    }

    private synchronized void writeLine(String line) {
        try {
            if (writer == null) {
                Files.createDirectories(file.getParentFile().toPath());
                writer = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            }
            writer.write(line);
            writer.newLine();
            writer.flush();
        } catch (IOException e) {
            logger.log(Level.WARNING, "Could not write to transactions.log", e);
            writer = null;
        }
    }

    public synchronized void close() {
        if (writer != null) {
            try {
                writer.close();
            } catch (IOException ignored) {
                // nothing to do on shutdown
            }
            writer = null;
        }
    }
}
