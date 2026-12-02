package dev.bedrockconverter.source;

import org.bukkit.inventory.ItemStack;

import java.util.Collection;

/** Nexo: NexoItems.itemNames() / NexoItems.itemFromId(id).build() */
public final class NexoSource extends ReflectiveSource {
    private static final String API = "com.nexomc.nexo.api.NexoItems";

    @Override public String id() { return "nexo"; }
    @Override public String pluginName() { return "Nexo"; }
    @Override public String defaultPack() { return "Nexo/pack/pack.zip"; }

    @Override
    protected Collection<String> ids() throws Exception {
        return strings(callStatic(cls(API), "itemNames", new Class<?>[0]));
    }

    @Override
    protected ItemStack stack(String id) throws Exception {
        Object builder = callStatic(cls(API), "itemFromId", new Class<?>[]{String.class}, id);
        return builder == null ? null : (ItemStack) call(builder, "build");
    }
}
