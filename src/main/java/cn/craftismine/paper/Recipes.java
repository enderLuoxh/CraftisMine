package cn.craftismine.paper;

import cn.craftismine.api.CraftisMine.Definition;
import org.bukkit.*;
import org.bukkit.inventory.*;
import java.util.*;

final class Recipes {
    private final Map<NamespacedKey,ShapelessRecipe> owned = new LinkedHashMap<>();

    Map<NamespacedKey,ShapelessRecipe> prepare(Map<String,Definition> defs) {
        var next = new LinkedHashMap<NamespacedKey,ShapelessRecipe>();
        for (var d : defs.values()) {
            var output = Items.build(d);
            if (Set.of("HEAD","CHEST","LEGS","FEET").contains(d.slot().name())
                && !output.getType().getEquipmentSlot().name().equals(d.slot().name()))
                throw new IllegalArgumentException(d.id()+" wrong equipment slot");
            d.recipe().ifPresent(r -> {
                var key = Objects.requireNonNull(NamespacedKey.fromString(r.key()));
                if (!owned.containsKey(key) && Bukkit.getRecipe(key)!=null)
                    throw new IllegalArgumentException("recipe already registered "+key);
                var recipe = new ShapelessRecipe(key, output);
                for (var part : r.ingredients()) {
                    var ingredient = part.startsWith("minecraft:")
                        ? ItemStack.of(Material.valueOf(part.substring(10).toUpperCase(Locale.ROOT)))
                        : Items.build(defs.get(part));
                    recipe.addIngredient(RecipeChoice.exactChoice(ingredient));
                }
                next.put(key,recipe);
            });
        }
        return next;
    }

    void install(Map<String,Definition> defs) {
        var next = prepare(defs);
        var old = new LinkedHashMap<>(owned);
        try {
            clear();
            add(next);
        } catch (RuntimeException failure) {
            clear();
            add(old);
            throw failure;
        }
    }
    private void add(Map<NamespacedKey,ShapelessRecipe> entries) {
        entries.forEach((key,r) -> {
            if (!Bukkit.addRecipe(r)) throw new IllegalStateException("cannot add "+key);
            owned.put(key,r);
        });
    }
    void clear() {
        owned.keySet().forEach(Bukkit::removeRecipe);
        owned.clear();
    }
}
