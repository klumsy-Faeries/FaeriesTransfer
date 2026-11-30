package com.faeries.cosmeticcoins.config;

import com.faeries.cosmeticcoins.model.MenuLayouts;
import com.faeries.cosmeticcoins.model.ShopEntry;
import com.faeries.cosmeticcoins.model.ValueRules;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BundledConfigTest {

    private static final Logger LOGGER = Logger.getLogger("test");

    private static YamlConfiguration load(String name) {
        InputStream in = BundledConfigTest.class.getClassLoader().getResourceAsStream(name);
        assertNotNull(in, name + " missing from resources");
        return YamlConfiguration.loadConfiguration(new InputStreamReader(in, StandardCharsets.UTF_8));
    }

    @Test
    void configYml() {
        Settings settings = Settings.load(load("config.yml"), LOGGER);
        assertEquals("server-1", settings.serverName);
        assertEquals("cc_", settings.database.tablePrefix());
        assertEquals("jdbc:mariadb://127.0.0.1:3306/cosmeticcoins?useSSL=false&characterEncoding=utf8",
                settings.database.effectiveJdbcUrl());
        assertEquals("org.mariadb.jdbc.Driver", settings.database.driverClass());
        assertEquals(-1, settings.dailyCap);
        assertEquals(0, settings.cooldownMillis);
    }

    @Test
    void valuesYml() {
        ValueRules rules = ConfigLoaders.values(load("values.yml"), LOGGER);
        assertEquals(100, rules.defaultValue());
        assertEquals(0, rules.groupCount());
        assertEquals(0, rules.exactCount());
        assertEquals(3, rules.blockedCount());
        assertEquals(0, rules.blockedFileCount());
        assertFalse(rules.materials().restricts());
        assertTrue(rules.evaluate("hat_anything", null, "PAPER").isEligible());
        assertEquals(100, rules.evaluate("hat_anything", null).unitValue());
        assertEquals(100, rules.evaluate("unknown_id", "cosmetics").unitValue());
        assertEquals("default", rules.evaluate("sword_of_doom", "weapons").matchedBy());
        assertTrue(rules.evaluate("sword_of_doom", "weapons").isEligible());
        assertFalse(rules.evaluate("wrap_galaxy", null).isEligible());
        assertFalse(rules.evaluate("galaxy_wrap", null).isEligible());
        assertFalse(rules.evaluate("wraps_galaxy", null).isEligible());
    }

    @Test
    void shopYml() {
        Settings settings = Settings.load(load("config.yml"), LOGGER);
        ShopCatalog shop = ConfigLoaders.shop(load("shop.yml"), settings, LOGGER);
        assertEquals(3, shop.size());
        assertEquals(1, shop.pages());
        ShopEntry cosmetic = shop.get("cosmetic_key");
        ShopEntry wraps = shop.get("wraps_key");
        ShopEntry legacy = shop.get("legacy_key");
        assertEquals(400, cosmetic.price());
        assertEquals(400, wraps.price());
        assertEquals(100, legacy.price());
        assertEquals("cratekey give {player} legacy {amount}", legacy.reward().commands().get(0));
        assertTrue(legacy.reward().items().isEmpty());
        assertEquals(64, cosmetic.maxPerPurchase());
        assertEquals("Cosmetic Crate Key", cosmetic.icon().name());
    }

    @Test
    void menusYml() {
        MenuLayouts menus = ConfigLoaders.menus(load("menus.yml"), LOGGER);
        assertEquals(54, menus.turnIn().size());
        assertEquals(36, menus.turnIn().depositSlots().size());
        assertTrue(menus.turnIn().depositSlots().contains(0));
        assertTrue(menus.turnIn().depositSlots().contains(35));
        assertFalse(menus.turnIn().depositSlots().contains(49));
        assertEquals(49, menus.turnIn().confirm().slot());
        assertEquals(27, menus.shop().size());
        assertEquals(27, menus.confirm().size());
        assertEquals(13, menus.confirm().previewSlot());
    }

    @Test
    void messagesYmlHasAllKeys() {
        YamlConfiguration messages = load("messages.yml");
        String[] keys = {
                "prefix", "general.no-permission", "general.players-only", "general.player-not-found",
                "general.storage-unavailable", "general.invalid-number", "general.reloaded", "general.menus-closed-for-reload",
                "balance.own", "balance.other",
                "turn-in.not-nexo-item", "turn-in.blocked", "turn-in.wrong-material", "turn-in.no-value", "turn-in.menu-full", "turn-in.inventory-full",
                "turn-in.nothing-selected", "turn-in.busy", "turn-in.success", "turn-in.cooldown", "turn-in.daily-cap",
                "turn-in.failed-returned", "turn-in.failed-stored", "turn-in.items-returned", "turn-in.items-stored", "turn-in.item-changed",
                "shop.cannot-afford", "shop.limit-per-day", "shop.limit-lifetime", "shop.inventory-space", "shop.busy",
                "shop.success", "shop.failed", "shop.reward-stored",
                "pending.delivered", "pending.nothing", "pending.inventory-full",
                "admin.gave", "admin.took", "admin.set", "admin.received", "admin.history-header", "admin.history-line",
                "admin.history-empty", "admin.usage", "admin.check-no-item", "admin.check-not-nexo", "admin.check-result",
                "admin.verdict-eligible", "admin.verdict-blocked", "admin.verdict-wrong-material", "admin.verdict-no-value", "admin.find-header",
                "admin.find-more", "admin.find-line", "admin.find-none",
                "sounds.menu-open", "sounds.click", "sounds.deposit", "sounds.reject", "sounds.turn-in-success",
                "sounds.purchase-success", "sounds.error"
        };
        for (String key : keys) {
            assertTrue(messages.contains(key), "messages.yml is missing " + key);
        }
    }
}
