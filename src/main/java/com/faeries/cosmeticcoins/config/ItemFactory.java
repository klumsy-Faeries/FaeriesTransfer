package com.faeries.cosmeticcoins.config;

import com.faeries.cosmeticcoins.model.IconSpec;
import com.faeries.cosmeticcoins.model.RewardItem;
import com.faeries.cosmeticcoins.nexo.NexoHook;
import com.faeries.cosmeticcoins.util.Placeholders;
import com.faeries.cosmeticcoins.util.Text;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.logging.Logger;

public final class ItemFactory {

    private final NexoHook nexo;
    private final Logger logger;

    public ItemFactory(NexoHook nexo, Logger logger) {
        this.nexo = nexo;
        this.logger = logger;
    }

    public ItemStack build(IconSpec spec, Placeholders placeholders) {
        ItemStack stack = base(spec);
        stack.setAmount(spec.amount());
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return stack;
        }
        if (spec.name() != null && !spec.name().isEmpty()) {
            meta.displayName(Text.item(spec.name(), placeholders));
        }
        if (!spec.lore().isEmpty()) {
            meta.lore(expandLore(spec.lore(), placeholders));
        }
        if (spec.glow()) {
            meta.setEnchantmentGlintOverride(Boolean.TRUE);
        }
        if (spec.itemModel() != null && !spec.itemModel().isBlank()) {
            NamespacedKey key = NamespacedKey.fromString(spec.itemModel());
            if (key != null) {
                meta.setItemModel(key);
            }
        }
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS, ItemFlag.HIDE_UNBREAKABLE);
        stack.setItemMeta(meta);
        return stack;
    }

    public ItemStack withExtraLore(ItemStack original, List<String> lines, Placeholders placeholders) {
        ItemStack copy = original.clone();
        if (lines == null || lines.isEmpty()) {
            return copy;
        }
        ItemMeta meta = copy.getItemMeta();
        if (meta == null) {
            return copy;
        }
        List<Component> lore = new ArrayList<>();
        List<Component> existing = meta.lore();
        if (existing != null) {
            lore.addAll(existing);
        }
        lore.addAll(expandLore(lines, placeholders));
        meta.lore(lore);
        copy.setItemMeta(meta);
        return copy;
    }

    public List<ItemStack> rewardStacks(RewardItem reward, int quantity) {
        List<ItemStack> out = new ArrayList<>();
        ItemStack base;
        if (reward.isNexo()) {
            Optional<ItemStack> created = nexo.create(reward.nexoId());
            if (created.isEmpty()) {
                logger.warning("Reward refers to unknown Nexo item '" + reward.nexoId() + "'.");
                return out;
            }
            base = created.get();
        } else {
            Material material = Material.matchMaterial(reward.material());
            if (material == null || !material.isItem()) {
                logger.warning("Reward refers to unknown material '" + reward.material() + "'.");
                return out;
            }
            base = ItemStack.of(material);
        }
        long remaining = (long) reward.amount() * quantity;
        int max = Math.max(1, base.getMaxStackSize());
        while (remaining > 0) {
            int size = (int) Math.min(max, remaining);
            ItemStack stack = base.clone();
            stack.setAmount(size);
            out.add(stack);
            remaining -= size;
        }
        return out;
    }

    private ItemStack base(IconSpec spec) {
        if (spec.nexoId() != null && !spec.nexoId().isBlank()) {
            Optional<ItemStack> created = nexo.create(spec.nexoId());
            if (created.isPresent()) {
                return created.get();
            }
            logger.warning("Icon refers to unknown Nexo item '" + spec.nexoId() + "', showing a barrier instead.");
            return ItemStack.of(Material.BARRIER);
        }
        Material material = spec.material() == null ? null : Material.matchMaterial(spec.material());
        if (material == null || !material.isItem() || material.isAir()) {
            if (spec.material() != null && !spec.material().isBlank()) {
                logger.warning("Unknown icon material '" + spec.material() + "', using STONE.");
            }
            material = Material.STONE;
        }
        return ItemStack.of(material);
    }

    // a line that's only a list placeholder like {items} becomes one lore row per entry
    static List<Component> expandLore(List<String> lines, Placeholders placeholders) {
        List<Component> out = new ArrayList<>();
        for (String line : lines) {
            String trimmed = line == null ? "" : line.trim();
            if (placeholders != null && trimmed.length() > 2 && trimmed.startsWith("{") && trimmed.endsWith("}")) {
                Object value = lookup(placeholders, trimmed.substring(1, trimmed.length() - 1));
                if (value instanceof List<?> list) {
                    for (Object element : list) {
                        if (element instanceof Component component) {
                            out.add(Component.empty().decoration(net.kyori.adventure.text.format.TextDecoration.ITALIC, false).append(component));
                        } else {
                            out.add(Text.item(String.valueOf(element), placeholders));
                        }
                    }
                    continue;
                }
            }
            out.add(Text.item(line, placeholders));
        }
        return out;
    }

    private static Object lookup(Placeholders placeholders, String key) {
        for (Map.Entry<String, Object> entry : placeholders.entries()) {
            if (entry.getKey().equals(key)) {
                return entry.getValue();
            }
        }
        return null;
    }
}
