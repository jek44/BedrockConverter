package dev.bedrockconverter.source;

import org.bukkit.inventory.ItemStack;

import java.util.Collection;

/** ItemsAdder: CustomStack.getNamespacedIdsInRegistry() / CustomStack.getInstance(id).getItemStack() */
public final class ItemsAdderSource extends ReflectiveSource {
    private static final String API = "dev.lone.itemsadder.api.CustomStack";

    @Override public String id() { return "itemsadder"; }
    @Override public String pluginName() { return "ItemsAdder"; }
    @Override public String defaultPack() { return "ItemsAdder/output/generated.zip"; }

    @Override
    protected Collection<String> ids() throws Exception {
        return strings(callStatic(cls(API), "getNamespacedIdsInRegistry", new Class<?>[0]));
    }

    @Override
    protected ItemStack stack(String id) throws Exception {
        Object stack = callStatic(cls(API), "getInstance", new Class<?>[]{String.class}, id);
        return stack == null ? null : (ItemStack) call(stack, "getItemStack");
    }
}
