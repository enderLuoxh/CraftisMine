package cn.craftismine.api;

import java.util.UUID;
import cn.craftismine.api.CraftisMine.Trigger;

/** Only DogServerCore owns this service. Never infer survival from an absent warzone. */
@FunctionalInterface
public interface DogContextProvider {
    enum Area { SURVIVAL, WARZONE, UNKNOWN }
    record Context(UUID player, UUID world, Area area, boolean warzoneSession) {}
    Context current(UUID player, UUID world, Trigger trigger);
}
