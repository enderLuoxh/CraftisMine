package cn.craftismine.paper;

import cn.craftismine.api.*;
import cn.craftismine.rules.*;
import java.util.*;
import java.util.function.*;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.*;

final class Endpoint implements CraftisMine {
    private final Catalog catalog;
    private final Gate gate;
    private final Consumer<UUID> refresh;
    private final Thread owner = Thread.currentThread();
    private boolean open;

    Endpoint(Catalog catalog, ServicesManager services, Consumer<UUID> refresh) {
        this.catalog = catalog;
        this.refresh = refresh;
        gate = new Gate(() -> {
            var registrations = services.getRegistrations(DogContextProvider.class);
            if (registrations.size()!=1) return null;
            var entry = registrations.iterator().next();
            return entry.getPlugin().isEnabled() && entry.getPlugin().getName().equals("DogServerCore")
                ? entry.getProvider() : null;
        });
    }
    void start(ServicesManager services, Plugin plugin) {
        open = true;
        services.register(CraftisMine.class,this,plugin,ServicePriority.Normal);
    }
    void stop(ServicesManager services) {
        open = false;
        services.unregister(CraftisMine.class,this);
    }
    private void guard() {
        if (Thread.currentThread()!=owner || !open) throw new IllegalStateException("inactive or async");
    }
    public int version() { guard(); return VERSION; }
    public Map<String,Definition> definitions() { guard(); return catalog.current(); }
    public Optional<ItemStack> create(String id) { return find(id).map(Items::build); }
    public Optional<Identity> identify(ItemStack stack) { return Items.identify(definitions(),stack); }
    public Decision policy(Player player, Trigger trigger) {
        guard();
        if (!player.isOnline() || player.isDead()) return new Decision(Reason.OFFLINE);
        return gate.check(player.getUniqueId(),player.getWorld().getUID(),trigger);
    }
    public void refresh(UUID player) { guard(); refresh.accept(player); }
}
