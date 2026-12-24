package cn.craftismine.api;

import java.util.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;

/** Main thread only. Look up on demand, never retain across service changes. */
public interface CraftisMine {
    int VERSION = 2;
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
    /** DEFINITION: the stack equals the complete material + components of an enabled item definition. */
    enum Origin { DEFINITION }
    enum Trigger { ATTRIBUTE, PASSIVE, ACTIVE, HIT, SURVIVAL_SAVE, CONTINUOUS }
    enum Reason { ALLOWED, WARZONE, UNKNOWN, SERVICE_UNAVAILABLE, PROVIDER_ERROR, REENTRANT, OFFLINE }
    record Decision(Reason reason) {
        public boolean allowed() { return reason == Reason.ALLOWED; }
    }
    record Identity(String id, Origin origin) {}
    sealed interface Effect permits WearCue, HitCue {}
    record WearCue(int minFood) implements Effect {}
    record HitCue(int minDamage) implements Effect {}
    /**
     * A configured item. {@code material} is a namespaced vanilla item ID; {@code components}
     * is a JSON-like map of vanilla data components applied to that material. There is no
     * hidden identity field: recognition compares material and components with this definition.
     * {@code slot} and {@code effects} are optional CraftisMine behaviour metadata.
     */
    record Definition(String id, boolean enabled, String material,
                      Map<String, Object> components, Slot slot, List<Effect> effects) {
        public Definition {
            Objects.requireNonNull(id, "id");
            Objects.requireNonNull(material, "material");
            Objects.requireNonNull(components, "components");
            Objects.requireNonNull(slot, "slot");
            components = Collections.unmodifiableMap(new LinkedHashMap<>(components));
            effects = List.copyOf(effects);
        }
    }
}
