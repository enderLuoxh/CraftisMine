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
        var r = fields(obj,"key","type","ingredients","pattern","count");
        var key = string(r,"key");
        var count = r.containsKey("count") ? number(r,"count") : 1;
        if (count<1 || count>64) throw new IllegalArgumentException("recipe count must be 1..64");
        var type = r.containsKey("type") ? string(r,"type") : "shapeless";
        if ("shapeless".equals(type)) {
            if (r.containsKey("pattern")) throw new IllegalArgumentException("shapeless recipe cannot have pattern");
            return new Recipe(key,strings(r.get("ingredients"),"ingredients"),null,count);
        }
        if (!"shaped".equals(type)) throw new IllegalArgumentException("recipe type must be shapeless or shaped");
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
