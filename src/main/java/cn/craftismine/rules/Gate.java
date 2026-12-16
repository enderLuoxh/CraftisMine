package cn.craftismine.rules;

import java.util.*;
import java.util.function.Supplier;
import cn.craftismine.api.DogContextProvider;
import cn.craftismine.api.DogContextProvider.*;
import cn.craftismine.api.CraftisMine.*;

/** One live decision per use. No positive cache. */
public final class Gate {
    private final Supplier<DogContextProvider> lookup;
    private boolean querying;
    private boolean recursion;

    public Gate(Supplier<DogContextProvider> lookup) { this.lookup = lookup; }

    public Decision check(UUID player, UUID world, Trigger trigger) {
        if (querying) {
            recursion = true;
            return new Decision(Reason.REENTRANT);
        }
        querying = true;
        recursion = false;
        try {
            var provider = lookup.get();
            if (provider == null) return new Decision(Reason.SERVICE_UNAVAILABLE);
            var c = provider.current(player, world, Objects.requireNonNull(trigger));
            if (recursion) return new Decision(Reason.REENTRANT);
            if (provider != lookup.get()) return new Decision(Reason.SERVICE_UNAVAILABLE);
            if (c == null || !player.equals(c.player()) || !world.equals(c.world()))
                return new Decision(Reason.UNKNOWN);
            if (c.warzoneSession() || c.area() == Area.WARZONE) return new Decision(Reason.WARZONE);
            return new Decision(c.area() == Area.SURVIVAL ? Reason.ALLOWED : Reason.UNKNOWN);
        } catch (Exception | LinkageError failure) {
            return new Decision(Reason.PROVIDER_ERROR);
        } finally {
            querying = false;
        }
    }
}
