package cn.craftismine.rules;

import cn.craftismine.api.CraftisMine.*;
import java.util.*;
import java.util.function.*;

/** Validates item definitions. Recipes are standalone and live in {@link RecipeSpec}. */
public final class Catalog {
    private Map<String,Definition> snapshot = Map.of();

    public Map<String,Definition> current() { return snapshot; }

    public Map<String,Definition> validate(Collection<Definition> input, Predicate<String> material) {
        var all = new TreeMap<String,Definition>();
        var stacks = new HashMap<String,String>();
        for (var d : input) {
            require(d.id().matches("craftismine:[a-z0-9_./-]+")
                && all.putIfAbsent(d.id(), d) == null, d.id()+" invalid or duplicate id");
            require(material.test(d.material()), d.id()+" material");
            require(stacks.putIfAbsent(d.material()+"\u0000"+d.components(), d.id()) == null,
                d.id()+" duplicate material/components");
            require(d.effects().size() <= 1, d.id()+" one effect maximum");
            for (var e : d.effects()) {
                boolean valid = switch (e) {
                    case WearCue w -> d.slot()!=Slot.NONE && d.slot()!=Slot.HAND && d.slot()!=Slot.OFF_HAND
                        && w.minFood()>=0 && w.minFood()<=20;
                    case HitCue h -> d.slot()==Slot.HAND && h.minDamage()>=1 && h.minDamage()<=100;
                };
                require(valid, d.id()+" slot/threshold");
            }
        }
        var result = new TreeMap<String,Definition>();
        all.forEach((id,d) -> { if (d.enabled()) result.put(id,d); });
        return Collections.unmodifiableMap(result);
    }

    /** Replace the active snapshot without exposing the mutable map. */
    public void install(Map<String,Definition> definitions) {
        snapshot = Collections.unmodifiableMap(new TreeMap<>(definitions));
    }

    public void reload(Collection<Definition> input, Predicate<String> material,
                       Consumer<Map<String,Definition>> install) {
        var next = validate(input, material);
        install.accept(next);
        snapshot = next;
    }

    private static void require(boolean ok, String reason) {
        if (!ok) throw new IllegalArgumentException(reason);
    }
}
