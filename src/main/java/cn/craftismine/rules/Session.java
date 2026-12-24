package cn.craftismine.rules;

import java.util.*;
import java.util.function.BiFunction;
import cn.craftismine.api.CraftisMine.*;

/** Tracks only this plugin's cues. A grant lasts for one equipment session. */
public final class Session {
    private final Map<UUID,Map<String,Runnable>> active = new HashMap<>();

    private final BiFunction<UUID,Trigger,Decision> policy;

    public Session(BiFunction<UUID,Trigger,Decision> policy) {
        this.policy = Objects.requireNonNull(policy);
    }

    @FunctionalInterface
    public interface Handler<E extends Effect> {
        Runnable apply(E effect);
    }

    public void wear(UUID player, Identity item, WearCue cue, int food,
                      Handler<WearCue> handler) {
        var grants = active.computeIfAbsent(player, id -> new HashMap<>());
        if (item.origin() != Origin.DEFINITION || food < cue.minFood() || !policy.apply(player,Trigger.PASSIVE).allowed()) {
            release(grants,item.id());
            if (grants.isEmpty()) active.remove(player);
        } else if (!grants.containsKey(item.id())) {
            grants.put(item.id(), Objects.requireNonNull(handler.apply(cue)));
        }
    }

    public void hit(UUID player, Identity item, HitCue cue, double damage, boolean cancelled,
                    Handler<HitCue> handler) {
        if (!cancelled && item.origin() == Origin.DEFINITION && damage >= cue.minDamage() && policy.apply(player,Trigger.HIT).allowed())
            handler.apply(cue).run(); // instant only
    }

    private void release(Map<String,Runnable> grants, String item) {
        var undo = grants.remove(item);
        if (undo != null) undo.run();
    }
    public void retain(UUID player, Set<String> ids) {
        var grants = active.get(player);
        if (grants == null) return;
        for (var item : List.copyOf(grants.keySet())) if (!ids.contains(item)) release(grants,item);
        if (grants.isEmpty()) active.remove(player);
    }
    public void revoke(UUID player) {
        var grants = active.remove(player);
        if (grants != null) grants.values().forEach(Runnable::run);
    }
    public void clear() { List.copyOf(active.keySet()).forEach(this::revoke); }
}
