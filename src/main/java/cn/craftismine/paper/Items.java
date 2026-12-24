package cn.craftismine.paper;

import cn.craftismine.api.CraftisMine.*;
import cn.craftismine.rules.RecipeSpec;
import net.kyori.adventure.text.Component;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import java.util.*;

final class Items {
    private Items() {}

    /** Accepts a namespaced vanilla item ID such as {@code minecraft:netherite_helmet}. */
    static Material matchMaterial(String id) {
        if (id == null || !id.startsWith("minecraft:")) return null;
        try {
            var m = Material.valueOf(id.substring(10).toUpperCase(Locale.ROOT));
            return m == Material.AIR || m == Material.CAVE_AIR || m == Material.VOID_AIR
                || m == Material.TOTEM_OF_UNDYING ? null : m;
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    static boolean material(String id) { return matchMaterial(id) != null; }

    static ItemStack build(Definition d) {
        if (matchMaterial(d.material()) == null)
            throw new IllegalArgumentException(d.id()+" unknown material "+d.material());
        return Components.stack(d.material(), 1, d.components());
    }

    /** Builds a recipe result. Result components are a patch over the referenced definition. */
    static ItemStack result(Map<String,Definition> defs, RecipeSpec.Result result) {
        var components = new LinkedHashMap<String,Object>();
        String material;
        if (result.id().startsWith("craftismine:")) {
            var d = defs.get(result.id());
            if (d == null) throw new IllegalArgumentException("unknown result item "+result.id());
            material = d.material();
            components.putAll(d.components());
        } else if (result.id().startsWith("minecraft:")) {
            material = result.id();
        } else {
            throw new IllegalArgumentException("bad result id "+result.id());
        }
        components.putAll(result.components());
        var stack = Components.stack(material, result.count(), components);
        if (result.count() > stack.getMaxStackSize())
            throw new IllegalArgumentException("result count exceeds max stack size: "+result.id());
        return stack;
    }

    static Optional<Identity> identify(Map<String,Definition> definitions, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        for (var d : definitions.values()) {
            try {
                if (Components.same(stack, build(d))) return Optional.of(new Identity(d.id(), Origin.DEFINITION));
            } catch (RuntimeException ignored) {
                // An invalid definition is reported when the config is loaded; skip it here.
            }
        }
        return Optional.empty();
    }

    static boolean isProtected(Map<String,Definition> definitions, ItemStack stack) {
        return identify(definitions, stack).isPresent();
    }

    static Component displayName(Definition d) {
        try {
            return build(d).displayName();
        } catch (RuntimeException ignored) {
            return Component.text(d.id());
        }
    }
}
