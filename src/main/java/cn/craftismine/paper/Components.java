package cn.craftismine.paper;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.bukkit.Bukkit;
import org.bukkit.inventory.ItemStack;
import java.lang.reflect.Method;
import java.util.*;
import java.util.function.Predicate;

/**
 * Bridges JSON-like component maps to the server's own item stack codec and data-component
 * predicate codec. Reflection keeps the plugin independent of server internals at compile time.
 */
final class Components {
    private static final Gson GSON = new Gson();
    private static Object jsonOps, registryOps, stackCodec, predicateCodec;
    private static Method decoderParse, dataResultResult, dataResultError, asBukkitCopy, asNmsCopy, sameItem;
    private static Class<?> dataComponentGetter;
    private static boolean initialised;

    private Components() {}

    private static Class<?> nms(String suffix) throws ClassNotFoundException {
        return Class.forName("net." + "minecraft." + suffix);
    }

    private static synchronized void init() {
        if (initialised) return;
        try {
            jsonOps = Class.forName("com.mojang.serialization.JsonOps").getField("INSTANCE").get(null);
            var server = Bukkit.getServer();
            var minecraft = server.getClass().getMethod("getServer").invoke(server);
            var registryAccess = minecraft.getClass().getMethod("registryAccess").invoke(minecraft);
            var registryOpsClass = nms("resources.RegistryOps");
            var providerClass = nms("core.HolderLookup$Provider");
            registryOps = registryOpsClass.getMethod("create",
                Class.forName("com.mojang.serialization.DynamicOps"), providerClass)
                .invoke(null, jsonOps, registryAccess);
            stackCodec = nms("world.item.ItemStack").getField("CODEC").get(null);
            predicateCodec = nms("core.component.predicates.DataComponentPredicate").getField("CODEC").get(null);
            decoderParse = Class.forName("com.mojang.serialization.Decoder")
                .getMethod("parse", Class.forName("com.mojang.serialization.DynamicOps"), Object.class);
            var dataResult = Class.forName("com.mojang.serialization.DataResult");
            dataResultResult = dataResult.getMethod("result");
            dataResultError = dataResult.getMethod("error");
            var craftItem = Class.forName("org.bukkit.craftbukkit.inventory.CraftItemStack");
            asBukkitCopy = craftItem.getMethod("asBukkitCopy", nms("world.item.ItemInstance"));
            asNmsCopy = craftItem.getMethod("asNMSCopy", ItemStack.class);
            sameItem = nms("world.item.ItemStack").getMethod("isSameItemSameComponents",
                nms("world.item.ItemStack"), nms("world.item.ItemStack"));
            dataComponentGetter = nms("core.component.DataComponentGetter");
            initialised = true;
        } catch (Throwable failure) {
            throw new IllegalStateException("cannot initialise data-component codecs: "+failure, failure);
        }
    }

    private static JsonElement json(Object value) {
        return JsonParser.parseString(GSON.toJson(value));
    }

    private static Object parse(Object codec, Object input) {
        try {
            var result = decoderParse.invoke(codec, registryOps, input);
            @SuppressWarnings("unchecked")
            var value = (Optional<Object>) dataResultResult.invoke(result);
            if (value.isEmpty()) {
                @SuppressWarnings("unchecked")
                var error = (Optional<Object>) dataResultError.invoke(result);
                throw new IllegalArgumentException("invalid data components ("+codec+"): "
                    +error.map(Object::toString).orElse("no value"));
            }
            return value.get();
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Throwable failure) {
            var cause = failure.getCause() == null ? failure : failure.getCause();
            throw new IllegalArgumentException("invalid data components: "+cause.getMessage(), cause);
        }
    }

    /** Build an item stack from a vanilla item ID, count and component patch. */
    static ItemStack stack(String itemId, int count, Map<String,Object> components) {
        init();
        var object = new JsonObject();
        object.addProperty("id", itemId);
        object.addProperty("count", count);
        if (components != null && !components.isEmpty()) object.add("components", json(components));
        try {
            var nms = parse(stackCodec, object);
            return (ItemStack) asBukkitCopy.invoke(null, nms);
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Throwable failure) {
            var cause = failure.getCause() == null ? failure : failure.getCause();
            throw new IllegalArgumentException("invalid item stack "+itemId+": "+cause.getMessage(), cause);
        }
    }

    /** A predicate matching the vanilla component-predicate syntax, e.g. potion_contents effects.contains. */
    static Predicate<ItemStack> predicate(Map<String,Object> components) {
        if (components == null || components.isEmpty()) return stack -> true;
        init();
        try {
            @SuppressWarnings("unchecked")
            var map = (Map<Object,Object>) parse(predicateCodec, json(components));
            var predicates = new ArrayList<>(map.values());
            var matches = dataComponentGetter == null ? null
                : Class.forName("net."+"minecraft.core.component.predicates.DataComponentPredicate").getMethod("matches", dataComponentGetter);
            if (matches == null) throw new IllegalStateException("predicate matcher unavailable");
            return stack -> {
                if (stack == null || stack.isEmpty()) return false;
                try {
                    var nms = asNmsCopy.invoke(null, stack);
                    for (var predicate : predicates)
                        if (!(Boolean) matches.invoke(predicate, nms)) return false;
                    return true;
                } catch (Throwable failure) {
                    throw new IllegalStateException("component predicate matching failed", failure);
                }
            };
        } catch (IllegalArgumentException ex) {
            throw ex;
        } catch (Throwable failure) {
            var cause = failure.getCause() == null ? failure : failure.getCause();
            throw new IllegalArgumentException("invalid component predicate: "+cause.getMessage(), cause);
        }
    }

    /** Exact item+components equality (amount is ignored by the vanilla test). */
    static boolean same(ItemStack left, ItemStack right) {
        if (left == null || right == null || left.isEmpty() || right.isEmpty()) return false;
        init();
        try {
            var a = asNmsCopy.invoke(null, left);
            var b = asNmsCopy.invoke(null, right);
            return (Boolean) sameItem.invoke(null, a, b);
        } catch (Throwable failure) {
            var cause = failure.getCause() == null ? failure : failure.getCause();
            throw new IllegalStateException("item comparison failed: "+cause, cause);
        }
    }
}
