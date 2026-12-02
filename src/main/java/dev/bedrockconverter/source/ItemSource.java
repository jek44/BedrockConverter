package dev.bedrockconverter.source;

import dev.bedrockconverter.core.ItemRef;

import java.util.List;
import java.util.logging.Logger;

/** A custom-item plugin we know how to read. One implementation per supported plugin. */
public interface ItemSource {
    /** Short id used in config and file names: "nexo", "oraxen", "itemsadder". */
    String id();

    /** Exact Bukkit plugin name, used to check that it is installed and enabled. */
    String pluginName();

    /** Default location of the generated Java resource pack, relative to the plugins folder. */
    String defaultPack();

    /** Reads every custom item. Must be called on the server's global/main thread. */
    List<ItemRef> collect(Logger log) throws Exception;
}
