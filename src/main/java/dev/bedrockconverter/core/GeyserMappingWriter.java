package dev.bedrockconverter.core;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** Builds a Geyser "custom item mappings" file (format_version 2). */
public final class GeyserMappingWriter {
    private GeyserMappingWriter() {
    }

    public record Entry(ItemRef ref, String bedrockId, String icon) {
    }

    public static String build(List<Entry> entries) {
        Map<String, List<Object>> byMaterial = new TreeMap<>();

        for (Entry e : entries) {
            ItemRef r = e.ref();
            String material = "minecraft:" + r.material().toLowerCase(Locale.ROOT);
            boolean viaItemModel = r.itemModel() != null && !r.itemModel().equals(material);

            Map<String, Object> def = new LinkedHashMap<>();
            def.put("type", "definition");
            def.put("model", viaItemModel ? r.itemModel() : material);
            def.put("bedrock_identifier", e.bedrockId());
            def.put("display_name", cleanName(r.displayName(), r.id()));

            Map<String, Object> options = new LinkedHashMap<>();
            options.put("icon", e.icon());
            options.put("allow_offhand", true);
            def.put("bedrock_options", options);

            if (!viaItemModel && r.customModelData() != null) {
                Map<String, Object> predicate = new LinkedHashMap<>();
                predicate.put("type", "range_dispatch");
                predicate.put("property", "custom_model_data");
                predicate.put("index", 0);
                predicate.put("threshold", r.customModelData());
                def.put("predicate", predicate);
            }
            byMaterial.computeIfAbsent(material, k -> new ArrayList<>()).add(def);
        }

        Map<String, Object> root = new LinkedHashMap<>();
        root.put("format_version", 2);
        root.put("items", new LinkedHashMap<String, Object>(byMaterial));
        return Json.write(root);
    }

    /** Strips MiniMessage tags and legacy / hex colour codes so Bedrock shows a clean name. */
    static String cleanName(String name, String fallback) {
        if (name == null) return fallback;
        String s = name.replaceAll("&#[0-9a-fA-F]{6}", "")
                .replaceAll("<[^>]*>", "")
                .replaceAll("[\u00A7&][0-9a-fk-orA-FK-OR]", "")
                .replaceAll("\\s+", " ")
                .trim();
        return s.isEmpty() ? fallback : s;
    }
}
