package com.faeries.cosmeticcoins.config;

import com.faeries.cosmeticcoins.model.ButtonSpec;
import com.faeries.cosmeticcoins.model.IconSpec;
import com.faeries.cosmeticcoins.model.MenuLayouts;
import com.faeries.cosmeticcoins.model.Reward;
import com.faeries.cosmeticcoins.model.RewardItem;
import com.faeries.cosmeticcoins.model.ShopEntry;
import com.faeries.cosmeticcoins.model.ValueRules;
import com.faeries.cosmeticcoins.util.Glob;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;

final class ConfigLoaders {

    private ConfigLoaders() {
    }

    static ValueRules values(FileConfiguration c, Logger logger) {
        long defaultValue = c.getLong("default-value", -1);
        Map<String, Long> exact = new LinkedHashMap<>();
        ConfigurationSection items = c.getConfigurationSection("items");
        if (items != null) {
            for (String id : items.getKeys(false)) {
                if (items.isLong(id) || items.isInt(id)) {
                    exact.put(id, items.getLong(id));
                } else {
                    logger.warning("values.yml: item '" + id + "' has a non-numeric value and was ignored.");
                }
            }
        }
        List<ValueRules.Group> groups = new ArrayList<>();
        ConfigurationSection groupSection = c.getConfigurationSection("groups");
        if (groupSection != null) {
            for (String name : groupSection.getKeys(false)) {
                ConfigurationSection g = groupSection.getConfigurationSection(name);
                if (g == null) {
                    continue;
                }
                List<Glob> idPatterns = new ArrayList<>();
                for (String p : g.getStringList("match")) {
                    if (p != null && !p.isBlank()) {
                        idPatterns.add(Glob.compile(p));
                    }
                }
                List<Glob> filePatterns = new ArrayList<>();
                for (String p : g.getStringList("files")) {
                    if (p != null && !p.isBlank()) {
                        filePatterns.add(Glob.compile(p.replace('\\', '/')));
                    }
                }
                if (idPatterns.isEmpty() && filePatterns.isEmpty()) {
                    logger.warning("values.yml: group '" + name + "' has no 'match' or 'files' patterns and was ignored.");
                    continue;
                }
                groups.add(new ValueRules.Group(name, g.getLong("value", -1), idPatterns, filePatterns));
            }
        }
        Set<String> allowedMaterials = new LinkedHashSet<>();
        for (String name : c.getStringList("materials.allowed")) {
            String clean = ValueRules.Materials.normalizeName(name);
            if (clean.isEmpty() || !clean.matches("[A-Z0-9_]+")) {
                logger.warning("values.yml: materials.allowed entry '" + name + "' is not a material name and was ignored.");
            } else {
                allowedMaterials.add(clean);
            }
        }
        Set<String> blockedMaterials = new LinkedHashSet<>();
        for (String name : c.getStringList("materials.blocked")) {
            String clean = ValueRules.Materials.normalizeName(name);
            if (clean.isEmpty() || !clean.matches("[A-Z0-9_]+")) {
                logger.warning("values.yml: materials.blocked entry '" + name + "' is not a material name and was ignored.");
            } else {
                blockedMaterials.add(clean);
            }
        }
        return new ValueRules(defaultValue, exact, groups, c.getStringList("blocked"), c.getStringList("blocked-files"),
                new ValueRules.Materials(allowedMaterials, blockedMaterials));
    }

    static ShopCatalog shop(FileConfiguration c, Settings settings, Logger logger) {
        Map<String, ShopEntry> entries = new LinkedHashMap<>();
        Set<String> usedSlots = new LinkedHashSet<>();
        ConfigurationSection section = c.getConfigurationSection("entries");
        if (section == null) {
            return new ShopCatalog(entries);
        }
        for (String id : section.getKeys(false)) {
            ConfigurationSection e = section.getConfigurationSection(id);
            if (e == null) {
                continue;
            }
            if (!id.matches("[A-Za-z0-9_\\-]{1,64}")) {
                logger.warning("shop.yml: entry id '" + id + "' must be 1-64 letters, digits, _ or - and was skipped.");
                continue;
            }
            long price = e.getLong("price", -1);
            if (price < 0) {
                logger.warning("shop.yml: entry '" + id + "' has no valid price and was skipped.");
                continue;
            }
            int slot = e.getInt("slot", -1);
            if (slot < 0) {
                logger.warning("shop.yml: entry '" + id + "' has no slot and was skipped.");
                continue;
            }
            int page = Math.max(1, e.getInt("page", 1));
            if (!usedSlots.add(page + ":" + slot)) {
                logger.warning("shop.yml: entry '" + id + "' uses page " + page + " slot " + slot
                        + " which another entry already occupies; it was skipped.");
                continue;
            }
            List<RewardItem> rewardItems = new ArrayList<>();
            for (String line : e.getStringList("reward.items")) {
                RewardItem item = RewardItem.parse(line);
                if (item == null) {
                    logger.warning("shop.yml: entry '" + id + "' has an invalid reward item line '" + line + "'.");
                } else {
                    rewardItems.add(item);
                }
            }
            List<String> commands = new ArrayList<>();
            for (String cmd : e.getStringList("reward.commands")) {
                if (cmd != null && !cmd.isBlank()) {
                    commands.add(cmd.startsWith("/") ? cmd.substring(1) : cmd);
                }
            }
            Reward reward = new Reward(rewardItems, commands, e.getBoolean("reward.commands-per-unit", false));
            if (reward.isEmpty()) {
                logger.warning("shop.yml: entry '" + id + "' has no reward items or commands.");
            }
            IconSpec icon = icon(e.getConfigurationSection("icon"), "PAPER", e.getString("name", id), e.getStringList("description"));
            entries.put(id, new ShopEntry(
                    id,
                    page,
                    slot,
                    e.getString("name", id),
                    e.getStringList("description"),
                    icon,
                    price,
                    e.getInt("max-per-purchase", settings.defaultMaxPerPurchase),
                    e.getString("permission", ""),
                    e.getInt("limit.per-day", -1),
                    e.getInt("limit.lifetime", -1),
                    reward));
        }
        return new ShopCatalog(entries);
    }

    static MenuLayouts menus(FileConfiguration c, Logger logger) {
        ConfigurationSection t = required(c, "turn-in");
        int turnInRows = rows(t, 6);
        Set<Integer> deposit = parseSlots(t.getStringList("deposit-slots"), turnInRows * 9, logger);
        if (deposit.isEmpty()) {
            logger.warning("menus.yml: turn-in.deposit-slots is empty; using slots 0-35.");
            for (int i = 0; i < Math.min(36, turnInRows * 9); i++) {
                deposit.add(i);
            }
        }
        ConfigurationSection tb = t.getConfigurationSection("buttons");
        MenuLayouts.TurnIn turnIn = new MenuLayouts.TurnIn(
                t.getString("title", "Cosmetic Turn-In"), turnInRows, deposit,
                icon(t.getConfigurationSection("filler"), "BLACK_STAINED_GLASS_PANE", " ", List.of()),
                t.getStringList("deposited-lore"),
                button(tb, "confirm", 49, "LIME_DYE"),
                button(tb, "confirm-empty", 49, "GRAY_DYE"),
                button(tb, "processing", 49, "CLOCK"),
                button(tb, "return-all", 45, "BARRIER"),
                button(tb, "shop", 51, "EMERALD"),
                button(tb, "balance", 53, "SUNFLOWER"),
                button(tb, "info", 47, "BOOK"),
                t.getString("summary-line", "<gray>- <white>{amount}x {id}</white> <dark_gray>= <gold>{total}"));
        // buttons can't overlap deposit slots
        for (ButtonSpec b : List.of(turnIn.confirm(), turnIn.returnAll(), turnIn.shop(), turnIn.balance(), turnIn.info())) {
            if (deposit.contains(b.slot())) {
                logger.warning("menus.yml: turn-in button slot " + b.slot() + " overlaps a deposit slot; the button wins.");
                deposit.remove(b.slot());
            }
        }

        ConfigurationSection s = required(c, "shop");
        ConfigurationSection sb = s.getConfigurationSection("buttons");
        MenuLayouts.Shop shop = new MenuLayouts.Shop(
                s.getString("title", "Coin Shop"), rows(s, 3),
                icon(s.getConfigurationSection("filler"), "BLACK_STAINED_GLASS_PANE", " ", List.of()),
                button(sb, "balance", 26, "SUNFLOWER"),
                button(sb, "turn-in", 18, "CHEST"),
                button(sb, "previous-page", 21, "ARROW"),
                button(sb, "next-page", 23, "ARROW"),
                s.getStringList("cannot-afford-lore"),
                s.getStringList("limit-reached-lore"));

        ConfigurationSection p = required(c, "purchase-confirm");
        ConfigurationSection pb = p.getConfigurationSection("buttons");
        MenuLayouts.Confirm confirm = new MenuLayouts.Confirm(
                p.getString("title", "Confirm purchase"), rows(p, 3),
                icon(p.getConfigurationSection("filler"), "BLACK_STAINED_GLASS_PANE", " ", List.of()),
                p.getInt("preview-slot", 13),
                p.getStringList("preview-lore"),
                button(pb, "minus-ten", 9, "RED_STAINED_GLASS_PANE"),
                button(pb, "minus-one", 10, "RED_STAINED_GLASS_PANE"),
                button(pb, "plus-one", 16, "LIME_STAINED_GLASS_PANE"),
                button(pb, "plus-ten", 17, "LIME_STAINED_GLASS_PANE"),
                button(pb, "confirm", 22, "LIME_DYE"),
                button(pb, "cannot-afford", 22, "BARRIER"),
                button(pb, "processing", 22, "CLOCK"),
                button(pb, "cancel", 18, "BARRIER"),
                button(pb, "balance", 26, "SUNFLOWER"));
        return new MenuLayouts(turnIn, shop, confirm);
    }

    static IconSpec icon(ConfigurationSection s, String defaultMaterial, String defaultName, List<String> defaultLore) {
        if (s == null) {
            return new IconSpec(defaultMaterial, null, defaultName, defaultLore, 1, false, null);
        }
        String nexo = s.getString("nexo");
        String material = s.getString("material", nexo == null ? defaultMaterial : null);
        List<String> lore = s.isList("lore") ? s.getStringList("lore") : defaultLore;
        return new IconSpec(material, nexo, s.getString("name", defaultName), lore, s.getInt("amount", 1),
                s.getBoolean("glow", false), s.getString("item-model"));
    }

    static ButtonSpec button(ConfigurationSection buttons, String key, int defaultSlot, String defaultMaterial) {
        ConfigurationSection s = buttons == null ? null : buttons.getConfigurationSection(key);
        if (s == null) {
            return new ButtonSpec(defaultSlot, new IconSpec(defaultMaterial, null, key, List.of(), 1, false, null));
        }
        return new ButtonSpec(s.getInt("slot", defaultSlot), icon(s, defaultMaterial, key, List.of()));
    }

    private static ConfigurationSection required(FileConfiguration c, String path) {
        ConfigurationSection s = c.getConfigurationSection(path);
        return s == null ? c.createSection(path) : s;
    }

    private static int rows(ConfigurationSection s, int def) {
        return Math.max(1, Math.min(6, s.getInt("rows", def)));
    }

    static Set<Integer> parseSlots(List<String> definitions, int size, Logger logger) {
        Set<Integer> slots = new LinkedHashSet<>();
        for (String def : definitions) {
            if (def == null) {
                continue;
            }
            String d = def.trim();
            try {
                int dash = d.indexOf('-');
                if (dash > 0) {
                    int from = Integer.parseInt(d.substring(0, dash).trim());
                    int to = Integer.parseInt(d.substring(dash + 1).trim());
                    for (int i = Math.min(from, to); i <= Math.max(from, to); i++) {
                        if (i >= 0 && i < size) {
                            slots.add(i);
                        }
                    }
                } else {
                    int slot = Integer.parseInt(d);
                    if (slot >= 0 && slot < size) {
                        slots.add(slot);
                    }
                }
            } catch (NumberFormatException e) {
                logger.warning("menus.yml: invalid slot definition '" + def + "'.");
            }
        }
        return slots;
    }
}
