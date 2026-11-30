package com.faeries.cosmeticcoins.service;

import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

// last resort for when the db is down, stored in data/fallback.yml on this server
public final class LocalFallbackStore {

    private final File file;
    private final Logger logger;
    private final YamlConfiguration data;

    public LocalFallbackStore(File dataFolder, Logger logger) {
        this.file = new File(new File(dataFolder, "data"), "fallback.yml");
        this.logger = logger;
        this.data = file.exists() ? YamlConfiguration.loadConfiguration(file) : new YamlConfiguration();
    }

    public synchronized boolean store(UUID uuid, byte[] items, String reference) {
        if (items == null || items.length == 0) {
            return true;
        }
        List<String> list = new ArrayList<>(data.getStringList(uuid.toString()));
        list.add(Base64.getEncoder().encodeToString(items));
        data.set(uuid.toString(), list);
        logger.warning("Stored items for " + uuid + " in the local fallback file (" + reference + ") because the database is unavailable.");
        return save();
    }

    public synchronized boolean has(UUID uuid) {
        return data.contains(uuid.toString());
    }

    public synchronized List<byte[]> take(UUID uuid) {
        List<byte[]> out = new ArrayList<>();
        for (String encoded : data.getStringList(uuid.toString())) {
            try {
                out.add(Base64.getDecoder().decode(encoded));
            } catch (IllegalArgumentException e) {
                logger.warning("Corrupt fallback entry for " + uuid + " skipped.");
            }
        }
        if (!out.isEmpty() || data.contains(uuid.toString())) {
            data.set(uuid.toString(), null);
            save();
        }
        return out;
    }

    private boolean save() {
        try {
            File dir = file.getParentFile();
            if (!dir.exists() && !dir.mkdirs()) {
                throw new IOException("could not create " + dir);
            }
            data.save(file);
            return true;
        } catch (IOException e) {
            logger.log(Level.SEVERE, "Could not write fallback.yml", e);
            return false;
        }
    }
}
