package com.faeries.cosmeticcoins.config;

import com.faeries.cosmeticcoins.model.ShopEntry;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class ShopCatalog {

    private final Map<String, ShopEntry> entries;
    private final int pages;

    public ShopCatalog(Map<String, ShopEntry> entries) {
        this.entries = Collections.unmodifiableMap(new LinkedHashMap<>(entries));
        int max = 1;
        for (ShopEntry entry : entries.values()) {
            max = Math.max(max, entry.page());
        }
        this.pages = max;
    }

    public ShopEntry get(String id) {
        return id == null ? null : entries.get(id);
    }

    public Collection<ShopEntry> all() {
        return entries.values();
    }

    public List<ShopEntry> page(int page) {
        List<ShopEntry> out = new ArrayList<>();
        for (ShopEntry entry : entries.values()) {
            if (entry.page() == page) {
                out.add(entry);
            }
        }
        return out;
    }

    public int pages() {
        return pages;
    }

    public int size() {
        return entries.size();
    }
}
