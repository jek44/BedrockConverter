package dev.bedrockconverter;

import dev.bedrockconverter.core.Converter;
import dev.bedrockconverter.core.ItemRef;
import dev.bedrockconverter.source.ItemSource;
import dev.bedrockconverter.source.ItemsAdderSource;
import dev.bedrockconverter.source.NexoSource;
import dev.bedrockconverter.source.OraxenSource;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import org.bukkit.Bukkit;
import org.bukkit.command.CommandSender;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.logging.Level;

/**
 * BedrockConverter: converts custom items from Nexo, Oraxen and ItemsAdder into Geyser custom item mappings
 * plus a Bedrock resource pack, automatically whenever the source plugin regenerates its pack.
 */
public final class BedrockConverterPlugin extends JavaPlugin {
    private final Map<String, ItemSource> sources = new LinkedHashMap<>();
    private final Map<String, String> lastDone = new ConcurrentHashMap<>();
    private final Map<String, String> pending = new ConcurrentHashMap<>();
    private final Map<String, String> lastSummary = new ConcurrentHashMap<>();
    private final AtomicBoolean busy = new AtomicBoolean(false);
    private ScheduledTask watcher;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        for (ItemSource s : List.of(new NexoSource(), new OraxenSource(), new ItemsAdderSource())) {
            sources.put(s.id(), s);
        }
        Bukkit.getCommandMap().register("bedrockconverter", new ConvertCommand(this));
        startWatcher();
        getLogger().info("BedrockConverter enabled. Watching: " + String.join(", ", activeSourceIds()));
    }

    @Override
    public void onDisable() {
        if (watcher != null) watcher.cancel();
    }

    public void reload() {
        reloadConfig();
        if (watcher != null) watcher.cancel();
        lastDone.clear();
        pending.clear();
        startWatcher();
    }

    // ------------------------------------------------------------------ watcher (auto-convert)

    private void startWatcher() {
        int delay = Math.max(1, getConfig().getInt("startupDelaySeconds", 20));
        int interval = Math.max(5, getConfig().getInt("watchIntervalSeconds", 15));
        watcher = Bukkit.getAsyncScheduler().runAtFixedRate(this, t -> tick(), delay, interval, TimeUnit.SECONDS);
    }

    private void tick() {
        if (!getConfig().getBoolean("autoConvert", true)) return;
        for (ItemSource s : sources.values()) {
            if (!isActive(s)) continue;
            Path pack = packPath(s);
            if (!Files.isRegularFile(pack)) continue;

            String signature;
            try {
                signature = Files.size(pack) + ":" + Files.getLastModifiedTime(pack).toMillis();
            } catch (IOException e) {
                continue;
            }
            if (signature.equals(lastDone.get(s.id()))) {
                pending.remove(s.id());
                continue;
            }
            // Debounce: the pack must look identical on two ticks in a row, otherwise it is still being written.
            if (!signature.equals(pending.get(s.id()))) {
                pending.put(s.id(), signature);
                continue;
            }
            if (convert(s, false, null)) {
                lastDone.put(s.id(), signature);
                pending.remove(s.id());
            }
        }
    }

    // ------------------------------------------------------------------ conversion

    /** Converts several sources one after another (the busy guard only allows one at a time). */
    public void convertAll(List<ItemSource> targets, boolean force, CommandSender who) {
        if (targets.isEmpty()) return;
        ItemSource first = targets.get(0);
        List<ItemSource> rest = targets.subList(1, targets.size());
        convert(first, force, who, () -> convertAll(rest, force, who));
    }

    public boolean convert(ItemSource source, boolean force, CommandSender who) {
        return convert(source, force, who, null);
    }

    /** @return false when another conversion is still running (caller should retry later) */
    private boolean convert(ItemSource source, boolean force, CommandSender who, Runnable after) {
        if (!busy.compareAndSet(false, true)) {
            reply(who, "Another conversion is still running, try again in a moment.");
            return false;
        }
        // Item APIs of other plugins expect the server thread, so collect there, then do the IO async.
        Bukkit.getGlobalRegionScheduler().execute(this, () -> {
            List<ItemRef> items;
            try {
                items = source.collect(getLogger());
            } catch (Throwable t) {
                busy.set(false);
                getLogger().log(Level.SEVERE, "Could not read items from " + source.pluginName()
                        + " (its API may have changed)", t);
                reply(who, "Failed to read items from " + source.pluginName() + ", see console.");
                if (after != null) after.run();
                return;
            }
            Bukkit.getAsyncScheduler().runNow(this, task -> {
                try {
                    finish(source, items, force, who);
                } catch (Throwable t) {
                    getLogger().log(Level.SEVERE, "Conversion of " + source.id() + " failed", t);
                    reply(who, "Conversion of " + source.id() + " failed, see console.");
                } finally {
                    busy.set(false);
                    if (after != null) after.run();
                }
            });
        });
        return true;
    }

    private void finish(ItemSource s, List<ItemRef> items, boolean force, CommandSender who) throws IOException {
        Path pack = packPath(s);
        if (!Files.isRegularFile(pack)) {
            reply(who, s.pluginName() + " pack not found at " + pack + " (set sources." + s.id() + ".pack in config.yml)");
            return;
        }
        Path out = getDataFolder().toPath().resolve("output").resolve(s.id());
        Converter.Options opt = new Converter.Options(
                getConfig().getString("packName", "BedrockConverter"),
                getConfig().getString("namespace", "bc"), force);

        Converter.Result r = Converter.run(s.id(), items, pack, out, opt);
        if (r.skipped()) {
            String msg = s.id() + ": nothing changed since the last conversion (" + r.total() + " items).";
            lastSummary.put(s.id(), msg);
            getLogger().info(msg);
            reply(who, msg);
            return;
        }

        String msg = s.id() + ": " + r.converted() + "/" + r.total() + " items converted, "
                + r.threeD() + " 3D (flat icon only), " + r.missing() + " skipped. Pack build " + r.build() + ".";
        lastSummary.put(s.id(), msg);
        getLogger().info(msg);
        reply(who, msg);
        List<String> warnings = new ArrayList<>(r.warnings());
        for (int i = 0; i < Math.min(10, warnings.size()); i++) getLogger().warning("  " + warnings.get(i));
        if (warnings.size() > 10) getLogger().warning("  ... and " + (warnings.size() - 10) + " more");

        if (getConfig().getBoolean("geyser.deploy", true)) deploy(r, who);
    }

    private void deploy(Converter.Result r, CommandSender who) throws IOException {
        Path plugins = getDataFolder().getParentFile().toPath();
        Path geyser = plugins.resolve(getConfig().getString("geyser.folder", "Geyser-Spigot"));
        if (!Files.isDirectory(geyser)) {
            getLogger().warning("Geyser folder not found at " + geyser
                    + ". Copy the files from " + r.mappings().getParent() + " into Geyser yourself.");
            return;
        }
        Path maps = Files.createDirectories(geyser.resolve("custom_mappings"));
        Path packs = Files.createDirectories(geyser.resolve("packs"));
        Files.copy(r.mappings(), maps.resolve(r.mappings().getFileName()), StandardCopyOption.REPLACE_EXISTING);
        Files.copy(r.mcpack(), packs.resolve(r.mcpack().getFileName()), StandardCopyOption.REPLACE_EXISTING);
        String note = "Deployed to Geyser. Restart the server so Geyser loads the new mappings and pack.";
        getLogger().info(note);
        reply(who, note);
    }

    // ------------------------------------------------------------------ helpers used by the command

    public Map<String, ItemSource> sources() {
        return sources;
    }

    public Map<String, String> lastSummary() {
        return lastSummary;
    }

    public boolean isActive(ItemSource s) {
        return getConfig().getBoolean("sources." + s.id() + ".enabled", true)
                && Bukkit.getPluginManager().isPluginEnabled(s.pluginName());
    }

    public List<String> activeSourceIds() {
        List<String> ids = new ArrayList<>();
        for (ItemSource s : sources.values()) if (isActive(s)) ids.add(s.id());
        return ids;
    }

    private Path packPath(ItemSource s) {
        String rel = getConfig().getString("sources." + s.id() + ".pack", s.defaultPack());
        return getDataFolder().getParentFile().toPath().resolve(rel);
    }

    private void reply(CommandSender who, String msg) {
        if (who != null) who.sendMessage("[BedrockConverter] " + msg);
    }
}
