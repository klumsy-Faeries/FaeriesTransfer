package com.faeries.cosmeticcoins.model;

import com.faeries.cosmeticcoins.util.Glob;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

// order: material filter, blocked, exact id, first matching group, default
public final class ValueRules {

    public record Group(String name, long value, List<Glob> idPatterns, List<Glob> filePatterns) {
        public Group {
            idPatterns = List.copyOf(idPatterns);
            filePatterns = List.copyOf(filePatterns);
        }
    }

    // empty allow-list means everything, block-list always wins
    public record Materials(Set<String> allowed, Set<String> blocked) {
        public static final Materials ANY = new Materials(Set.of(), Set.of());

        public Materials {
            allowed = normalize(allowed);
            blocked = normalize(blocked);
        }

        private static Set<String> normalize(Set<String> names) {
            Set<String> out = new HashSet<>();
            for (String name : names) {
                String clean = normalizeName(name);
                if (!clean.isEmpty()) {
                    out.add(clean);
                }
            }
            return Collections.unmodifiableSet(out);
        }

        public static String normalizeName(String name) {
            if (name == null) {
                return "";
            }
            String clean = name.trim().toUpperCase(Locale.ROOT);
            if (clean.startsWith("MINECRAFT:")) {
                clean = clean.substring("MINECRAFT:".length());
            }
            return clean.replace(' ', '_').replace('-', '_');
        }

        public boolean permits(String material) {
            if (material == null) {
                return allowed.isEmpty();
            }
            String clean = normalizeName(material);
            if (blocked.contains(clean)) {
                return false;
            }
            return allowed.isEmpty() || allowed.contains(clean);
        }

        public boolean restricts() {
            return !allowed.isEmpty() || !blocked.isEmpty();
        }
    }

    private final long defaultValue;
    private final Map<String, Long> exact;
    private final List<Group> groups;
    private final List<Glob> blocked;
    private final List<Glob> blockedFiles;
    private final Materials materials;

    public ValueRules(long defaultValue, Map<String, Long> exact, List<Group> groups, List<String> blocked) {
        this(defaultValue, exact, groups, blocked, List.of(), Materials.ANY);
    }

    public ValueRules(long defaultValue, Map<String, Long> exact, List<Group> groups, List<String> blocked,
                      List<String> blockedFiles) {
        this(defaultValue, exact, groups, blocked, blockedFiles, Materials.ANY);
    }

    public ValueRules(long defaultValue, Map<String, Long> exact, List<Group> groups, List<String> blocked,
                      List<String> blockedFiles, Materials materials) {
        this.defaultValue = defaultValue;
        Map<String, Long> lowered = new java.util.HashMap<>();
        exact.forEach((k, v) -> lowered.put(k.toLowerCase(Locale.ROOT), v));
        this.exact = Collections.unmodifiableMap(lowered);
        this.groups = List.copyOf(groups);
        this.blocked = compile(blocked);
        this.blockedFiles = compile(blockedFiles);
        this.materials = materials == null ? Materials.ANY : materials;
    }

    private static List<Glob> compile(List<String> patterns) {
        List<Glob> globs = new ArrayList<>();
        for (String pattern : patterns) {
            if (pattern != null && !pattern.isBlank()) {
                globs.add(Glob.compile(pattern.replace('\\', '/')));
            }
        }
        return Collections.unmodifiableList(globs);
    }

    public static ValueRules empty() {
        return new ValueRules(-1, Map.of(), List.of(), List.of());
    }

    public Eligibility evaluate(String nexoId, String fileKey) {
        return evaluate(nexoId, fileKey, null);
    }

    // fileKey / material can be null
    public Eligibility evaluate(String nexoId, String fileKey, String material) {
        Objects.requireNonNull(nexoId, "nexoId");
        if (!materials.permits(material)) {
            return Eligibility.wrongMaterial(material == null ? "unknown" : Materials.normalizeName(material));
        }
        if (Glob.anyMatch(blocked, nexoId)) {
            return new Eligibility(Eligibility.Status.BLOCKED, 0, "blocked");
        }
        if (fileKey != null && Glob.anyMatch(blockedFiles, fileKey)) {
            return new Eligibility(Eligibility.Status.BLOCKED, 0, "blocked-file:" + fileKey);
        }
        Long exactValue = exact.get(nexoId.toLowerCase(Locale.ROOT));
        if (exactValue != null) {
            return exactValue >= 0 ? Eligibility.eligible(exactValue, "item") : Eligibility.NO_VALUE;
        }
        for (Group group : groups) {
            if (Glob.anyMatch(group.idPatterns(), nexoId) || (fileKey != null && Glob.anyMatch(group.filePatterns(), fileKey))) {
                return group.value() >= 0 ? Eligibility.eligible(group.value(), "group:" + group.name()) : Eligibility.NO_VALUE;
            }
        }
        if (defaultValue >= 0) {
            return Eligibility.eligible(defaultValue, "default");
        }
        return Eligibility.NO_VALUE;
    }

    public long defaultValue() {
        return defaultValue;
    }

    public Materials materials() {
        return materials;
    }

    public int exactCount() {
        return exact.size();
    }

    public int groupCount() {
        return groups.size();
    }

    public int blockedCount() {
        return blocked.size();
    }

    public int blockedFileCount() {
        return blockedFiles.size();
    }
}
