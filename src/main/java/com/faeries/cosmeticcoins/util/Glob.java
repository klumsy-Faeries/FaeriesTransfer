package com.faeries.cosmeticcoins.util;

import java.util.List;
import java.util.regex.Pattern;

public final class Glob {

    private final String source;
    private final Pattern pattern;
    private final boolean literal;

    private Glob(String source) {
        this.source = source;
        this.literal = source.indexOf('*') < 0 && source.indexOf('?') < 0;
        this.pattern = literal ? null : Pattern.compile(toRegex(source), Pattern.CASE_INSENSITIVE);
    }

    public static Glob compile(String glob) {
        return new Glob(glob == null ? "" : glob.trim());
    }

    public static boolean anyMatch(List<Glob> globs, String value) {
        if (value == null) {
            return false;
        }
        for (Glob glob : globs) {
            if (glob.matches(value)) {
                return true;
            }
        }
        return false;
    }

    public boolean matches(String value) {
        if (value == null) {
            return false;
        }
        if (literal) {
            return source.equalsIgnoreCase(value);
        }
        return pattern.matcher(value).matches();
    }

    public String source() {
        return source;
    }

    private static String toRegex(String glob) {
        StringBuilder sb = new StringBuilder("^");
        for (char c : glob.toCharArray()) {
            switch (c) {
                case '*' -> sb.append(".*");
                case '?' -> sb.append('.');
                default -> sb.append(Pattern.quote(String.valueOf(c)));
            }
        }
        return sb.append('$').toString();
    }

    @Override
    public String toString() {
        return source;
    }
}
