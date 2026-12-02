package dev.bedrockconverter.core;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/** Plain main() test (no JUnit needed): builds a fake Java pack and runs the converter on it. */
public final class SelfTest {
    static void check(boolean ok, String what) {
        System.out.println((ok ? "PASS  " : "FAIL  ") + what);
        if (!ok) System.exit(1);
    }

    static byte[] png(int w, int h) throws Exception {
        BufferedImage img = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        ImageIO.write(img, "png", b);
        return b.toByteArray();
    }

    public static void main(String[] args) throws Exception {
        Path tmp = Files.createTempDirectory("bconvert");
        Path pack = tmp.resolve("pack.zip");
        try (OutputStream o = Files.newOutputStream(pack); ZipOutputStream z = new ZipOutputStream(o)) {
            // legacy: paper CMD 1001 -> ruby (flat)
            add(z, "assets/minecraft/models/item/paper.json", """
                {"parent":"item/generated","textures":{"layer0":"item/paper"},
                 "overrides":[{"predicate":{"custom_model_data":1001},"model":"default/ruby"}]}""");
            add(z, "assets/minecraft/models/default/ruby.json",
                    "{\"parent\":\"item/generated\",\"textures\":{\"layer0\":\"default/ruby\"}}");
            add(z, "assets/minecraft/textures/default/ruby.png", png(16, 16));
            // 1.21.4 item_model -> animated strip (64 tall) -> cropped to 16x16
            add(z, "assets/nexo/items/gem.json",
                    "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"nexo:item/gem\"}}");
            add(z, "assets/nexo/models/item/gem.json",
                    "{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"nexo:item/gem\"}}");
            add(z, "assets/nexo/textures/item/gem.png", png(16, 64));
            // 1.21.4 range_dispatch on custom_model_data for stick
            add(z, "assets/minecraft/items/stick.json", """
                {"model":{"type":"minecraft:range_dispatch","property":"minecraft:custom_model_data",
                  "fallback":{"type":"minecraft:model","model":"minecraft:item/stick"},
                  "entries":[{"threshold":5,"model":{"type":"minecraft:model","model":"ns:item/wand"}}]}}""");
            add(z, "assets/ns/models/item/wand.json",
                    "{\"parent\":\"minecraft:item/handheld\",\"textures\":{\"layer0\":\"ns:item/wand\"}}");
            add(z, "assets/ns/textures/item/wand.png", png(16, 16));
            // 3D model
            add(z, "assets/nexo/items/chair.json",
                    "{\"model\":{\"type\":\"minecraft:model\",\"model\":\"nexo:furniture/chair\"}}");
            add(z, "assets/nexo/models/furniture/chair.json",
                    "{\"textures\":{\"0\":\"nexo:furniture/chair\"},\"elements\":[{\"from\":[0,0,0],\"to\":[16,16,16]}]}");
            add(z, "assets/nexo/textures/furniture/chair.png", png(32, 32));
        }

        List<ItemRef> items = List.of(
                new ItemRef("nexo", "ruby", "PAPER", 1001, null, "<red>Ruby &lGem"),
                new ItemRef("nexo", "gem", "PAPER", null, "nexo:gem", "Gem"),
                new ItemRef("nexo", "wand", "STICK", 5, null, "§bWand"),
                new ItemRef("nexo", "chair", "PAPER", null, "nexo:chair", "Chair"),
                new ItemRef("nexo", "ghost", "PAPER", 9999, null, "Ghost"));

        Path out = tmp.resolve("out");
        Converter.Options opt = new Converter.Options("Test Pack", "bc", false);
        Converter.Result r = Converter.run("nexo", items, pack, out, opt);

        System.out.println(r);
        check(!r.skipped(), "first run converts");
        check(r.converted() == 4, "4 items converted (ghost skipped)");
        check(r.missing() == 1, "1 missing item reported");
        check(r.threeD() == 1, "1 three-D item flagged");

        String mappings = Files.readString(r.mappings());
        System.out.println(mappings);
        Object parsed = Json.parse(mappings);
        check(parsed instanceof java.util.Map, "mappings file is valid JSON");
        check(mappings.contains("\"format_version\": 2"), "format_version 2");
        check(mappings.contains("\"display_name\": \"Ruby Gem\""), "display name cleaned");
        check(mappings.contains("\"threshold\": 1001"), "legacy CMD predicate");
        check(mappings.contains("\"model\": \"nexo:gem\""), "item_model definition");
        check(mappings.contains("\"threshold\": 5"), "range_dispatch CMD resolved");

        try (ZipFile zf = new ZipFile(r.mcpack().toFile())) {
            check(zf.getEntry("manifest.json") != null, "manifest.json in mcpack");
            check(zf.getEntry("textures/item_texture.json") != null, "item_texture.json in mcpack");
            ZipEntry gem = zf.getEntry("textures/items/nexo_gem.png");
            check(gem != null, "gem icon in mcpack");
            BufferedImage gi = ImageIO.read(zf.getInputStream(gem));
            check(gi.getWidth() == 16 && gi.getHeight() == 16, "animated strip cropped to one frame");
        }

        Converter.Result again = Converter.run("nexo", items, pack, out, opt);
        check(again.skipped(), "second run skipped via hash cache");
        Converter.Result forced = Converter.run("nexo", items, pack, out,
                new Converter.Options("Test Pack", "bc", true));
        check(!forced.skipped() && forced.build() == 2, "force rebuild bumps pack version");
        System.out.println("ALL TESTS PASSED");
    }

    static void add(ZipOutputStream z, String name, String text) throws Exception {
        add(z, name, text.getBytes(StandardCharsets.UTF_8));
    }

    static void add(ZipOutputStream z, String name, byte[] data) throws Exception {
        z.putNextEntry(new ZipEntry(name));
        z.write(data);
        z.closeEntry();
    }
}
