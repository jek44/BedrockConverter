package dev.bedrockconverter.core;

/**
 * Result of walking a Java item model down to its icon texture.
 *
 * @param modelKey model resource key, e.g. "nexo:item/ruby"
 * @param texture  zip entry of the PNG to use as Bedrock icon (nullable if not found)
 * @param threeD   true when the model has its own "elements" (a real 3D model)
 */
public record ResolvedModel(String modelKey, String texture, boolean threeD) {
}
