package cn.craftismine.paper;

import cn.craftismine.api.CraftisMine.*;
import cn.craftismine.rules.Catalog;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDeathEvent;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Config-driven entity drops. A drop definition resolves a normal CraftisMine item at drop time.
 * Looting follows the vanilla loot-table {@code random_chance_with_enchanted_bonus} condition:
 * no enchantment uses {@code unenchanted_chance}; Looting uses the level-based {@code enchanted_chance}.
 */
final class Drops implements Listener {
    interface LevelBasedValue {
        double value(int level);
    }

    record ConstantValue(double value) implements LevelBasedValue {
        @Override public double value(int level) { return value; }
    }

    record LinearValue(double base, double perLevelAboveFirst) implements LevelBasedValue {
        @Override public double value(int level) { return base + perLevelAboveFirst * (level - 1); }
    }

    record LookupValue(List<Double> values, LevelBasedValue fallback) implements LevelBasedValue {
        LookupValue { values = List.copyOf(values); }
        @Override public double value(int level) {
            return level >= 1 && level <= values.size() ? values.get(level - 1) : fallback.value(level);
        }
    }

    record ClampedValue(LevelBasedValue value, double min, double max) implements LevelBasedValue {
        @Override public double value(int level) { return Math.max(min, Math.min(max, value.value(level))); }
    }

    record ExponentValue(LevelBasedValue base, LevelBasedValue power) implements LevelBasedValue {
        @Override public double value(int level) { return Math.pow(base.value(level), power.value(level)); }
    }

    record LevelsSquaredValue(double added) implements LevelBasedValue {
        @Override public double value(int level) { return (double) level * level + added; }
    }

    record FractionValue(LevelBasedValue numerator, LevelBasedValue denominator) implements LevelBasedValue {
        @Override public double value(int level) { return numerator.value(level) / denominator.value(level); }
    }

    record DropSpec(String id, double unenchantedChance, LevelBasedValue enchantedChance,
                    int count, boolean onlyPlayerKill) {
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
                require(Double.isFinite(drop.unenchantedChance()) && drop.unenchantedChance()>=0.0
                    && drop.unenchantedChance()<=1.0, "unenchanted_chance must be between 0 and 1 for "+drop.id());
                if (drop.enchantedChance()!=null) for (int level=1; level<=3; level++) {
                    double chance = drop.enchantedChance().value(level);
                    require(Double.isFinite(chance) && chance>=0.0 && chance<=1.0,
                        "enchanted_chance at Looting "+level+" must be between 0 and 1 for "+drop.id());
                }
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
        int looting = 0;
        if (playerKill) {
            var weapon = entity.getKiller().getInventory().getItemInMainHand();
            looting = Math.max(0, weapon.getEnchantmentLevel(Enchantment.LOOTING));
        }
        for (var drop : matching) {
            if (drop.onlyPlayerKill() && !playerKill) continue;
            if (ThreadLocalRandom.current().nextDouble() >= effectiveChance(drop, looting)) continue;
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

    /** Vanilla random_chance_with_enchanted_bonus semantics, evaluated for the killer's Looting level. */
    static double effectiveChance(DropSpec drop, int looting) {
        double chance = looting > 0 && drop.enchantedChance() != null
            ? drop.enchantedChance().value(looting)
            : drop.unenchantedChance();
        return Math.max(0.0, Math.min(1.0, chance));
    }

    private static void require(boolean ok, String reason) {
        if (!ok) throw new IllegalArgumentException(reason);
    }
}
