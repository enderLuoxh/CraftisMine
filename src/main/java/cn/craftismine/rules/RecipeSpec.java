package cn.craftismine.rules;

import java.util.*;

/**
 * Parsed, standalone recipe configuration. Recipe keys are resource-style IDs derived
 * from the path below the plugin's recipes directory (for example
 * {@code craftismine:crafting/alice_halo}). {@code RawSpec.components} is a predicate;
 * {@code Result.components} is a component patch applied to the result item template.
 */
public sealed interface RecipeSpec
        permits RecipeSpec.Shaped, RecipeSpec.Shapeless, RecipeSpec.Stonecutting,
                RecipeSpec.Cooking, RecipeSpec.Smithing, RecipeSpec.Brewing {
    String key();
    Result result();

    record RawSpec(String id, Map<String, Object> components) {
        public RawSpec {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(components, "components");
            components = Collections.unmodifiableMap(new LinkedHashMap<>(components));
        }
    }

    record Result(String id, int count, Map<String, Object> components) {
        public Result {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(components, "components");
            components = Collections.unmodifiableMap(new LinkedHashMap<>(components));
        }
    }

    record Shaped(String key, List<String> pattern, Map<Character, RawSpec> raw, Result result)
            implements RecipeSpec {
        public Shaped {
            pattern = List.copyOf(pattern);
            raw = Map.copyOf(raw);
        }
    }

    record Shapeless(String key, List<RawSpec> ingredients, Result result) implements RecipeSpec {
        public Shapeless { ingredients = List.copyOf(ingredients); }
    }

    record Stonecutting(String key, RawSpec ingredient, Result result) implements RecipeSpec {}

    enum CookingType { SMELTING, BLASTING, SMOKING, CAMPFIRE_COOKING }

    record Cooking(String key, CookingType type, RawSpec ingredient, Result result,
                   float experience, int time) implements RecipeSpec {}

    record Smithing(String key, RawSpec template, RawSpec base, RawSpec addition, Result result)
            implements RecipeSpec {}

    record Brewing(String key, RawSpec input, RawSpec reagent, Result result) implements RecipeSpec {}
}
