package cn.craftismine.paper;

import cn.craftismine.api.CraftisMine.*;
import cn.craftismine.rules.Recognition;
import io.papermc.paper.command.brigadier.argument.ArgumentTypes;
import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.Equippable;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.inventory.*;
import org.bukkit.persistence.PersistentDataType;
import java.util.*;

final class Items {
    private static final NamespacedKey ID = new NamespacedKey("craftismine","id");
    private static final NamespacedKey REV = new NamespacedKey("craftismine","revision");

    static ItemStack build(Definition d) {
        var stack = ItemStack.of(Material.valueOf(d.material()));
        stack.editMeta(meta -> {
            meta.displayName(Component.text(d.display()));
            meta.setItemModel(Objects.requireNonNull(NamespacedKey.fromString(d.javaModel())));
            var data = meta.getPersistentDataContainer();
            data.set(ID,PersistentDataType.STRING,d.id());
            data.set(REV,PersistentDataType.INTEGER,d.revision());
        });
        // Armor pieces with a custom (non-vanilla) item model use the item_model display
        // context in the worn slot. A vanilla equipment asset_id would take precedence and
        // hide it, so rebuild the equippable component without an asset_id.
        if (Set.of(Slot.HEAD,Slot.CHEST,Slot.LEGS,Slot.FEET).contains(d.slot())
            && !d.javaModel().startsWith("minecraft:")) {
            var slot = EquipmentSlot.valueOf(d.slot().name());
            stack.setData(DataComponentTypes.EQUIPPABLE, Equippable.equippable(slot)
                .equipOnInteract(true).dispensable(true).swappable(true).damageOnHurt(true).build());
        }
        return stack;
    }

    static Optional<Identity> identify(Map<String,Definition> definitions, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return Optional.empty();
        var data = stack.getPersistentDataContainer();
        boolean tagged = data.has(ID) || data.has(REV);
        boolean legacy = !tagged && stack.getType()==Material.NETHERITE_HELMET;
        try {
            return Recognition.match(definitions, stack.getType().name(), tagged,
            data.has(ID,PersistentDataType.STRING) ? data.get(ID,PersistentDataType.STRING) : null,
            data.has(REV,PersistentDataType.INTEGER) ? data.get(REV,PersistentDataType.INTEGER) : null,
            legacy && marker(stack,"alice_halo"), legacy && marker(stack,"kei_halo"));
        } catch (com.mojang.brigadier.exceptions.CommandSyntaxException | RuntimeException ex) {
            return Optional.empty();
        }
    }

    /**
     * True for any item that is recognised as a CraftisMine item, and also for stale
     * items that still carry our PDC marker after a definition was disabled or revised.
     * Such items must never be consumed by a vanilla recipe.
     */
    static boolean isProtected(Map<String,Definition> definitions, ItemStack stack) {
        if (stack == null || stack.isEmpty()) return false;
        if (identify(definitions, stack).isPresent()) return true;
        var data = stack.getPersistentDataContainer();
        return data.has(ID) || data.has(REV);
    }

    private static boolean marker(ItemStack stack, String name)
            throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        return ArgumentTypes.itemPredicate().parse(new com.mojang.brigadier.StringReader("minecraft:netherite_helmet[minecraft:custom_data~{"
                +name+":1}]")).test(stack);
    }

    static boolean material(String name) {
        try {
            var m = Material.valueOf(name);
            return !m.isAir() && m.isItem() && m != Material.TOTEM_OF_UNDYING;
        } catch (IllegalArgumentException ex) { return false; }
    }
}
