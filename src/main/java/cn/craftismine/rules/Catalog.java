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
        var recipesByIngredients = new HashMap<List<String>,List<Recipe>>();
        var brewingKeys = new HashSet<List<String>>();
        var smithingKeys = new HashSet<List<String>>();
        var cookingKeys = new HashSet<List<String>>();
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
                && validRecipe(r), d.id()+" duplicate/invalid recipe");
            if (r.mechanism()==null) {
                var sameIngredients = recipesByIngredients.computeIfAbsent(
                    r.ingredients().stream().sorted().toList(), ignored -> new ArrayList<>());
                for (var other : sameIngredients) {
                    require(!overlaps(r,other), d.id()+" recipe "+r.key()+" conflicts with "+other.key());
                }
                sameIngredients.add(r);
            } else if (r.mechanism() instanceof Brewing) {
                require(brewingKeys.add(List.of(r.ingredients().get(0),r.ingredients().get(1))),
                    d.id()+" duplicate brewing input/ingredient");
            } else if (r.mechanism() instanceof Smithing) {
                require(smithingKeys.add(List.copyOf(r.ingredients())), d.id()+" duplicate smithing inputs");
            } else if (r.mechanism() instanceof Cooking cooking) {
                require(cookingKeys.add(List.of(cooking.station().name(),r.ingredients().get(0))),
                    d.id()+" duplicate "+cooking.station()+" input recipe");
            }
            for (var i : r.ingredients()) {
                var ref = all.get(i);
                require(i.startsWith("minecraft:") ? i.matches("minecraft:[a-z0-9_]+")
                    && material.test(i.substring(10).toUpperCase(Locale.ROOT))
                    : ref!=null && ref!=d && (!d.enabled() || ref.enabled()), d.id()+" bad ingredient "+i);
            }
            if (r.mechanism() instanceof Brewing) {
                var bottle = r.ingredients().get(0);
                var bottleMaterial = bottle.startsWith("minecraft:")
                    ? bottle.substring(10).toUpperCase(Locale.ROOT) : all.get(bottle).material();
                require(potionMaterial(bottleMaterial), d.id()+" brewing input must be a potion material");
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
        if (r.count()<1 || r.count()>64) return false;
        if (r.mechanism()!=null) {
            if (r.shape()!=null) return false;
            return switch (r.mechanism()) {
                case Brewing ignored -> r.ingredients().size()==2;
                case Smithing ignored -> r.ingredients().size()==3;
                case Cooking cooking -> r.ingredients().size()==1
                    && Float.isFinite(cooking.experience()) && cooking.experience()>=0 && cooking.experience()<=1000
                    && cooking.time()>=1 && cooking.time()<=72000;
            };
        }
        if (r.ingredients().isEmpty() || r.ingredients().size()>9) return false;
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

    private static boolean potionMaterial(String material) {
        return material.equals("POTION") || material.equals("SPLASH_POTION") || material.equals("LINGERING_POTION");
    }

    // Called only for validated recipes with the same ingredient multiset.
    private static boolean overlaps(Recipe left, Recipe right) {
        if (!left.shaped() || !right.shaped()) return true;
        var a = ingredientGrid(left.shape());
        var b = ingredientGrid(right.shape());
        return a.equals(b) || a.equals(b.stream().map(List::reversed).toList());
    }

    // Ignore empty outer rows/columns; resolve symbols to item IDs before comparing.
    private static List<List<String>> ingredientGrid(Shape shape) {
        var pattern = shape.pattern();
        int top = 0, bottom = pattern.size()-1;
        while (pattern.get(top).chars().allMatch(c -> c==' ')) top++;
        while (pattern.get(bottom).chars().allMatch(c -> c==' ')) bottom--;
        int first = pattern.getFirst().length(), last = -1;
        for (int row=top;row<=bottom;row++) {
            for (int col=0;col<pattern.get(row).length();col++) {
                if (pattern.get(row).charAt(col)==' ') continue;
                first = Math.min(first,col);
                last = Math.max(last,col);
            }
        }
        var grid = new ArrayList<List<String>>();
        for (int row=top;row<=bottom;row++) {
            var cells = new ArrayList<String>();
            for (int col=first;col<=last;col++)
                cells.add(shape.ingredients().getOrDefault(pattern.get(row).charAt(col),""));
            grid.add(cells);
        }
        return grid;
    }

    private static void require(boolean ok,String reason) {
        if (!ok) throw new IllegalArgumentException(reason);
    }
}
