package com.faeries.cosmeticcoins.util;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class Text {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final Pattern LEGACY = Pattern.compile("[&§]([0-9a-fk-orA-FK-OR])");
    private static final Pattern LEGACY_HEX = Pattern.compile("[&§]#([0-9a-fA-F]{6})");
    private static final Map<Character, String> LEGACY_TAGS = Map.ofEntries(
            Map.entry('0', "<black>"), Map.entry('1', "<dark_blue>"), Map.entry('2', "<dark_green>"),
            Map.entry('3', "<dark_aqua>"), Map.entry('4', "<dark_red>"), Map.entry('5', "<dark_purple>"),
            Map.entry('6', "<gold>"), Map.entry('7', "<gray>"), Map.entry('8', "<dark_gray>"),
            Map.entry('9', "<blue>"), Map.entry('a', "<green>"), Map.entry('b', "<aqua>"),
            Map.entry('c', "<red>"), Map.entry('d', "<light_purple>"), Map.entry('e', "<yellow>"),
            Map.entry('f', "<white>"), Map.entry('k', "<obfuscated>"), Map.entry('l', "<bold>"),
            Map.entry('m', "<strikethrough>"), Map.entry('n', "<underlined>"), Map.entry('o', "<italic>"),
            Map.entry('r', "<reset>"));

    private Text() {
    }

    public static Component parse(String input, Placeholders placeholders) {
        if (input == null || input.isEmpty()) {
            return Component.empty();
        }
        String template = legacyToMini(input);
        if (placeholders == null || placeholders.isEmpty()) {
            return MINI.deserialize(template);
        }
        List<TagResolver> resolvers = new ArrayList<>(placeholders.size());
        for (Map.Entry<String, Object> entry : placeholders.entries()) {
            String key = entry.getKey();
            template = template.replace("{" + key + "}", "<" + key + ">");
            Object value = entry.getValue();
            if (value instanceof Component component) {
                resolvers.add(Placeholder.component(key, component));
            } else if (value instanceof List<?> list) {
                // lists only get split per line in lore, inline they're joined
                StringBuilder joined = new StringBuilder();
                for (Object element : list) {
                    if (joined.length() > 0) {
                        joined.append(", ");
                    }
                    joined.append(element instanceof Component c ? plain(c) : String.valueOf(element));
                }
                resolvers.add(Placeholder.unparsed(key, joined.toString()));
            } else {
                resolvers.add(Placeholder.unparsed(key, String.valueOf(value)));
            }
        }
        return MINI.deserialize(template, TagResolver.resolver(resolvers));
    }

    public static Component parse(String input) {
        return parse(input, null);
    }

    public static Component item(String input, Placeholders placeholders) {
        return Component.empty().decoration(TextDecoration.ITALIC, false).append(parse(input, placeholders));
    }

    public static List<Component> lore(List<String> lines, Placeholders placeholders) {
        List<Component> out = new ArrayList<>(lines == null ? 0 : lines.size());
        if (lines == null) {
            return out;
        }
        for (String line : lines) {
            out.add(item(line, placeholders));
        }
        return out;
    }

    public static String plain(Component component) {
        return PLAIN.serialize(component);
    }

    public static String legacyToMini(String input) {
        if (input.indexOf('&') < 0 && input.indexOf('§') < 0) {
            return input;
        }
        Matcher hex = LEGACY_HEX.matcher(input);
        StringBuilder sb = new StringBuilder();
        while (hex.find()) {
            hex.appendReplacement(sb, Matcher.quoteReplacement("<#" + hex.group(1) + ">"));
        }
        hex.appendTail(sb);
        Matcher m = LEGACY.matcher(sb.toString());
        StringBuilder out = new StringBuilder();
        while (m.find()) {
            String tag = LEGACY_TAGS.get(Character.toLowerCase(m.group(1).charAt(0)));
            m.appendReplacement(out, Matcher.quoteReplacement(tag == null ? m.group() : tag));
        }
        m.appendTail(out);
        return out.toString();
    }
}
