package com.boxsmp.plugin.text;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;

import java.util.ArrayList;
import java.util.List;

public final class Text {

    private static final LegacyComponentSerializer LEGACY = LegacyComponentSerializer.legacyAmpersand();

    private Text() {
    }

    public static Component of(String legacy) {
        return LEGACY.deserialize(legacy == null ? "" : legacy)
                .decoration(TextDecoration.ITALIC, false);
    }

    public static List<Component> ofList(List<String> legacyLines) {
        List<Component> out = new ArrayList<>(legacyLines.size());
        for (String line : legacyLines) {
            out.add(of(line));
        }
        return out;
    }

    public static String plain(String legacy) {
        return LEGACY.deserialize(legacy == null ? "" : legacy).toString();
    }
}
