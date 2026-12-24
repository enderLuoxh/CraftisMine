package cn.craftismine.paper;

import cn.craftismine.api.CraftisMine.*;
import cn.craftismine.rules.RecipeSpec;
import cn.craftismine.rules.RecipeSpec.*;
import org.bukkit.*;
import org.bukkit.inventory.*;
import java.util.*;

/**
 * Owns every recipe registered by CraftisMine. A raw entry with no component predicate
 * matches plain material items (vanilla ingredient semantics); a raw entry with components
 * uses the server's data-component predicate semantics.
 */
final class Recipes {
    private final Map<NamespacedKey,org.bukkit.inventory.Recipe> owned = new LinkedHashMap<>();

    Map<NamespacedKey,org.bukkit.inventory.Recipe> prepare(Map<String,Definition> defs,
                                                             List<RecipeSpec> specs) {
        for (var d : defs.values()) Items.build(d);
        var next = new LinkedHashMap<NamespacedKey,org.bukkit.inventory.Recipe>();
        for (var spec : specs) {
            var key = NamespacedKey.fromString(spec.key());
            if (key == null) throw new IllegalArgumentException("invalid recipe key "+spec.key());
            if (!owned.containsKey(key) && Bukkit.getRecipe(key) != null)
                throw new IllegalArgumentException("recipe already registered "+key);
            if (next.containsKey(key)) throw new IllegalArgumentException("duplicate recipe key "+key);
            var output = Items.result(defs, spec.result());
            org.bukkit.inventory.Recipe recipe = switch (spec) {
                case Shaped shaped -> shapedRecipe(key, output, shaped, defs);
                case Shapeless shapeless -> {
                    var r = new ShapelessRecipe(key, output);
                    for (var raw : shapeless.ingredients()) r.addIngredient(choice(defs, raw));
                    yield r;
                }
                case Stonecutting stone -> new StonecuttingRecipe(key, output, choice(defs, stone.ingredient()));
                case Cooking cooking -> cookingRecipe(key, output, cooking, defs);
                case Smithing smithing -> new SmithingTransformRecipe(key, output,
                    choice(defs, smithing.template()), choice(defs, smithing.base()),
                    choice(defs, smithing.addition()), true);
                case Brewing brewing -> new BrewingRecipe(key, output,
                    choice(defs, brewing.input()), choice(defs, brewing.reagent()));
            };
            next.put(key, recipe);
        }
        return next;
    }

    private static org.bukkit.inventory.Recipe shapedRecipe(NamespacedKey key, ItemStack output,
                                                               Shaped spec, Map<String,Definition> defs) {
        var shaped = new ShapedRecipe(key, output);
        shaped.shape(spec.pattern().toArray(String[]::new));
        spec.raw().forEach((symbol, raw) -> shaped.setIngredient(symbol, choice(defs, raw)));
        return shaped;
    }

    private static org.bukkit.inventory.Recipe cookingRecipe(NamespacedKey key, ItemStack output,
                                                               Cooking spec, Map<String,Definition> defs) {
        var choice = choice(defs, spec.ingredient());
        return switch (spec.type()) {
            case SMELTING -> new FurnaceRecipe(key, output, choice, spec.experience(), spec.time());
            case BLASTING -> new BlastingRecipe(key, output, choice, spec.experience(), spec.time());
            case SMOKING -> new SmokingRecipe(key, output, choice, spec.experience(), spec.time());
            case CAMPFIRE_COOKING -> new CampfireRecipe(key, output, choice, spec.experience(), spec.time());
        };
    }

    private static RecipeChoice choice(Map<String,Definition> defs, RawSpec raw) {
        if (raw.id().startsWith("minecraft:")) {
            var m = Items.matchMaterial(raw.id());
            if (m == null) throw new IllegalArgumentException("unknown ingredient item "+raw.id());
            if (raw.components().isEmpty())
                return RecipeChoice.predicateChoice(s -> s != null && s.getType() == m, ItemStack.of(m));
            var predicate = Components.predicate(raw.components());
            return RecipeChoice.predicateChoice(s -> s != null && s.getType() == m && predicate.test(s),
                ItemStack.of(m));
        }
        if (raw.id().startsWith("craftismine:")) {
            var d = defs.get(raw.id());
            if (d == null) throw new IllegalArgumentException("unknown ingredient item "+raw.id());
            var expected = Items.build(d);
            if (raw.components().isEmpty()) return RecipeChoice.exactChoice(expected);
            var predicate = Components.predicate(raw.components());
            return RecipeChoice.predicateChoice(s -> Components.same(s, expected) && predicate.test(s), expected);
        }
        throw new IllegalArgumentException("ingredient id must be minecraft: or craftismine: "+raw.id());
    }

    void install(Map<NamespacedKey,org.bukkit.inventory.Recipe> next) {
        var old = new LinkedHashMap<>(owned);
        try {
            clear();
            add(next);
            ensurePriority();
        } catch (RuntimeException failure) {
            clear();
            add(old);
            ensurePriority();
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

    /**
     * Paper selects the last runtime-added matching recipe. Other plugins/datapack reloads may
     * append recipes after ours, so pin our holders to the end of each relevant RecipeType
     * bucket. Reflection keeps the plugin independent of server internals at compile time.
     */
    private static boolean priorityWarning;
    void ensurePriority() {
        if (owned.isEmpty()) return;
        try {
            var server = Bukkit.getServer();
            var minecraft = server.getClass().getMethod("getServer").invoke(server);
            var manager = minecraft.getClass().getMethod("getRecipeManager").invoke(minecraft);
            var recipeMap = manager.getClass().getField("recipes").get(manager);
            var byType = recipeMap.getClass().getField("byType").get(recipeMap);
            var multimapGet = Class.forName("com.google.common.collect.Multimap").getMethod("get",Object.class);
            var recipeType = Class.forName(String.join(".", "net", "minecraft", "world", "item", "crafting", "RecipeType"));
            var ourIds = new HashSet<String>();
            for (var key : owned.keySet()) ourIds.add(key.toString());
            for (var fieldName : List.of("CRAFTING","SMELTING","BLASTING","SMOKING",
                    "CAMPFIRE_COOKING","SMITHING","BREWING","STONECUTTING")) {
                var type = recipeType.getField(fieldName).get(null);
                @SuppressWarnings("unchecked")
                var holders = (Collection<Object>) multimapGet.invoke(byType,type);
                if (holders==null) continue;
                var ours = new ArrayList<Object>();
                var all = new ArrayList<>(holders);
                for (var holder : all) if (isOurs(holder,ourIds)) ours.add(holder);
                if (ours.isEmpty() || all.size()<ours.size()) continue;
                boolean tail = true;
                for (int i=all.size()-ours.size();i<all.size();i++)
                    if (!ours.contains(all.get(i))) { tail=false; break; }
                if (tail) continue;
                for (var holder : ours) { holders.remove(holder); holders.add(holder); }
            }
        } catch (Throwable failure) {
            if (!priorityWarning) {
                priorityWarning = true;
                Bukkit.getLogger().warning("[CraftisMine] unable to enforce recipe priority: "+failure);
            }
        }
    }

    private static boolean isOurs(Object holder, Set<String> ids) throws Exception {
        var id = holder.getClass().getMethod("id").invoke(holder);
        var identifier = id.getClass().getMethod("identifier").invoke(id);
        return ids.contains(identifier.toString());
    }

    boolean matchesBrewing(ItemStack bottle, ItemStack ingredient) {
        if (bottle==null || bottle.isEmpty() || ingredient==null || ingredient.isEmpty()) return false;
        for (var recipe : owned.values()) {
            if (!(recipe instanceof BrewingRecipe brewing)) continue;
            var input = brewing.getInput();
            var reagent = brewing.getIngredient();
            if (input!=null && reagent!=null && input.test(bottle) && reagent.test(ingredient)) return true;
        }
        return false;
    }

    boolean acceptsCampfireInput(ItemStack input) {
        if (input==null || input.isEmpty()) return false;
        for (var recipe : owned.values())
            if (recipe instanceof CampfireRecipe campfire && campfire.getInputChoice().test(input)) return true;
        return false;
    }

    boolean matchesSmithing(ItemStack template, ItemStack base, ItemStack addition) {
        if (template==null || template.isEmpty() || base==null || base.isEmpty()
            || addition==null || addition.isEmpty()) return false;
        for (var recipe : owned.values()) {
            if (!(recipe instanceof SmithingTransformRecipe smithing)) continue;
            var templateChoice = smithing.getTemplate();
            var baseChoice = smithing.getBase();
            var additionChoice = smithing.getAddition();
            if (templateChoice!=null && baseChoice!=null && additionChoice!=null
                && templateChoice.test(template) && baseChoice.test(base) && additionChoice.test(addition))
                return true;
        }
        return false;
    }

    boolean matchesStonecutting(ItemStack input, ItemStack result) {
        if (input==null || input.isEmpty() || result==null || result.isEmpty()) return false;
        for (var recipe : owned.values()) {
            if (!(recipe instanceof StonecuttingRecipe stone)) continue;
            if (stone.getInputChoice().test(input) && Components.same(stone.getResult(), result)) return true;
        }
        return false;
    }
}
