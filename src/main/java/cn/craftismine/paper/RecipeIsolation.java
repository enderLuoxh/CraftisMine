package cn.craftismine.paper;

import cn.craftismine.rules.Catalog;
import com.destroystokyo.paper.event.inventory.PrepareResultEvent;
import io.papermc.paper.event.player.PlayerStonecutterRecipeSelectEvent;
import org.bukkit.block.Crafter;
import org.bukkit.block.data.type.Campfire;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockCookEvent;
import org.bukkit.event.block.CrafterCraftEvent;
import org.bukkit.event.inventory.*;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.CraftingRecipe;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

/**
 * Keeps custom items inside CraftisMine's own runtime recipes.
 *
 * <p>Paper prioritises runtime-added recipes over data-pack/vanilla recipes, so a
 * grid that matches a CraftisMine recipe still resolves to that recipe. Everything
 * else that would consume a custom item through a vanilla recipe is blocked:
 * crafting tables, the crafter block, furnaces/campfires, stonecutter, smithing,
 * anvil, grindstone, cartography table, loom and brewing.</p>
 */
final class RecipeIsolation implements Listener {
    private final Catalog catalog;
    private final Recipes recipes;

    RecipeIsolation(Catalog catalog, Recipes recipes) {
        this.catalog = catalog;
        this.recipes = recipes;
    }

    private boolean isProtected(ItemStack stack) {
        return Items.isProtected(catalog.current(), stack);
    }

    private boolean anyProtected(ItemStack[] stacks) {
        if (stacks == null) return false;
        for (var stack : stacks) if (isProtected(stack)) return true;
        return false;
    }

    private boolean anyProtected(Inventory inventory) {
        return anyProtected(inventory.getContents());
    }

    private boolean owned(org.bukkit.inventory.Recipe recipe) {
        return recipe instanceof CraftingRecipe crafting && recipes.owns(crafting.getKey());
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void prepareCraft(PrepareItemCraftEvent event) {
        if (owned(event.getRecipe())) return;
        if (anyProtected(event.getInventory().getMatrix()))
            event.getInventory().setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void craft(CraftItemEvent event) {
        if (owned(event.getRecipe())) return;
        if (anyProtected(event.getInventory().getMatrix())) event.setCancelled(true);
    }

    /**
     * Shared handler list for PrepareAnvilEvent, PrepareSmithingEvent,
     * PrepareGrindstoneEvent and PrepareResultEvent (stonecutter, cartography table,
     * loom, ...). Clearing the displayed result stops vanilla from offering the trade.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void prepareResult(PrepareResultEvent event) {
        var top = event.getView().getTopInventory();
        var type = top.getType();
        if (type == InventoryType.CRAFTING || type == InventoryType.WORKBENCH) return;
        if (anyProtected(top)) event.setResult(null);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void smith(org.bukkit.event.inventory.SmithItemEvent event) {
        if (anyProtected(event.getInventory())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void stonecutter(PlayerStonecutterRecipeSelectEvent event) {
        if (isProtected(event.getStonecutterInventory().getInputItem())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void insertIntoCampfire(PlayerInteractEvent event) {
        var block = event.getClickedBlock();
        if (event.getAction() == Action.RIGHT_CLICK_BLOCK && block != null
                && block.getBlockData() instanceof Campfire && isProtected(event.getItem()))
            event.setUseInteractedBlock(Event.Result.DENY);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void cook(BlockCookEvent event) {
        if (!isProtected(event.getSource())) return;
        // A cancelled campfire completion leaves its slot occupied and retries every tick.
        // Let items already in a campfire finish by dropping the original stack unchanged.
        if (event.getBlock().getBlockData() instanceof Campfire)
            event.setResult(event.getSource().clone());
        else event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void furnaceFuel(FurnaceBurnEvent event) {
        if (isProtected(event.getFuel())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void brewingFuel(BrewingStandFuelEvent event) {
        if (isProtected(event.getFuel())) event.setCancelled(true);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void brew(BrewEvent event) {
        var contents = event.getContents();
        for (int slot = 0; slot <= 3; slot++)
            if (isProtected(contents.getItem(slot))) {
                event.setCancelled(true);
                return;
            }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void crafter(CrafterCraftEvent event) {
        if (event.getRecipe() != null && recipes.owns(event.getRecipe().getKey())) return;
        if (event.getBlock().getState() instanceof Crafter crafter && anyProtected(crafter.getInventory()))
            event.setCancelled(true);
    }
}
