# BedrockConverter

Paper/Folia plugin that converts custom items from **Nexo**, **Oraxen** and **ItemsAdder** into
**Geyser custom item mappings** plus a **Bedrock resource pack**, automatically.

## How it works

```
Nexo / Oraxen / ItemsAdder
   |  (item ids + real ItemStack via reflection, so no compile-time dependency)
   v
ItemSource  ->  ItemRef(id, material, custom_model_data, item_model, name)
                       |
Java pack.zip  ------> JavaPackIndex  (model lookup: legacy overrides, 1.21.4 item definitions,
                       |               range_dispatch on custom_model_data, parent chain -> texture)
                       v
                   Converter  (SHA-256 cache: nothing changed = nothing rebuilt)
                    |        |
  Geyser mappings v2 .json   Bedrock .mcpack (manifest + item_texture.json + icons)
                    \        /
          plugins/Geyser-Spigot/custom_mappings + packs   (copied automatically)
```

`core/` has no Bukkit imports. It is tested by `src/test/.../SelfTest.java` (plain `main`, no JUnit):

```
javac -d out src/main/java/dev/bedrockconverter/core/*.java src/test/java/dev/bedrockconverter/core/SelfTest.java
java -cp out dev.bedrockconverter.core.SelfTest
```

## Build and install

```
mvn package          # needs Java 21; produces target/BedrockConverter-0.1.0.jar
```

Drop the jar in `plugins/`, start the server once, check `plugins/BedrockConverter/config.yml`
(the `sources.*.pack` paths in particular), restart. Conversions then run on their own whenever a source
plugin regenerates its pack. Restart the server afterwards so Geyser picks up the new mappings and pack.

Commands (permission `bedrockconverter.admin`, op by default):

- `/bconvert status`
- `/bconvert convert [all|nexo|oraxen|itemsadder] [force]`
- `/bconvert reload`

## What converts today

| Feature                                   | Status |
|-------------------------------------------|--------|
| Flat items (generated / handheld)         | yes    |
| Legacy custom_model_data (Oraxen, older Nexo/IA) | yes |
| 1.21.4+ item_model and custom_model_data range_dispatch | yes |
| Animated texture strips                   | first frame only |
| 3D item models                            | flat icon only, flagged in the log |
| Custom blocks, furniture, armor, glyphs/fonts, sounds | not yet |

## Roadmap (ideas taken from how Scaffolding is structured)

1. 3D models: Java model JSON -> Bedrock geometry + attachable, so held/worn 3D items look right.
2. Furniture: display-entity style mapping with per-item offset / rotation / scale (needs a Geyser extension).
3. Custom blocks and block states.
4. Glyph / font remapping so Nexo/Oraxen/IA emoji and HUD characters render on Bedrock.
5. Armor and equippable items.
6. A tiny Geyser extension that receives the output over plugin messaging, for Velocity/standalone Geyser.
7. Optional-pack choice form for players, and config migrations between versions.

## Verify before trusting

The reflection calls into each plugin (`NexoItems.itemNames/itemFromId`, `OraxenItems.getItemNames/getItemById`,
`CustomStack.getNamespacedIdsInRegistry/getInstance`) and the Geyser mapping fields
(`format_version 2`, `range_dispatch` on `custom_model_data`) were written from memory of those APIs.
The Bukkit layer was only compile-checked against hand-written stubs, never run on a server.
If a call fails, the console names it; fix the single line in `source/*.java`.
