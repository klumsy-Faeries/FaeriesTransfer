package com.faeries.cosmeticcoins.util;

import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;

import java.util.Locale;

public final class Sounds {

    private Sounds() {
    }

    public static Sound parse(String definition) {
        if (definition == null || definition.isBlank()) {
            return null;
        }
        String[] parts = definition.trim().split("\\s+");
        String keyText = parts[0].toLowerCase(Locale.ROOT);
        if (!keyText.contains(":")) {
            keyText = "minecraft:" + keyText;
        }
        if (!Key.parseable(keyText)) {
            return null;
        }
        float volume = 1.0f;
        float pitch = 1.0f;
        try {
            if (parts.length > 1) {
                volume = Float.parseFloat(parts[1]);
            }
            if (parts.length > 2) {
                pitch = Float.parseFloat(parts[2]);
            }
        } catch (NumberFormatException ignored) {
            // keep defaults
        }
        return Sound.sound(Key.key(keyText), Sound.Source.MASTER, volume, pitch);
    }
}
