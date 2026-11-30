package com.faeries.cosmeticcoins.config;

import com.faeries.cosmeticcoins.model.MenuLayouts;
import com.faeries.cosmeticcoins.model.ValueRules;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Logger;

// missing keys fall back to the defaults in the jar
public final class ConfigManager {

    private final JavaPlugin plugin;
    private final Logger logger;

    private volatile Settings settings;
    private volatile Messages messages;
    private volatile ValueRules values;
    private volatile ShopCatalog shop;
    private volatile MenuLayouts menus;

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.logger = plugin.getLogger();
    }

    public void load() {
        Settings newSettings = Settings.load(read("config.yml"), logger);
        Messages newMessages = new Messages(read("messages.yml"));
        ValueRules newValues = ConfigLoaders.values(read("values.yml"), logger);
        ShopCatalog newShop = ConfigLoaders.shop(read("shop.yml"), newSettings, logger);
        MenuLayouts newMenus = ConfigLoaders.menus(read("menus.yml"), logger);

        this.settings = newSettings;
        this.messages = newMessages;
        this.values = newValues;
        this.shop = newShop;
        this.menus = newMenus;

        logger.info("Loaded " + newValues.exactCount() + " item values, " + newValues.groupCount() + " value groups, "
                + newValues.blockedCount() + " blocked id patterns, " + newValues.blockedFileCount()
                + " blocked file patterns, " + newValues.materials().allowed().size() + " allowed / "
                + newValues.materials().blocked().size() + " blocked materials and " + newShop.size() + " shop entries.");
    }

    private FileConfiguration read(String name) {
        File file = new File(plugin.getDataFolder(), name);
        if (!file.exists()) {
            plugin.saveResource(name, false);
        }
        YamlConfiguration config = YamlConfiguration.loadConfiguration(file);
        InputStream defaults = plugin.getResource(name);
        if (defaults != null) {
            YamlConfiguration def = YamlConfiguration.loadConfiguration(new InputStreamReader(defaults, StandardCharsets.UTF_8));
            config.setDefaults(def);
        }
        return config;
    }

    public Settings settings() {
        return settings;
    }

    public Messages messages() {
        return messages;
    }

    public ValueRules values() {
        return values;
    }

    public ShopCatalog shop() {
        return shop;
    }

    public MenuLayouts menus() {
        return menus;
    }
}
