package dev.bedrockconverter.core;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Read-only view over a Java resource pack zip (the pack.zip that Nexo / Oraxen / ItemsAdder generate).
 * Finds the model of an item and walks it down to a texture usable as a Bedrock icon.
 *
 * Handles both pack styles:
 *  - legacy : assets/minecraft/models/item/&lt;material&gt;.json "overrides" with a custom_model_data predicate
 *  - 1.21.4+: assets/&lt;ns&gt;/items/&lt;name&gt;.json item definitions (item_model component) and
 *             range_dispatch on custom_model_data inside assets/minecraft/items/&lt;material&gt;.json
 */
public final class JavaPackIndex implements AutoCloseable {
    private final ZipFile zip;
    private final Set<String> names = new HashSet<>();

    public JavaPackIndex(Path file) throws IOException {
        this.zip = new ZipFile(file.toFile());
        zip.stream().forEach(e -> names.add(e.getName()));
    }

    public byte[] read(String entry) throws IOException {
        ZipEntry e = zip.getEntry(entry);
        if (e == null) return null;
        try (InputStream in = zip.getInputStream(e)) {
            return in.readAllBytes();
        }
    }

    @Override
    public void close() throws IOException {
        zip.close();
    }

    // ------------------------------------------------------------------ public API

    public Optional<ResolvedModel> resolve(ItemRef ref) {
        String defaultKey = "minecraft:" + ref.material().toLowerCase(Locale.ROOT);
        String modelKey = null;

        if (ref.itemModel() != null && !ref.itemModel().equals(defaultKey)) {
            modelKey = modelFromItemDefinition(ref.itemModel());
        }
        if (modelKey == null && ref.customModelData() != null) {
            modelKey = modelFromMaterialByCmd(ref.material().toLowerCase(Locale.ROOT), ref.customModelData());
        }
        if (modelKey == null) return Optional.empty();
        return Optional.of(flatten(modelKey));
    }

    // ------------------------------------------------------------------ model lookup

    private String modelFromItemDefinition(String itemModel) {
        String[] k = split(itemModel);
        Map<String, Object> def = json("assets/" + k[0] + "/items/" + k[1] + ".json");
        if (def != null) {
            String m = findModel(def.get("model"));
            if (m != null) return m;
        }
        // some packs name the model exactly like the item_model key
        if (names.contains("assets/" + k[0] + "/models/" + k[1] + ".json")) return itemModel;
        return null;
    }

    private String modelFromMaterialByCmd(String material, int cmd) {
        // 1.21.4+ style
        Map<String, Object> def = json("assets/minecraft/items/" + material + ".json");
        if (def != null) {
            Map<String, Object> dispatch = findCmdDispatch(def.get("model"));
            if (dispatch != null && dispatch.get("entries") instanceof List<?> entries) {
                Map<?, ?> best = null;
                double bestThreshold = -Double.MAX_VALUE;
                for (Object o : entries) {
                    if (!(o instanceof Map<?, ?> e)) continue;
                    double t = e.get("threshold") instanceof Number n ? n.doubleValue() : 0;
                    if (t <= cmd && t >= bestThreshold) {
                        best = e;
                        bestThreshold = t;
                    }
                }
                if (best != null) {
                    String m = findModel(best.get("model"));
                    if (m != null) return m;
                }
            }
        }
        // legacy overrides
        Map<String, Object> legacy = json("assets/minecraft/models/item/" + material + ".json");
        if (legacy != null && legacy.get("overrides") instanceof List<?> overrides) {
            for (Object o : overrides) {
                if (!(o instanceof Map<?, ?> ov)) continue;
                if (ov.get("predicate") instanceof Map<?, ?> p
                        && p.get("custom_model_data") instanceof Number n
                        && n.intValue() == cmd
                        && ov.get("model") instanceof String model) {
                    return model;
                }
            }
        }
        return null;
    }

    /** Walks an item-definition tree and returns the first plain "minecraft:model" reference. */
    private static String findModel(Object node) {
        if (node instanceof List<?> list) {
            for (Object o : list) {
                String m = findModel(o);
                if (m != null) return m;
            }
            return null;
        }
        if (!(node instanceof Map<?, ?> m)) return null;
        Object type = m.get("type");
        if (m.get("model") instanceof String s && (type == null || String.valueOf(type).endsWith("model"))) {
            return s;
        }
        for (String key : List.of("model", "fallback", "on_false", "on_true", "entries", "cases")) {
            String r = findModel(m.get(key));
            if (r != null) return r;
        }
        return null;
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> findCmdDispatch(Object node) {
        if (node instanceof List<?> list) {
            for (Object o : list) {
                Map<String, Object> r = findCmdDispatch(o);
                if (r != null) return r;
            }
            return null;
        }
        if (!(node instanceof Map<?, ?> m)) return null;
        if (String.valueOf(m.get("type")).endsWith("range_dispatch")
                && String.valueOf(m.get("property")).endsWith("custom_model_data")) {
            return (Map<String, Object>) m;
        }
        for (String key : List.of("fallback", "on_false", "on_true", "entries", "cases", "model")) {
            Map<String, Object> r = findCmdDispatch(m.get(key));
            if (r != null) return r;
        }
        return null;
    }

    // ------------------------------------------------------------------ model flattening

    private ResolvedModel flatten(String modelKey) {
        Map<String, String> textures = new LinkedHashMap<>();
        boolean elements = false;
        String cur = modelKey;
        for (int guard = 0; cur != null && guard < 16; guard++) {
            if (cur.startsWith("builtin/") || cur.startsWith("minecraft:builtin/")) break;
            String[] k = split(cur);
            Map<String, Object> m = json("assets/" + k[0] + "/models/" + k[1] + ".json");
            if (m == null) break; // vanilla parent (item/generated, item/handheld ...) is not inside the pack
            if (m.get("elements") instanceof List<?> l && !l.isEmpty()) elements = true;
            if (m.get("textures") instanceof Map<?, ?> t) {
                t.forEach((a, b) -> textures.putIfAbsent(String.valueOf(a), String.valueOf(b)));
            }
            cur = m.get("parent") instanceof String p ? p : null;
        }

        String ref = textures.get("layer0");
        if (ref == null) {
            for (String v : textures.values()) {
                if (!v.startsWith("#")) {
                    ref = v;
                    break;
                }
            }
        }
        for (int hop = 0; ref != null && ref.startsWith("#") && hop < 8; hop++) {
            ref = textures.get(ref.substring(1));
        }
        String entry = null;
        if (ref != null && !ref.startsWith("#")) {
            String[] k = split(ref);
            String candidate = "assets/" + k[0] + "/textures/" + k[1] + ".png";
            if (names.contains(candidate)) entry = candidate;
        }
        return new ResolvedModel(modelKey, entry, elements);
    }

    // ------------------------------------------------------------------ helpers

    private static String[] split(String key) {
        int i = key.indexOf(':');
        return i < 0 ? new String[]{"minecraft", key} : new String[]{key.substring(0, i), key.substring(i + 1)};
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> json(String entry) {
        if (!names.contains(entry)) return null;
        try {
            byte[] b = read(entry);
            if (b == null) return null;
            Object o = Json.parse(new String(b, StandardCharsets.UTF_8));
            return o instanceof Map ? (Map<String, Object>) o : null;
        } catch (Exception e) {
            return null; // malformed json inside a pack must never abort the whole conversion
        }
    }
}
