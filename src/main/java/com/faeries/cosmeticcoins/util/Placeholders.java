package com.faeries.cosmeticcoins.util;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class Placeholders {

    private final Map<String, Object> values = new LinkedHashMap<>();

    public static Placeholders of() {
        return new Placeholders();
    }

    public static Placeholders of(String key, Object value) {
        return new Placeholders().add(key, value);
    }

    public Placeholders add(String key, Object value) {
        values.put(key, value == null ? "" : value);
        return this;
    }

    public Placeholders addAll(Placeholders other) {
        if (other != null) {
            values.putAll(other.values);
        }
        return this;
    }

    public boolean isEmpty() {
        return values.isEmpty();
    }

    public int size() {
        return values.size();
    }

    public Set<Map.Entry<String, Object>> entries() {
        return values.entrySet();
    }
}
