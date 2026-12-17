package cn.craftismine.api;

import java.util.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Main thread only. Look up on demand, never retain across service changes. */
public interface CraftisMine {
    int VERSION = 1;
    int version();
    Map<String, Definition> definitions();
    default Optional<Definition> find(String id) {
        return Optional.ofNullable(definitions().get(id));
    }
    Optional<ItemStack> create(String id);
    Optional<Identity> identify(ItemStack stack);
    Decision policy(Player player, Trigger trigger);
    /** Invalidate immediately. Re-evaluation happens after the transition. */
    void refresh(UUID player);

    enum Slot { NONE, HEAD, CHEST, LEGS, FEET, HAND, OFF_HAND }
    enum Origin { PDC, LEGACY }
    enum Trigger { ATTRIBUTE, PASSIVE, ACTIVE, HIT, SURVIVAL_SAVE, CONTINUOUS }
    enum Reason { ALLOWED, WARZONE, UNKNOWN, SERVICE_UNAVAILABLE, PROVIDER_ERROR, REENTRANT, OFFLINE }
    record Decision(Reason reason) {
        public boolean allowed() { return reason == Reason.ALLOWED; }
    }
    record Identity(String id, Origin origin, int revision) {}
    /**
     * A recipe owned by this plugin. {@code ingredients} holds exact item references
     * ({@code minecraft:<material>} or a custom item ID), row-major and with empty cells
     * omitted for shaped recipes; duplicates represent repeated ingredients.
     * {@code shape == null} means shapeless. {@code count} is the result stack size.
     */
    record Recipe(String key, List<String> ingredients, Shape shape, int count) {
        public Recipe {
            ingredients = List.copyOf(ingredients);
        }
        /** Backward-compatible shapeless, single-result constructor. */
        public Recipe(String key, List<String> ingredients) {
            this(key, ingredients, null, 1);
        }
        public boolean shaped() { return shape != null; }
        /** Flattens a shaped pattern row-major and resolves each non-space cell through {@code keys}. */
        public static Recipe shaped(String key, List<String> pattern, Map<Character, String> keys, int count) {
            Objects.requireNonNull(pattern, "pattern");
            Objects.requireNonNull(keys, "keys");
            var flat = new ArrayList<String>();
            for (var row : pattern) {
                if (row == null) throw new IllegalArgumentException("pattern row is null");
                for (int i = 0; i < row.length(); i++) {
                    char symbol = row.charAt(i);
                    if (symbol == ' ') continue;
                    var ref = keys.get(symbol);
                    if (ref == null) throw new IllegalArgumentException("pattern symbol " + symbol + " has no ingredient");
                    flat.add(ref);
                }
            }
            return new Recipe(key, flat, new Shape(pattern, keys), count);
        }
    }
    /** Shaped pattern rows (1–3 rows of equal width) and their single-character ingredient keys. */
    record Shape(List<String> pattern, Map<Character, String> ingredients) {
        public Shape {
            pattern = List.copyOf(pattern);
            ingredients = Map.copyOf(ingredients);
        }
    }
    sealed interface Effect permits WearCue, HitCue {}
    record WearCue(int minFood) implements Effect {}
    record HitCue(int minDamage) implements Effect {}
    record Definition(String id, int revision, boolean enabled, String material, String display,
                      Slot slot, String javaModel, String bedrockId,
                      Optional<Recipe> recipe, List<Effect> effects) {
        public Definition { effects = List.copyOf(effects); }
    }
}
