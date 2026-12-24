package cn.craftismine.paper;

import java.nio.file.*;
import java.util.*;
import java.io.*;
import org.yaml.snakeyaml.*;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import cn.craftismine.api.CraftisMine.*;

final class Config {
    static List<Definition> read(Path dir) throws IOException {
        var result = new ArrayList<Definition>();
        try (var files = Files.list(dir)) {
            for (var path : files.filter(p -> p.toString().endsWith(".yml")).sorted().toList()) {
                try (var in = Files.newBufferedReader(path)) {
                    var opts = new LoaderOptions();
                    opts.setAllowDuplicateKeys(false);
                    opts.setMaxAliasesForCollections(0);
                    var yaml = new Yaml(new SafeConstructor(opts));
                    result.add(parse(yaml.load(in)));
                } catch (RuntimeException ex) {
                    throw new IllegalArgumentException(path.getFileName()+" "+ex.getMessage(),ex);
                }
            }
        }
        if (result.isEmpty()) throw new IllegalArgumentException("no .yml files");
        return result;
    }

    private static Map<?,?> fields(Object o, String... valid) {
        if (!(o instanceof Map<?,?> m) || !Set.of(valid).containsAll(m.keySet()))
            throw new IllegalArgumentException("expected fields "+List.of(valid));
        return m;
    }
    private static String string(Map<?,?> map,String key) {
        if (map.get(key) instanceof String s && !s.isBlank()) return s;
        throw new IllegalArgumentException("expected string "+key);
    }
    private static int number(Map<?,?> map,String key) {
        if (map.get(key) instanceof Integer i) return i;
        throw new IllegalArgumentException("expected integer "+key);
    }
    private static Definition parse(Object obj) {
        var m = fields(obj,"schema","id","revision","enabled","material","display","slot",
            "java_model","bedrock_id","effects","recipe");
        if (number(m,"schema")!=1 || !(m.get("enabled") instanceof Boolean enabled)
            || !(m.get("effects") instanceof List<?> list))
            throw new IllegalArgumentException("schema 1, enabled boolean and effects list required");
        var effects = new ArrayList<Effect>();
        for (var o : list) {
            var e = fields(o,"type","threshold");
            int n = number(e,"threshold");
            effects.add(switch (string(e,"type")) {
                case "wear_cue" -> new WearCue(n);
                case "hit_cue" -> new HitCue(n);
                default -> throw new IllegalArgumentException("unknown effect");
            });
        }
        Optional<Recipe> recipe = Optional.empty();
        if (m.containsKey("recipe")) recipe = Optional.of(recipe(m.get("recipe")));
        return new Definition(string(m,"id"),number(m,"revision"),enabled,string(m,"material"),
            string(m,"display"),Slot.valueOf(string(m,"slot")),string(m,"java_model"),
            string(m,"bedrock_id"),recipe,effects);
    }

    private static Recipe recipe(Object obj) {
        var r = fields(obj,"key","type","ingredients","pattern","count",
            "input","ingredient","template","base","addition","experience","time");
        var key = string(r,"key");
        var count = r.containsKey("count") ? number(r,"count") : 1;
        if (count<1 || count>64) throw new IllegalArgumentException("recipe count must be 1..64");
        var type = r.containsKey("type") ? string(r,"type") : "shapeless";
        return switch (type) {
            case "shapeless" -> {
                only(r,"key","type","ingredients","count");
                yield new Recipe(key,strings(r.get("ingredients"),"ingredients"),null,count);
            }
            case "shaped" -> shapedRecipe(r,key,count);
            case "brewing" -> {
                only(r,"key","type","input","ingredient","count");
                yield Recipe.brewing(key,string(r,"input"),string(r,"ingredient"),count);
            }
            case "smithing" -> {
                only(r,"key","type","template","base","addition","count");
                yield Recipe.smithing(key,string(r,"template"),string(r,"base"),string(r,"addition"),count);
            }
            case "smelting", "furnace" -> cookingRecipe(r,key,count,CookingStation.FURNACE,200);
            case "blasting", "blast_furnace" -> cookingRecipe(r,key,count,CookingStation.BLAST_FURNACE,200);
            case "smoking", "smoker" -> cookingRecipe(r,key,count,CookingStation.SMOKER,200);
            case "campfire" -> cookingRecipe(r,key,count,CookingStation.CAMPFIRE,600);
            default -> throw new IllegalArgumentException(
                "recipe type must be shapeless, shaped, brewing, smithing, smelting, blasting, smoking or campfire");
        };
    }

    private static Recipe shapedRecipe(Map<?,?> r, String key, int count) {
        only(r,"key","type","ingredients","pattern","count");
        if (!(r.get("pattern") instanceof List<?> rawPattern)) throw new IllegalArgumentException("shaped recipe requires pattern list");
        if (!(r.get("ingredients") instanceof Map<?,?> rawKeys)) throw new IllegalArgumentException("shaped recipe requires ingredients map");
        var pattern = new ArrayList<String>();
        for (var row : rawPattern)
            if (row instanceof String s) pattern.add(s);
            else throw new IllegalArgumentException("pattern entries must be strings");
        if (pattern.isEmpty() || pattern.size()>3) throw new IllegalArgumentException("pattern must have 1..3 rows");
        int width = pattern.getFirst().length();
        if (width<1 || width>3) throw new IllegalArgumentException("pattern rows must be 1..3 characters wide");
        for (var row : pattern)
            if (row.length()!=width) throw new IllegalArgumentException("pattern must be rectangular");
        var keys = new LinkedHashMap<Character,String>();
        for (var entry : rawKeys.entrySet()) {
            if (!(entry.getKey() instanceof String symbol) || symbol.length()!=1 || symbol.charAt(0)==' ' || symbol.charAt(0)=='\t')
                throw new IllegalArgumentException("ingredient keys must be one non-space character");
            if (!(entry.getValue() instanceof String ref) || ref.isBlank())
                throw new IllegalArgumentException("ingredient "+symbol+" must be a non-blank item reference");
            keys.put(symbol.charAt(0),ref);
        }
        return Recipe.shaped(key,pattern,keys,count);
    }

    private static Recipe cookingRecipe(Map<?,?> r, String key, int count,
                                        CookingStation station, int defaultTime) {
        only(r,"key","type","input","count","experience","time");
        double experience = r.containsKey("experience") ? decimal(r,"experience") : 0.0;
        if (!Double.isFinite(experience) || experience<0.0 || experience>1000.0)
            throw new IllegalArgumentException("recipe experience must be between 0 and 1000");
        int time = r.containsKey("time") ? number(r,"time") : defaultTime;
        if (time<1 || time>72000) throw new IllegalArgumentException("recipe time must be between 1 and 72000 ticks");
        return Recipe.cooking(key,station,string(r,"input"),count,(float)experience,time);
    }

    private static void only(Map<?,?> map, String... allowed) {
        if (!Set.of(allowed).containsAll(map.keySet()))
            throw new IllegalArgumentException("unexpected recipe fields "+map.keySet());
    }

    private static double decimal(Map<?,?> map, String key) {
        if (map.get(key) instanceof Number n && Double.isFinite(n.doubleValue())) return n.doubleValue();
        throw new IllegalArgumentException("expected number "+key);
    }

    private static List<String> strings(Object value, String label) {
        if (!(value instanceof List<?> raw)) throw new IllegalArgumentException(label+" must be a list");
        var result = new ArrayList<String>();
        for (var item : raw) {
            if (!(item instanceof String s) || s.isBlank()) throw new IllegalArgumentException(label+" entries must be non-blank strings");
            result.add(s);
        }
        return result;
    }
}
