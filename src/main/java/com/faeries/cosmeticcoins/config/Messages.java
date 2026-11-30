package com.faeries.cosmeticcoins.config;

import com.faeries.cosmeticcoins.util.Placeholders;
import com.faeries.cosmeticcoins.util.Sounds;
import com.faeries.cosmeticcoins.util.Text;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.HashMap;
import java.util.Map;

public final class Messages {

    private final FileConfiguration config;
    private final String prefix;
    private final Map<String, Sound> sounds = new HashMap<>();

    public Messages(FileConfiguration config) {
        this.config = config;
        this.prefix = config.getString("prefix", "");
        var section = config.getConfigurationSection("sounds");
        if (section != null) {
            for (String key : section.getKeys(false)) {
                Sound sound = Sounds.parse(section.getString(key));
                if (sound != null) {
                    sounds.put(key, sound);
                }
            }
        }
    }

    public String raw(String key) {
        String value = config.getString(key);
        return value == null ? "<red>Missing message: " + key : value;
    }

    public Component component(String key, Placeholders placeholders) {
        return Text.parse(raw(key), placeholders);
    }

    public Component component(String key) {
        return component(key, null);
    }

    public void send(Audience audience, String key, Placeholders placeholders) {
        String raw = config.getString(key);
        if (raw == null) {
            audience.sendMessage(Text.parse("<red>Missing message: " + key));
            return;
        }
        if (raw.isBlank()) {
            return;
        }
        audience.sendMessage(Text.parse(prefix + raw, placeholders));
    }

    public void send(Audience audience, String key) {
        send(audience, key, null);
    }

    public void sound(Audience audience, String key) {
        Sound sound = sounds.get(key);
        if (sound != null) {
            audience.playSound(sound);
        }
    }
}
