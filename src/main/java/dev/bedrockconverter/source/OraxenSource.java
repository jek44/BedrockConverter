package dev.bedrockconverter.source;

import org.bukkit.inventory.ItemStack;

import java.util.Collection;

/** Oraxen: OraxenItems.getItemNames() / OraxenItems.getItemById(id).build() */
public final class OraxenSource extends ReflectiveSource {
    private static final String API = "io.th0rgal.oraxen.api.OraxenItems";

    @Override public String id() { return "oraxen"; }
    @Override public String pluginName() { return "Oraxen"; }
    @Override public String defaultPack() { return "Oraxen/pack/pack.zip"; }

    @Override
    protected Collection<String> ids() throws Exception {
        return strings(callStatic(cls(API), "getItemNames", new Class<?>[0]));
    }

    @Override
    protected ItemStack stack(String id) throws Exception {
        Object builder = callStatic(cls(API), "getItemById", new Class<?>[]{String.class}, id);
        return builder == null ? null : (ItemStack) call(builder, "build");
    }
}
