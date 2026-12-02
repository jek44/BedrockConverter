package dev.bedrockconverter.core;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Properties;
import java.util.Set;

/**
 * Pure-Java conversion pipeline: items + Java pack in, Geyser mappings + Bedrock pack out.
 * No Bukkit types in here so it can be unit-tested and reused by a Geyser extension later.
 */
public final class Converter {
    private Converter() {
    }

    public record Options(String packName, String namespace, boolean force) {
    }

    public record Result(String source, boolean skipped, int total, int converted, int threeD, int missing,
                         int build, List<String> warnings, Path mappings, Path mcpack) {
    }

    public static Result run(String source, List<ItemRef> items, Path javaPack, Path outDir, Options opt)
            throws IOException {
        Files.createDirectories(outDir);
        Path mappings = outDir.resolve("bedrockconverter_" + source + ".json");
        Path mcpack = outDir.resolve("bedrockconverter_" + source + ".mcpack");
        Path stateFile = outDir.resolve(source + ".state");

        // Idea borrowed from Scaffolding's ConversionCache / PackFingerprint: skip work when nothing changed.
        String hash = fingerprint(javaPack, items, opt);
        Properties state = loadState(stateFile);
        int build = Integer.parseInt(state.getProperty("build", "0"));
        if (!opt.force() && hash.equals(state.getProperty("hash"))
                && Files.exists(mappings) && Files.exists(mcpack)) {
            return new Result(source, true, items.size(), 0, 0, 0, build, List.of(), mappings, mcpack);
        }
        build++;

        List<String> warnings = new ArrayList<>();
        Map<String, byte[]> icons = new LinkedHashMap<>();
        List<GeyserMappingWriter.Entry> entries = new ArrayList<>();
        Set<String> usedIds = new HashSet<>();
        Set<String> usedIcons = new HashSet<>();
        Map<String, String> iconByTexture = new HashMap<>();
        int threeD = 0, missing = 0;

        try (JavaPackIndex index = new JavaPackIndex(javaPack)) {
            for (ItemRef ref : items) {
                Optional<ResolvedModel> resolved = index.resolve(ref);
                if (resolved.isEmpty() || resolved.get().texture() == null) {
                    missing++;
                    warnings.add(ref.id() + ": no model/texture found in the Java pack, skipped");
                    continue;
                }
                ResolvedModel model = resolved.get();
                if (model.threeD()) {
                    threeD++;
                    warnings.add(ref.id() + ": 3D model, converted to a flat icon only");
                }
                String base = sanitize(source + "_" + ref.id());
                String icon = iconByTexture.get(model.texture());
                if (icon == null) {
                    icon = unique(base, usedIcons);
                    icons.put(icon, BedrockPackWriter.normalizeIcon(index.read(model.texture())));
                    iconByTexture.put(model.texture(), icon);
                }
                String bedrockId = opt.namespace() + ":" + unique(base, usedIds);
                entries.add(new GeyserMappingWriter.Entry(ref, bedrockId, icon));
            }
        }

        Files.writeString(mappings, GeyserMappingWriter.build(entries), StandardCharsets.UTF_8);
        BedrockPackWriter.write(mcpack, opt.packName() + " (" + source + ")", source, build, icons);

        state.setProperty("hash", hash);
        state.setProperty("build", Integer.toString(build));
        try (OutputStream out = Files.newOutputStream(stateFile)) {
            state.store(out, "BedrockConverter state");
        }
        return new Result(source, false, items.size(), entries.size(), threeD, missing, build,
                warnings, mappings, mcpack);
    }

    // ------------------------------------------------------------------ helpers

    static String sanitize(String s) {
        String r = s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_.-]", "_");
        return r.length() > 60 ? r.substring(0, 60) : r;
    }

    private static String unique(String base, Set<String> used) {
        String candidate = base;
        for (int n = 2; !used.add(candidate); n++) candidate = base + "_" + n;
        return candidate;
    }

    private static String fingerprint(Path pack, List<ItemRef> items, Options opt) throws IOException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            try (InputStream in = Files.newInputStream(pack)) {
                byte[] buf = new byte[65536];
                for (int n; (n = in.read(buf)) > 0; ) md.update(buf, 0, n);
            }
            items.stream().sorted(Comparator.comparing(ItemRef::id))
                    .forEach(i -> md.update(i.toString().getBytes(StandardCharsets.UTF_8)));
            md.update((opt.namespace() + "|" + opt.packName()).getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder();
            for (byte b : md.digest()) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Properties loadState(Path file) {
        Properties p = new Properties();
        if (Files.exists(file)) {
            try (InputStream in = Files.newInputStream(file)) {
                p.load(in);
            } catch (IOException ignored) {
                // corrupt state just means we rebuild
            }
        }
        return p;
    }
}
