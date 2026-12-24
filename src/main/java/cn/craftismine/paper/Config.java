package cn.craftismine.paper;

import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.io.*;
import org.yaml.snakeyaml.*;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import cn.craftismine.api.CraftisMine.*;
import cn.craftismine.rules.RecipeSpec;
import cn.craftismine.rules.RecipeSpec.*;

/** Reads the separated items/ and recipes/{crafting,stonecutting,furnace,smithing,brewing} trees. */
final class Config {
    private Config() {}

    static List<Definition> read(Path dir) throws IOException { return readItems(dir); }

    static List<Definition> readItems(Path dir) throws IOException {
        if (!Files.exists(dir)) throw new IOException("items directory does not exist: "+dir);
        var result = new ArrayList<Definition>();
        try (var files = Files.walk(dir)) {
            for (var path : files.filter(Files::isRegularFile).sorted().toList()) {
                var relative = dir.relativize(path).toString().replace('\\','/');
                if (relative.startsWith(".")) continue;
                if (!relative.endsWith(".yml") && !relative.endsWith(".yaml")) continue;
                try {
                    int dot = relative.lastIndexOf('.');
                    var id = "craftismine:"+relative.substring(0,dot);
                    require(id.matches("craftismine:[a-z0-9_./-]+"), "invalid item id "+id);
                    result.add(parseItem(id, load(path)));
                } catch (RuntimeException ex) {
                    throw new IllegalArgumentException(relative+" "+ex.getMessage(), ex);
                }
            }
        }
        return result;
    }

    static List<RecipeSpec> readRecipes(Path root) throws IOException {
        if (!Files.exists(root)) return List.of();
        var result = new ArrayList<RecipeSpec>();
        try (var paths = Files.walk(root)) {
            for (var path : paths.filter(Files::isRegularFile).sorted().toList()) {
                var relative = root.relativize(path).toString().replace('\\','/');
                if (!relative.endsWith(".json")) continue;
                try {
                    result.add(parseRecipe(relative, load(path)));
                } catch (RuntimeException ex) {
                    throw new IllegalArgumentException(relative+" "+ex.getMessage(), ex);
                }
            }
        }
        return result;
    }

    static List<Drops.Rule> readDrops(Path root) throws IOException {
        if (!Files.exists(root)) return List.of();
        var result = new ArrayList<Drops.Rule>();
        try (var paths = Files.walk(root)) {
            for (var path : paths.filter(Files::isRegularFile).sorted().toList()) {
                var relative = root.relativize(path).toString().replace('\\','/');
                if (!relative.endsWith(".yml") && !relative.endsWith(".yaml")) continue;
                try {
                    result.add(parseDropRule(load(path)));
                } catch (RuntimeException ex) {
                    throw new IllegalArgumentException(relative+" "+ex.getMessage(), ex);
                }
            }
        }
        return result;
    }

    private static Drops.Rule parseDropRule(Object value) {
        var m = object(value, "drop rule");
        fields(m, "entity", "drops");
        var entity = string(m, "entity");
        require(entity.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"), "bad entity id "+entity);
        if (!(m.get("drops") instanceof List<?> list) || list.isEmpty())
            throw new IllegalArgumentException("drops must be a non-empty list");
        var drops = new ArrayList<Drops.DropSpec>();
        for (var o : list) {
            var e = object(o, "drop");
            fields(e, "id", "chance", "unenchanted_chance", "enchanted_chance",
                "enchantment", "count", "only_player_kill");
            var id = string(e, "id");
            require(id.matches("craftismine:[a-z0-9_./-]+"), "drop id must be a craftismine item: "+id);
            boolean hasChance = e.containsKey("chance"), hasUnenchanted = e.containsKey("unenchanted_chance");
            if (hasChance && hasUnenchanted)
                throw new IllegalArgumentException("use either chance or unenchanted_chance, not both");
            double unenchanted = hasChance ? decimal(e.get("chance"), "chance")
                : hasUnenchanted ? decimal(e.get("unenchanted_chance"), "unenchanted_chance") : 1.0;
            if (!Double.isFinite(unenchanted) || unenchanted < 0.0 || unenchanted > 1.0)
                throw new IllegalArgumentException("unenchanted_chance must be between 0 and 1");
            Drops.LevelBasedValue enchanted = e.containsKey("enchanted_chance")
                ? levelValue(e.get("enchanted_chance")) : null;
            if (enchanted != null && !hasChance && !hasUnenchanted)
                throw new IllegalArgumentException("enchanted_chance requires unenchanted_chance or chance");
            if (e.containsKey("enchantment") && !string(e, "enchantment").equals("minecraft:looting"))
                throw new IllegalArgumentException("only enchantment minecraft:looting is supported");
            int count = e.containsKey("count") ? positiveInt(e.get("count"), "count") : 1;
            if (count < 1 || count > 64)
                throw new IllegalArgumentException("drop count must be 1..64");
            boolean onlyPlayerKill = e.containsKey("only_player_kill") && bool(e, "only_player_kill");
            drops.add(new Drops.DropSpec(id, unenchanted, enchanted, count, onlyPlayerKill));
        }
        return new Drops.Rule(entity, drops);
    }

    /** Vanilla LevelBasedValue JSON/YAML shape used by random_chance_with_enchanted_bonus.enchanted_chance. */
    private static Drops.LevelBasedValue levelValue(Object value) {
        if (value instanceof Number n) {
            double number = n.doubleValue();
            require(Double.isFinite(number), "enchanted_chance number must be finite");
            return new Drops.ConstantValue(number);
        }
        var m = object(value, "enchanted_chance");
        var type = string(m, "type");
        if (type.startsWith("minecraft:")) type = type.substring("minecraft:".length());
        return switch (type) {
            case "constant" -> {
                fields(m, "type", "value");
                yield new Drops.ConstantValue(decimal(m.get("value"), "value"));
            }
            case "linear" -> {
                fields(m, "type", "base", "per_level_above_first");
                yield new Drops.LinearValue(decimal(m.get("base"), "base"),
                    decimal(m.get("per_level_above_first"), "per_level_above_first"));
            }
            case "lookup" -> {
                fields(m, "type", "values", "fallback");
                if (!(m.get("values") instanceof List<?> raw) || raw.isEmpty())
                    throw new IllegalArgumentException("lookup values must be a non-empty list");
                var values = new ArrayList<Double>();
                for (var rawValue : raw) values.add(decimal(rawValue, "lookup values"));
                yield new Drops.LookupValue(values, levelValue(m.get("fallback")));
            }
            case "clamped" -> {
                fields(m, "type", "value", "min", "max");
                double min = decimal(m.get("min"), "min"), max = decimal(m.get("max"), "max");
                require(min <= max, "clamped min must not exceed max");
                yield new Drops.ClampedValue(levelValue(m.get("value")), min, max);
            }
            case "exponent" -> {
                fields(m, "type", "base", "power");
                yield new Drops.ExponentValue(levelValue(m.get("base")), levelValue(m.get("power")));
            }
            case "levels_squared" -> {
                fields(m, "type", "added");
                yield new Drops.LevelsSquaredValue(decimal(m.get("added"), "added"));
            }
            case "fraction" -> {
                fields(m, "type", "numerator", "denominator");
                yield new Drops.FractionValue(levelValue(m.get("numerator")), levelValue(m.get("denominator")));
            }
            default -> throw new IllegalArgumentException("unknown enchanted_chance type "+type);
        };
    }

    private static Object load(Path path) throws IOException {
        try (var in = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
            var opts = new LoaderOptions();
            opts.setAllowDuplicateKeys(false);
            opts.setMaxAliasesForCollections(0);
            var yaml = new Yaml(new SafeConstructor(opts));
            return yaml.load(in);
        }
    }

    private static Definition parseItem(String id, Object value) {
        var m = object(value, "item");
        fields(m, "material", "enabled", "slot", "components", "effects");
        var material = string(m, "material");
        boolean enabled = !m.containsKey("enabled") || bool(m, "enabled");
        var components = m.containsKey("components") ? componentMap(m.get("components"), "components") : Map.<String,Object>of();
        var slot = m.containsKey("slot") ? Slot.valueOf(string(m, "slot")) : defaultSlot(material);
        var effects = m.containsKey("effects") ? effects(m.get("effects")) : List.<Effect>of();
        return new Definition(id, enabled, material, components, slot, effects);
    }

    private static Slot defaultSlot(String material) {
        if (!material.startsWith("minecraft:")) return Slot.NONE;
        var name = material.substring(10).toUpperCase(Locale.ROOT);
        if (name.endsWith("_HELMET") || name.endsWith("_HEAD") || name.equals("CARVED_PUMPKIN")
            || name.equals("PLAYER_HEAD") || name.equals("SKELETON_SKULL")) return Slot.HEAD;
        if (name.endsWith("_CHESTPLATE") || name.equals("ELYTRA")) return Slot.CHEST;
        if (name.endsWith("_LEGGINGS")) return Slot.LEGS;
        if (name.endsWith("_BOOTS")) return Slot.FEET;
        return Slot.NONE;
    }

    private static List<Effect> effects(Object value) {
        if (!(value instanceof List<?> raw)) throw new IllegalArgumentException("effects must be a list");
        var result = new ArrayList<Effect>();
        for (var o : raw) {
            var e = object(o, "effect");
            fields(e, "type", "threshold");
            int n = integer(e, "threshold");
            result.add(switch (string(e, "type")) {
                case "wear_cue" -> new WearCue(n);
                case "hit_cue" -> new HitCue(n);
                default -> throw new IllegalArgumentException("unknown effect");
            });
        }
        return result;
    }

    private static RecipeSpec parseRecipe(String relative, Object value) {
        var m = object(value, "recipe");
        var type = string(m, "type");
        var dot = relative.lastIndexOf('.');
        var noExt = relative.substring(0, dot);
        var parts = noExt.split("/");
        if (parts.length < 2) throw new IllegalArgumentException("recipe must be inside a category folder");
        var category = parts[0];
        require(noExt.matches("[a-z0-9_./-]+"), "invalid recipe path");
        var key = "craftismine:"+noExt;
        return switch (type) {
            case "minecraft:crafting_shaped" -> shaped(key, category, m);
            case "minecraft:crafting_shapeless" -> shapeless(key, category, m);
            case "minecraft:stonecutting" -> stonecutting(key, category, m);
            case "minecraft:smelting" -> cooking(key, category, m, CookingType.SMELTING, 200);
            case "minecraft:blasting" -> cooking(key, category, m, CookingType.BLASTING, 200);
            case "minecraft:smoking" -> cooking(key, category, m, CookingType.SMOKING, 200);
            case "minecraft:campfire_cooking" -> cooking(key, category, m, CookingType.CAMPFIRE_COOKING, 600);
            case "minecraft:smithing_transform" -> smithing(key, category, m);
            case "minecraft:brewing" -> brewing(key, category, m);
            default -> throw new IllegalArgumentException("unsupported recipe type "+type);
        };
    }

    private static RecipeSpec shaped(String key, String category, Map<String,Object> m) {
        requireCategory(category, "crafting");
        fields(m, "type", "raw", "pattern", "result", "group", "category", "show_notification");
        var raw = raw(m);
        if (!(m.get("pattern") instanceof List<?> list) || list.isEmpty() || list.size() > 3)
            throw new IllegalArgumentException("pattern must have 1..3 rows");
        var pattern = new ArrayList<String>();
        for (var row : list) {
            if (!(row instanceof String s)) throw new IllegalArgumentException("pattern entries must be strings");
            pattern.add(s);
        }
        int width = pattern.getFirst().length();
        if (width < 1 || width > 3) throw new IllegalArgumentException("pattern rows must be 1..3 characters wide");
        var used = new HashSet<Character>();
        for (var row : pattern) {
            if (row.length() != width) throw new IllegalArgumentException("pattern must be rectangular");
            for (int i=0;i<row.length();i++) {
                char c = row.charAt(i);
                if (c==' ') continue;
                require(raw.containsKey(c), "pattern symbol "+c+" has no raw entry");
                used.add(c);
            }
        }
        require(used.equals(raw.keySet()), "every raw key must be used by pattern");
        return new Shaped(key, pattern, raw, result(m.get("result")));
    }

    private static RecipeSpec shapeless(String key, String category, Map<String,Object> m) {
        requireCategory(category, "crafting");
        fields(m, "type", "raw", "ingredients", "result", "group", "category", "show_notification");
        var raw = raw(m);
        if (!(m.get("ingredients") instanceof List<?> list) || list.isEmpty() || list.size() > 9)
            throw new IllegalArgumentException("ingredients must have 1..9 raw keys");
        var used = new HashSet<Character>();
        var ingredients = new ArrayList<RawSpec>();
        for (var entry : list) {
            char c = rawKey(entry, "ingredients entry");
            require(raw.containsKey(c), "ingredients symbol "+c+" has no raw entry");
            used.add(c);
            ingredients.add(raw.get(c));
        }
        require(used.equals(raw.keySet()), "every raw key must be used by ingredients");
        return new Shapeless(key, ingredients, result(m.get("result")));
    }

    private static RecipeSpec stonecutting(String key, String category, Map<String,Object> m) {
        requireCategory(category, "stonecutting");
        fields(m, "type", "raw", "ingredient", "result", "group", "category", "show_notification");
        var raw = raw(m);
        char c = rawKey(m.get("ingredient"), "ingredient");
        require(raw.size() == 1 && raw.containsKey(c), "ingredient must reference the only raw key");
        return new Stonecutting(key, raw.get(c), result(m.get("result")));
    }

    private static RecipeSpec cooking(String key, String category, Map<String,Object> m,
                                      CookingType type, int defaultTime) {
        requireCategory(category, "furnace");
        fields(m, "type", "raw", "ingredient", "result", "experience", "cookingtime",
            "group", "category", "show_notification");
        var raw = raw(m);
        char c = rawKey(m.get("ingredient"), "ingredient");
        require(raw.size() == 1 && raw.containsKey(c), "ingredient must reference the only raw key");
        double experience = m.containsKey("experience") ? decimal(m.get("experience"), "experience") : 0.0;
        if (!Double.isFinite(experience) || experience < 0.0 || experience > 1000.0)
            throw new IllegalArgumentException("experience must be between 0 and 1000");
        int time = m.containsKey("cookingtime") ? positiveInt(m.get("cookingtime"), "cookingtime") : defaultTime;
        if (time < 1 || time > 72000) throw new IllegalArgumentException("cookingtime must be 1..72000");
        return new Cooking(key, type, raw.get(c), result(m.get("result")), (float) experience, time);
    }

    private static RecipeSpec smithing(String key, String category, Map<String,Object> m) {
        requireCategory(category, "smithing");
        fields(m, "type", "raw", "template", "base", "addition", "result", "group", "category", "show_notification");
        var raw = raw(m);
        char template = rawKey(m.get("template"), "template");
        char base = rawKey(m.get("base"), "base");
        char addition = rawKey(m.get("addition"), "addition");
        var used = Set.of(template, base, addition);
        require(used.equals(raw.keySet()) && raw.size() == used.size(),
            "template/base/addition must reference the three raw keys");
        return new Smithing(key, raw.get(template), raw.get(base), raw.get(addition), result(m.get("result")));
    }

    private static RecipeSpec brewing(String key, String category, Map<String,Object> m) {
        requireCategory(category, "brewing");
        fields(m, "type", "raw", "input", "reagent", "output", "group", "category", "show_notification");
        var raw = raw(m);
        char input = rawKey(m.get("input"), "input");
        char reagent = rawKey(m.get("reagent"), "reagent");
        var used = Set.of(input, reagent);
        require(used.equals(raw.keySet()) && raw.size() == used.size(),
            "input/reagent must reference the two raw keys");
        require(!m.containsKey("result"), "brewing uses output, not result");
        return new Brewing(key, raw.get(input), raw.get(reagent), result(m.get("output")));
    }

    private static Map<Character,RawSpec> raw(Map<String,Object> m) {
        if (!(m.get("raw") instanceof List<?> list) || list.isEmpty())
            throw new IllegalArgumentException("raw must be a non-empty list");
        var result = new LinkedHashMap<Character,RawSpec>();
        for (var o : list) {
            var item = object(o, "raw entry");
            fields(item, "key", "id", "components");
            char key = rawKey(item.get("key"), "raw.key");
            var id = string(item, "id");
            require(id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"), "bad raw id "+id);
            var components = item.containsKey("components")
                ? componentMap(item.get("components"), "raw.components") : Map.<String,Object>of();
            require(result.put(key, new RawSpec(id, components)) == null, "duplicate raw key "+key);
        }
        return result;
    }

    private static Result result(Object value) {
        if (value instanceof String s) {
            require(s.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"), "bad result id "+s);
            return new Result(s, 1, Map.of());
        }
        var m = object(value, "result");
        fields(m, "id", "count", "components");
        var id = string(m, "id");
        require(id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"), "bad result id "+id);
        int count = m.containsKey("count") ? positiveInt(m.get("count"), "count") : 1;
        if (count < 1 || count > 64) throw new IllegalArgumentException("count must be 1..64");
        var components = m.containsKey("components") ? componentMap(m.get("components"), "result.components") : Map.<String,Object>of();
        return new Result(id, count, components);
    }

    private static void requireCategory(String category, String expected) {
        require(category.equals(expected), "type does not belong in recipes/"+category);
    }

    private static Map<String,Object> componentMap(Object value, String label) {
        var map = object(value, label);
        for (var key : map.keySet()) {
            require(key.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"), label+" has invalid component key "+key);
        }
        return map;
    }

    private static char rawKey(Object value, String label) {
        if (!(value instanceof String s) || s.length() != 1 || s.charAt(0) == ' ' || Character.isWhitespace(s.charAt(0)))
            throw new IllegalArgumentException(label+" must be one non-space character");
        return s.charAt(0);
    }

    private static Map<String,Object> object(Object value, String label) {
        if (!(value instanceof Map<?,?> raw)) throw new IllegalArgumentException(label+" must be an object");
        var result = new LinkedHashMap<String,Object>();
        for (var entry : raw.entrySet()) {
            if (!(entry.getKey() instanceof String key)) throw new IllegalArgumentException(label+" keys must be strings");
            result.put(key, copy(entry.getValue()));
        }
        return result;
    }

    private static Object copy(Object value) {
        if (value instanceof Map<?,?> map) return object(map, "nested object");
        if (value instanceof List<?> list) {
            var out = new ArrayList<Object>();
            for (var item : list) out.add(copy(item));
            return out;
        }
        if (value == null || value instanceof String || value instanceof Number || value instanceof Boolean) return value;
        throw new IllegalArgumentException("unsupported config value "+value.getClass().getSimpleName());
    }

    private static void fields(Map<String,Object> map, String... allowed) {
        var allow = Set.of(allowed);
        for (var key : map.keySet()) {
            if (key.startsWith("_")) continue;
            require(allow.contains(key), "unexpected field "+key);
        }
    }

    private static String string(Map<String,Object> map, String key) {
        if (map.get(key) instanceof String s && !s.isBlank()) return s;
        throw new IllegalArgumentException("expected string "+key);
    }

    private static boolean bool(Map<String,Object> map, String key) {
        if (map.get(key) instanceof Boolean b) return b;
        throw new IllegalArgumentException("expected boolean "+key);
    }

    private static double decimal(Object value, String label) {
        if (value instanceof Number n && Double.isFinite(n.doubleValue())) return n.doubleValue();
        throw new IllegalArgumentException("expected number "+label);
    }

    private static int integer(Map<String,Object> map, String key) {
        return positiveIntAllowZero(map.get(key), key);
    }

    private static int positiveInt(Object value, String label) {
        if (!(value instanceof Number n) || !Double.isFinite(n.doubleValue())
            || n.doubleValue() != Math.rint(n.doubleValue())) throw new IllegalArgumentException("expected integer "+label);
        return Math.toIntExact(n.longValue());
    }

    private static int positiveIntAllowZero(Object value, String label) {
        return positiveInt(value, label);
    }

    private static void require(boolean ok, String reason) {
        if (!ok) throw new IllegalArgumentException(reason);
    }
}
