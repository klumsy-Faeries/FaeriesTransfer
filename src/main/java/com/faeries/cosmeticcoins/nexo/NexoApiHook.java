package com.faeries.cosmeticcoins.nexo;

import com.nexomc.nexo.api.NexoItems;
import com.nexomc.nexo.api.events.NexoItemsLoadedEvent;
import com.nexomc.nexo.items.ItemBuilder;
import org.bukkit.NamespacedKey;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.io.File;
import java.util.Collections;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;

// falls back to the nexo:id PDC key if the api acts up
public final class NexoApiHook implements NexoHook, Listener {

    private static final NamespacedKey ID_KEY = new NamespacedKey("nexo", "id");

    private final Logger logger;
    private volatile boolean apiBroken;
    private volatile Map<String, String> fileIndex = Collections.emptyMap();

    public NexoApiHook(Logger logger) {
        this.logger = logger;
        rebuildFileIndex();
    }

    @EventHandler
    public void onNexoItemsLoaded(NexoItemsLoadedEvent event) {
        rebuildFileIndex();
    }

    @Override
    public Optional<String> idOf(ItemStack item) {
        if (item == null || item.isEmpty()) {
            return Optional.empty();
        }
        if (!apiBroken) {
            try {
                return Optional.ofNullable(NexoItems.idFromItem(item));
            } catch (LinkageError | RuntimeException e) {
                apiBroken = true;
                logger.warning("Nexo API call failed (" + e + "); falling back to reading the nexo:id item tag.");
            }
        }
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(meta.getPersistentDataContainer().get(ID_KEY, PersistentDataType.STRING));
    }

    @Override
    public boolean exists(String id) {
        if (id == null) {
            return false;
        }
        try {
            return NexoItems.exists(id);
        } catch (LinkageError | RuntimeException e) {
            return false;
        }
    }

    @Override
    public Optional<ItemStack> create(String id) {
        if (id == null) {
            return Optional.empty();
        }
        try {
            ItemBuilder builder = NexoItems.itemFromId(id);
            if (builder == null) {
                return Optional.empty();
            }
            ItemStack stack = builder.build();
            return stack == null || stack.isEmpty() ? Optional.empty() : Optional.of(stack);
        } catch (LinkageError | RuntimeException e) {
            logger.warning("Could not build Nexo item '" + id + "': " + e);
            return Optional.empty();
        }
    }

    @Override
    public Set<String> ids() {
        try {
            Set<String> names = NexoItems.itemNames();
            return names == null ? Collections.emptySet() : names;
        } catch (LinkageError | RuntimeException e) {
            return Collections.emptySet();
        }
    }

    @Override
    public Optional<String> fileOf(String id) {
        if (id == null) {
            return Optional.empty();
        }
        Map<String, String> index = fileIndex;
        if (index.isEmpty()) {
            rebuildFileIndex();
            index = fileIndex;
        }
        return Optional.ofNullable(index.get(id.toLowerCase(Locale.ROOT)));
    }

    private void rebuildFileIndex() {
        try {
            Map<File, Map<String, ItemBuilder>> map = NexoItems.itemMap();
            if (map == null || map.isEmpty()) {
                return;
            }
            Map<String, String> index = new HashMap<>();
            for (Map.Entry<File, Map<String, ItemBuilder>> entry : map.entrySet()) {
                String fileKey = fileKey(entry.getKey());
                for (String itemId : entry.getValue().keySet()) {
                    index.put(itemId.toLowerCase(Locale.ROOT), fileKey);
                }
            }
            fileIndex = index;
        } catch (LinkageError | RuntimeException e) {
            logger.fine("Nexo file index unavailable: " + e);
        }
    }

    // plugins/Nexo/items/hats/summer.yml -> hats/summer
    static String fileKey(File file) {
        String path = file.getPath().replace('\\', '/');
        int idx = path.lastIndexOf("/items/");
        if (idx >= 0) {
            path = path.substring(idx + "/items/".length());
        } else {
            path = file.getName();
        }
        if (path.toLowerCase(Locale.ROOT).endsWith(".yml")) {
            path = path.substring(0, path.length() - 4);
        }
        return path.toLowerCase(Locale.ROOT);
    }
}
