package cn.craftismine.paper;

import cn.craftismine.api.CraftisMine.*;
import cn.craftismine.rules.Catalog;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/** Config-driven entity drops. A drop definition resolves a normal CraftisMine item at drop time. */
final class Drops implements Listener {
    record DropSpec(String id, double chance, int count, boolean onlyPlayerKill) {
        DropSpec {
            Objects.requireNonNull(id, "id");
        }
    }

    record Rule(String entity, List<DropSpec> drops) {
        Rule {
            Objects.requireNonNull(entity, "entity");
            drops = List.copyOf(drops);
        }
    }

    private final Catalog catalog;
    private volatile Map<String,List<DropSpec>> byEntity = Map.of();

    Drops(Catalog catalog) {
        this.catalog = catalog;
    }

    static void validate(Map<String,Definition> definitions, List<Rule> rules) {
        for (var rule : rules) {
            require(rule.entity().matches("[a-z0-9_.-]+:[a-z0-9_./-]+"), "bad drop entity "+rule.entity());
            require(!rule.drops().isEmpty(), rule.entity()+" has no drops");
            for (var drop : rule.drops()) {
                require(definitions.containsKey(drop.id()), "drop references unknown/disabled item "+drop.id());
                require(Double.isFinite(drop.chance()) && drop.chance()>=0.0 && drop.chance()<=1.0,
                    "drop chance must be between 0 and 1 for "+drop.id());
                require(drop.count()>=1 && drop.count()<=64, "drop count must be 1..64 for "+drop.id());
            }
        }
    }

    void install(List<Rule> rules) {
        var next = new LinkedHashMap<String,List<DropSpec>>();
        for (var rule : rules) next.computeIfAbsent(rule.entity(), ignored -> new ArrayList<>()).addAll(rule.drops());
        next.replaceAll((entity, drops) -> List.copyOf(drops));
        byEntity = Collections.unmodifiableMap(next);
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void death(EntityDeathEvent event) {
        var entity = event.getEntity();
        var matching = byEntity.get(entity.getType().getKey().toString());
        if (matching == null || matching.isEmpty()) return;
        boolean playerKill = entity.getKiller() != null;
        for (var drop : matching) {
            if (drop.onlyPlayerKill() && !playerKill) continue;
            if (ThreadLocalRandom.current().nextDouble() >= drop.chance()) continue;
            var definition = catalog.current().get(drop.id());
            if (definition == null) continue;
            var base = Items.build(definition);
            int remaining = drop.count();
            while (remaining > 0) {
                int amount = Math.min(remaining, Math.max(1, base.getMaxStackSize()));
                var stack = base.clone();
                stack.setAmount(amount);
                event.getDrops().add(stack);
                remaining -= amount;
            }
        }
    }

    private static void require(boolean ok, String reason) {
        if (!ok) throw new IllegalArgumentException(reason);
    }
}
