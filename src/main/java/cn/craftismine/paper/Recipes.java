package cn.craftismine.paper;

import cn.craftismine.api.CraftisMine.*;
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
                var recipe = switch (r.mechanism()) {
                    case null -> craftingRecipe(key,output,r,defs);
                    case Brewing ignored -> new BrewingRecipe(key,output,
                        exact(defs,r.ingredients().get(0)),exact(defs,r.ingredients().get(1)));
                    case Smithing ignored -> new SmithingTransformRecipe(key,output,
                        exact(defs,r.ingredients().get(0)),exact(defs,r.ingredients().get(1)),
                        exact(defs,r.ingredients().get(2)),false);
                    case Cooking cooking -> cookingRecipe(key,output,r.ingredients().get(0),cooking,defs);
                };
                next.put(key,recipe);
            });
        }
        return next;
    }

    private static org.bukkit.inventory.Recipe craftingRecipe(NamespacedKey key, ItemStack output,
                                                               cn.craftismine.api.CraftisMine.Recipe r,
                                                               Map<String,Definition> defs) {
        if (r.shape()!=null) {
            var shaped = new ShapedRecipe(key, output);
            shaped.shape(r.shape().pattern().toArray(String[]::new));
            r.shape().ingredients().forEach((symbol,ref) -> shaped.setIngredient(symbol,exact(defs,ref)));
            return shaped;
        }
        var shapeless = new ShapelessRecipe(key, output);
        for (var part : r.ingredients()) shapeless.addIngredient(exact(defs,part));
        return shapeless;
    }

    private static org.bukkit.inventory.Recipe cookingRecipe(NamespacedKey key, ItemStack output,
                                                               String input, Cooking cooking,
                                                               Map<String,Definition> defs) {
        var choice = exact(defs,input);
        return switch (cooking.station()) {
            case FURNACE -> new FurnaceRecipe(key,output,choice,cooking.experience(),cooking.time());
            case BLAST_FURNACE -> new BlastingRecipe(key,output,choice,cooking.experience(),cooking.time());
            case SMOKER -> new SmokingRecipe(key,output,choice,cooking.experience(),cooking.time());
            case CAMPFIRE -> new CampfireRecipe(key,output,choice,cooking.experience(),cooking.time());
        };
    }

    private static RecipeChoice exact(Map<String,Definition> defs, String ref) {
        return RecipeChoice.exactChoice(ingredient(defs,ref));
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
     * Paper selects the last runtime-added matching recipe. Other plugins/registries can
     * append recipes after ours (all loaded recipes report runtimeAddedRecipe=true on
     * Paper 26.3), so pin our holders to the end of each relevant RecipeType bucket.
     * Reflection keeps the plugin independent of NMS at compile time; this targets 26.3.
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
            var multimapGet = Class.forName("com.google.common.collect.Multimap")
                .getMethod("get",Object.class);
            var recipeType = Class.forName(String.join(".", "net", "minecraft", "world", "item", "crafting", "RecipeType"));
            var ourIds = new HashSet<String>();
            for (var key : owned.keySet()) ourIds.add(key.toString());
            for (var fieldName : List.of("CRAFTING","SMELTING","BLASTING","SMOKING",
                    "CAMPFIRE_COOKING","SMITHING","BREWING")) {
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
                // Re-adding moves LinkedHashMultimap entries to the tail without changing byKey.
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
}
