package com.faeries.cosmeticcoins.nexo;

import org.bukkit.inventory.ItemStack;

import java.util.Optional;
import java.util.Set;

public interface NexoHook {

    Optional<String> idOf(ItemStack item);

    boolean exists(String id);

    Optional<ItemStack> create(String id);

    Set<String> ids();

    Optional<String> fileOf(String id);
}
