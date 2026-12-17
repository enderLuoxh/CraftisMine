package cn.craftismine.rules;

import cn.craftismine.api.CraftisMine.*;
import java.util.*;
import java.util.function.*;

public final class Catalog {
    private Map<String,Definition> snapshot = Map.of();
    public Map<String,Definition> current() { return snapshot; }

    public Map<String,Definition> validate(Collection<Definition> input, Predicate<String> material) {
        var all = new TreeMap<String,Definition>();
        var keys = new HashSet<String>();
        var shapes = new HashSet<List<String>>();
        var models = new HashMap<String,String>();
        var pairs = new HashMap<String,String>();
        for (var d : input) {
            require(d.id().matches("craftismine:[a-z0-9_./-]+") && d.revision() > 0
                && all.putIfAbsent(d.id(), d) == null, d.id()+" invalid or duplicate id/revision");
            require(material.test(d.material()) && !d.display().isBlank(), d.id()+" material/display");
            require(d.javaModel().matches("[a-z0-9_.-]+:[a-z0-9_./-]+")
                && d.bedrockId().matches("[a-z0-9_]+:[a-z0-9_]+"), d.id()+" model/id");
            var model = d.material()+"/"+d.javaModel();
            require(models.putIfAbsent(model,d.bedrockId()) == null
                && pairs.putIfAbsent(d.bedrockId(),model) == null, d.id()+" duplicate asset pairing");
            require(d.effects().size() <= 1, d.id()+" one effect maximum");
            for (var e : d.effects()) {
                boolean valid = switch (e) {
                    case WearCue w -> d.slot()!=Slot.NONE && d.slot()!=Slot.HAND && d.slot()!=Slot.OFF_HAND
                        && w.minFood()>=0 && w.minFood()<=20;
                    case HitCue h -> d.slot()==Slot.HAND && h.minDamage()>=1 && h.minDamage()<=100;
                };
                require(valid,d.id()+" slot/threshold");
            }
        }
        for (var d : all.values()) d.recipe().ifPresent(r -> {
            require(r.key().matches("craftismine:[a-z0-9_./-]+") && keys.add(r.key())
                && validRecipe(r)
                && shapes.add(r.ingredients().stream().sorted().toList()), d.id()+" duplicate/invalid recipe");
            for (var i : r.ingredients()) {
                var ref = all.get(i);
                require(i.startsWith("minecraft:") ? i.matches("minecraft:[a-z0-9_]+")
                    && material.test(i.substring(10).toUpperCase(Locale.ROOT))
                    : ref!=null && ref!=d && (!d.enabled() || ref.enabled()), d.id()+" bad ingredient "+i);
            }
        });
        var result = new TreeMap<String,Definition>();
        all.forEach((id,d) -> { if (d.enabled()) result.put(id,d); });
        return Collections.unmodifiableMap(result);
    }

    public void reload(Collection<Definition> input, Predicate<String> material,
                       Consumer<Map<String,Definition>> install) {
        var next = validate(input,material);
        install.accept(next);
        snapshot = next;
    }

    private static boolean validRecipe(Recipe r) {
        if (r.count()<1 || r.count()>64 || r.ingredients().isEmpty() || r.ingredients().size()>9) return false;
        if (r.shape()==null) return true;
        var pattern = r.shape().pattern();
        if (pattern.isEmpty() || pattern.size()>3) return false;
        int width = pattern.get(0).length();
        if (width<1 || width>3) return false;
        var used = new HashSet<Character>();
        var flat = new ArrayList<String>();
        for (var row : pattern) {
            if (row.length()!=width) return false;
            for (int i=0;i<row.length();i++) {
                char symbol = row.charAt(i);
                if (symbol==' ') continue;
                if (Character.isWhitespace(symbol)) return false;
                var ref = r.shape().ingredients().get(symbol);
                if (ref==null || ref.isBlank()) return false;
                used.add(symbol);
                flat.add(ref);
            }
        }
        return used.equals(r.shape().ingredients().keySet()) && flat.equals(r.ingredients());
    }

    private static void require(boolean ok,String reason) {
        if (!ok) throw new IllegalArgumentException(reason);
    }
}
