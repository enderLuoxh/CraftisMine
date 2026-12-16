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
        if (m.containsKey("recipe")) {
            var r = fields(m.get("recipe"),"key","ingredients");
            if (!(r.get("ingredients") instanceof List<?> parts)) throw new IllegalArgumentException("ingredients");
            recipe = Optional.of(new Recipe(string(r,"key"),parts.stream().map(String.class::cast).toList()));
        }
        return new Definition(string(m,"id"),number(m,"revision"),enabled,string(m,"material"),
            string(m,"display"),Slot.valueOf(string(m,"slot")),string(m,"java_model"),
            string(m,"bedrock_id"),recipe,effects);
    }
}
