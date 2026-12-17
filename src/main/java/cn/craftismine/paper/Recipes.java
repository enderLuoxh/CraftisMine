package cn.craftismine.paper;

import cn.craftismine.api.CraftisMine.Definition;
import cn.craftismine.api.CraftisMine.Recipe;
import org.bukkit.*;
import org.bukkit.inventory.*;
import java.util.*;

/**
 * Owns every recipe registered by CraftisMine. Ingredients are always
 * {@link RecipeChoice#exactChoice(ItemStack)} so component data participates in
 * matching; vanilla material names cannot stand in for defined custom items.
 */
final class Recipes {
    private final Map<NamespacedKey,org.bukkit.inventory.Recipe> owned = new LinkedHashMap<>();

    Map<NamespacedKey,org.bukkit.inventory.Recipe> prepare(Map<String,Definition> defs) {
        var next = new LinkedHashMap<NamespacedKey,org.bukkit.inventory.Recipe>();
        for (var d : defs.values()) {
            var output = Items.build(d);
            if (Set.of("HEAD","CHEST","LEGS","FEET").contains(d.slot().name())
                && !output.getType().getEquipmentSlot().name().equals(d.slot().name()))
                throw new IllegalArgumentException(d.id()+" wrong equipment slot");
            d.recipe().ifPresent(r -> {
                var key = Objects.requireNonNull(NamespacedKey.fromString(r.key()));
                if (!owned.containsKey(key) && Bukkit.getRecipe(key)!=null)
                    throw new IllegalArgumentException("recipe already registered "+key);
                if (r.count() > output.getMaxStackSize())
                    throw new IllegalArgumentException(d.id()+" recipe count exceeds result max stack size");
                output.setAmount(r.count());
                org.bukkit.inventory.Recipe recipe;
                if (r.shape()!=null) {
                    var shaped = new ShapedRecipe(key, output);
                    shaped.shape(r.shape().pattern().toArray(String[]::new));
                    r.shape().ingredients().forEach((symbol,ref) ->
                        shaped.setIngredient(symbol,RecipeChoice.exactChoice(ingredient(defs,ref))));
                    recipe = shaped;
                } else {
                    var shapeless = new ShapelessRecipe(key, output);
                    for (var part : r.ingredients())
                        shapeless.addIngredient(RecipeChoice.exactChoice(ingredient(defs,part)));
                    recipe = shapeless;
                }
                next.put(key,recipe);
            });
        }
        return next;
    }

    private static ItemStack ingredient(Map<String,Definition> defs, String ref) {
        return ref.startsWith("minecraft:")
            ? ItemStack.of(Material.valueOf(ref.substring(10).toUpperCase(Locale.ROOT)))
            : Items.build(Objects.requireNonNull(defs.get(ref),"unknown ingredient "+ref));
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
    private void add(Map<NamespacedKey,org.bukkit.inventory.Recipe> entries) {
        entries.forEach((key,r) -> {
            if (!Bukkit.addRecipe(r)) throw new IllegalStateException("cannot add "+key);
            owned.put(key,r);
        });
    }
    void clear() {
        owned.keySet().forEach(Bukkit::removeRecipe);
        owned.clear();
    }
    boolean owns(NamespacedKey key) { return key!=null && owned.containsKey(key); }
    Map<NamespacedKey,org.bukkit.inventory.Recipe> snapshot() { return Collections.unmodifiableMap(new LinkedHashMap<>(owned)); }
}
