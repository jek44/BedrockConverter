package dev.bedrockconverter;

import dev.bedrockconverter.source.ItemSource;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** /bconvert convert [nexo|oraxen|itemsadder|all] [force] | status | reload */
final class ConvertCommand extends Command {
    private final BedrockConverterPlugin plugin;

    ConvertCommand(BedrockConverterPlugin plugin) {
        super("bconvert", "BedrockConverter admin command", "/bconvert <convert|status|reload>", List.of("bedrockconverter"));
        this.plugin = plugin;
        setPermission("bedrockconverter.admin");
    }

    @Override
    public boolean execute(CommandSender sender, String label, String[] args) {
        if (!testPermission(sender)) return true;
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);

        switch (sub) {
            case "reload" -> {
                plugin.reload();
                sender.sendMessage("[BedrockConverter] Config reloaded.");
            }
            case "status" -> {
                sender.sendMessage("[BedrockConverter] Active sources: " + String.join(", ", plugin.activeSourceIds()));
                plugin.lastSummary().forEach((id, msg) -> sender.sendMessage("  " + msg));
            }
            case "convert" -> {
                String which = args.length > 1 ? args[1].toLowerCase(Locale.ROOT) : "all";
                boolean force = args.length > 2 && args[2].equalsIgnoreCase("force");
                List<ItemSource> targets = new ArrayList<>();
                for (ItemSource s : plugin.sources().values()) {
                    if ((which.equals("all") || which.equals(s.id())) && plugin.isActive(s)) targets.add(s);
                }
                if (targets.isEmpty()) {
                    sender.sendMessage("[BedrockConverter] No matching active source. Active: "
                            + String.join(", ", plugin.activeSourceIds()));
                    return true;
                }
                sender.sendMessage("[BedrockConverter] Converting: " + targets.stream().map(ItemSource::id).toList());
                plugin.convertAll(targets, force, sender);
            }
            default -> sender.sendMessage("[BedrockConverter] Usage: " + getUsage());
        }
        return true;
    }

    @Override
    public List<String> tabComplete(CommandSender sender, String alias, String[] args) {
        if (args.length == 1) return List.of("convert", "status", "reload");
        if (args.length == 2 && args[0].equalsIgnoreCase("convert")) return List.of("all", "nexo", "oraxen", "itemsadder");
        if (args.length == 3 && args[0].equalsIgnoreCase("convert")) return List.of("force");
        return List.of();
    }
}
