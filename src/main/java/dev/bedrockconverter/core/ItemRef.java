package dev.bedrockconverter.core;

/**
 * One custom item as seen on the Java side, independent of which plugin made it.
 *
 * @param source          "nexo", "oraxen" or "itemsadder"
 * @param id              the plugin's item id (ItemsAdder: "namespace:name")
 * @param material        base Java material name, e.g. "PAPER"
 * @param customModelData legacy custom_model_data (nullable)
 * @param itemModel       item_model component, e.g. "nexo:ruby" (nullable)
 * @param displayName     human readable name (may contain colour codes)
 */
public record ItemRef(String source, String id, String material,
                      Integer customModelData, String itemModel, String displayName) {
}
