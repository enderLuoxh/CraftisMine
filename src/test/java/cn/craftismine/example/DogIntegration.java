package cn.craftismine.example;

import cn.craftismine.api.*;
import cn.craftismine.api.DogContextProvider.*;
import org.bukkit.entity.Player;
import org.bukkit.plugin.*;
import java.util.*;

/** Example only. Load from an optional DogServerCore integration after CraftisMine is enabled. */
public final class DogIntegration {
    public interface ConfirmedAreas {
        // Must distinguish outages from a confirmed negative. Read current world AND session.
        Area classify(Player player);
        boolean activeWarzone(Player player);
    }

    private final Plugin core;
    private final ServicesManager services;
    private final DogContextProvider provider;

    public DogIntegration(Plugin core, ConfirmedAreas areas) {
        this.core = core;
        services = core.getServer().getServicesManager();
        provider = (id,world,trigger) -> {
            var p = core.getServer().getPlayer(id);
            if (p==null || !p.getWorld().getUID().equals(world))
                return new Context(id,world,Area.UNKNOWN,false);
            return new Context(id,world,areas.classify(p),areas.activeWarzone(p));
        };
    }
    public void start() {
        var api = services.load(CraftisMine.class);
        if (api!=null && api.version()==2)
            services.register(DogContextProvider.class,provider,core,ServicePriority.Normal);
    }
    public void stop() { services.unregister(DogContextProvider.class,provider); }
    public void changed(UUID id) {
        var api = services.load(CraftisMine.class);
        if (api!=null && api.version()==2) api.refresh(id);
    }
    public String inspect(Player p) {
        var api = services.load(CraftisMine.class);
        if (api==null || api.version()!=2) return "SERVICE_UNAVAILABLE";
        var item = api.identify(p.getInventory().getItemInMainHand());
        return item.map(Object::toString).orElse("unrecognized")+" "
            +api.policy(p,CraftisMine.Trigger.HIT).reason();
    }
}
