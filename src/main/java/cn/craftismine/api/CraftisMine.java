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
    record Recipe(String key, List<String> ingredients) {
        public Recipe { ingredients = List.copyOf(ingredients); }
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
