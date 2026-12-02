package dev.bedrockconverter.source;

import dev.bedrockconverter.core.ItemRef;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Base class that talks to a custom-item plugin through reflection, so BedrockConverter compiles without
 * any of those plugins on the classpath and survives their API moving around.
 * We only ask each plugin for (a) its item ids and (b) a real ItemStack per id, then read the vanilla
 * components (custom_model_data / item_model / names) from that stack. That is the same data a Java
 * client sees, which is exactly what Geyser needs to map.
 */
abstract class ReflectiveSource implements ItemSource {

    /** All item ids registered by the plugin. */
    protected abstract Collection<String> ids() throws Exception;

    /** A fresh ItemStack for one id (null if the plugin does not know it). */
    protected abstract ItemStack stack(String id) throws Exception;

    @Override
    @SuppressWarnings("deprecation")
    public List<ItemRef> collect(Logger log) throws Exception {
        List<ItemRef> out = new ArrayList<>();
        int failed = 0;
        for (String id : ids()) {
            try {
                ItemStack st = stack(id);
                if (st == null || st.getType().isAir()) continue;
                ItemMeta meta = st.getItemMeta();

                Integer cmd = null;
                String model = null;
                String name = null;
                if (meta != null) {
                    if (meta.hasCustomModelData()) cmd = meta.getCustomModelData();
                    if (meta.hasItemModel() && meta.getItemModel() != null) model = meta.getItemModel().toString();
                    if (meta.hasItemName()) name = meta.getItemName();
                    else if (meta.hasDisplayName()) name = meta.getDisplayName();
                }
                if (cmd == null && model == null) continue; // plain vanilla-looking item, nothing to map
                out.add(new ItemRef(id().toLowerCase(), id, st.getType().name(), cmd, model, name));
            } catch (Throwable t) {
                if (failed++ < 5) log.log(Level.WARNING, id() + ": could not read item '" + id + "'", t);
            }
        }
        if (failed > 5) log.warning(id() + ": " + (failed - 5) + " more items failed to read");
        return out;
    }

    // ---------------------------------------------------------------- reflection helpers

    protected static Class<?> cls(String name) throws ClassNotFoundException {
        return Class.forName(name);
    }

    protected static Object callStatic(Class<?> c, String method, Class<?>[] types, Object... args) throws Exception {
        Method m = c.getMethod(method, types);
        return m.invoke(null, args);
    }

    protected static Object call(Object target, String method) throws Exception {
        return target.getClass().getMethod(method).invoke(target);
    }

    /** Turns String[] / Collection / Iterable results from different APIs into a List of Strings. */
    protected static List<String> strings(Object result) {
        List<String> out = new ArrayList<>();
        if (result == null) return out;
        if (result.getClass().isArray()) {
            for (int i = 0; i < Array.getLength(result); i++) out.add(String.valueOf(Array.get(result, i)));
        } else if (result instanceof Iterable<?> it) {
            for (Object o : it) out.add(String.valueOf(o));
        }
        return out;
    }
}
