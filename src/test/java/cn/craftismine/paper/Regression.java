package cn.craftismine.paper;

import cn.craftismine.api.*;
import cn.craftismine.api.CraftisMine.*;
import cn.craftismine.api.DogContextProvider.*;
import cn.craftismine.rules.*;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.type.Campfire;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockCookEvent;
import org.bukkit.event.inventory.BrewingStandFuelEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.plugin.*;

public final class Regression {
    private static final UUID P = UUID.randomUUID(), W = UUID.randomUUID();
    private static DogContextProvider provider(Area area, boolean session) {
        return (p,w,t) -> new Context(p,w,area,session);
    }
    private static void rejected(Runnable test) {
        try { test.run(); throw new AssertionError("expected failure"); }
        catch (IllegalArgumentException | IllegalStateException expected) {}
    }

    public static void main(String[] args) throws Exception {
        run(Path.of("src/main/resources"));
    }

    public static void run(Path resources) throws Exception {
        if (!Regression.class.desiredAssertionStatus()) throw new AssertionError();
        var source = resources.resolveSibling("java/cn/craftismine");
        try (var paths = Files.walk(source)) {
            for (var f : paths.filter(p -> p.toString().endsWith(".java")).toList()) {
                String code = Files.readString(f);
                var layer = f.getParent().getFileName().toString();
                if (!layer.equals("paper")) assert !code.contains("cn.craftismine.paper");
                if (layer.equals("api")) assert !code.contains("cn.craftismine.rules");
                if (layer.equals("rules")) assert !code.contains("org.bukkit.");
                assert !code.contains("net.minecraft.") && !code.contains("cn.dogserver.");
                assert !code.contains("DEATH_PROTECTION") && !code.contains("addAttributeModifier");
            }
        }
        System.out.println("PASS source boundary and native component checks");
        var defs = Config.read(resources.resolve("items"));
        var catalog = new Catalog();
        assert defs.size()==3 && catalog.validate(defs,m -> true).isEmpty();
        var cap = defs.stream().filter(d -> d.slot()==Slot.HEAD).findFirst().orElseThrow();
        var token = defs.stream().filter(d -> d.id().equals("craftismine:token")).findFirst().orElseThrow();
        var sampleShape = cap.recipe().orElseThrow();
        assert sampleShape.shaped() && sampleShape.count()==1
            && sampleShape.shape().pattern().equals(List.of(" A ","ABA"," A "))
            && sampleShape.ingredients().equals(List.of("minecraft:leather","minecraft:leather",
                "craftismine:token","minecraft:leather","minecraft:leather"));
        var shaped = new Recipe("craftismine:shaped_cap", sampleShape.ingredients(), sampleShape.shape(), 1);
        var enabledCap = withRecipe(cap,shaped,true);
        var enabledToken = withRecipe(token,null,true);
        var handDef = defs.stream().filter(d -> d.slot()==Slot.HAND).findFirst().orElseThrow();
        var shapedBook = catalog.validate(List.of(enabledCap,enabledToken),m -> true);
        assert shapedBook.size()==2 && shapedBook.get("craftismine:cap").recipe().orElseThrow().shaped();
        for (var bad : List.of(
                new Recipe("craftismine:bad", List.of("minecraft:leather"), null, 0),
                new Recipe("craftismine:bad", List.of("minecraft:leather"), null, 65),
                Recipe.shaped("craftismine:bad",List.of("AB","A"),Map.of('A',"minecraft:leather",'B',"craftismine:token"),1),
                Recipe.shaped("craftismine:bad",List.of("ABAB"),Map.of('A',"minecraft:leather",'B',"craftismine:token"),1),
                Recipe.shaped("craftismine:bad",List.of("A"),Map.of('A',"minecraft:leather",'B',"minecraft:leather"),1),
                new Recipe("craftismine:bad", List.of("minecraft:leather"),
                    new Shape(List.of("AB"),Map.of('A',"minecraft:leather",'B',"craftismine:token")), 1)))
            rejected(() -> catalog.validate(List.of(withRecipe(cap,bad,true)),m -> true));
        rejected(() -> catalog.validate(List.of(withRecipe(token,
            Recipe.shaped("craftismine:bad",List.of("A"),Map.of('A',"craftismine:token"),1),true)),m -> true));
        rejected(() -> catalog.validate(List.of(enabledCap,enabledToken,
            withRecipe(handDef,new Recipe("craftismine:same_shape",sampleShape.ingredients(),null,1),true)),m -> true));
        var parts = Map.of('A',"minecraft:leather",'B',"minecraft:paper");
        var horizontal = Recipe.shaped("craftismine:horizontal",List.of("AB"),parts,1);
        var vertical = Recipe.shaped("craftismine:vertical",List.of("A","B"),parts,1);
        var spaced = Recipe.shaped("craftismine:spaced",List.of("A B"),parts,1);
        var mirrorPadded = Recipe.shaped("craftismine:mirror",List.of("   "," XY","   "),
            Map.of('X',"minecraft:paper",'Y',"minecraft:leather"),1);
        var plain = withRecipe(cap,horizontal,true);
        assert catalog.validate(List.of(plain,withRecipe(handDef,vertical,true)),m -> true).size()==2;
        assert catalog.validate(List.of(plain,withRecipe(handDef,spaced,true)),m -> true).size()==2;
        rejected(() -> catalog.validate(List.of(plain,withRecipe(handDef,mirrorPadded,true)),m -> true));
        rejected(() -> catalog.validate(List.of(plain,withRecipe(handDef,
            new Recipe("craftismine:unordered",List.of("minecraft:paper","minecraft:leather")),true)),m -> true));
        System.out.println("PASS shaped recipes / counts / distinct layouts / mirrored and shapeless overlap");
        var valid = change(cap,new WearCue(1),null);
        catalog.reload(List.of(valid),m -> true,x -> {});
        var old = catalog.current();
        for (var list : List.of(List.of(valid,valid),List.of(change(cap,new WearCue(21),null)),
                List.of(change(cap,new HitCue(2),null)),List.of(change(cap,new WearCue(1),
                    new Recipe("craftismine:r",List.of("craftismine:missing")))))) {
            rejected(() -> catalog.reload(list,m -> true,x -> {}));
            assert catalog.current()==old;
        }
        var recipe = new Recipe("craftismine:r",List.of("minecraft:paper"));
        var hand = defs.stream().filter(d -> d.slot()==Slot.HAND).findFirst().orElseThrow();
        rejected(() -> catalog.reload(List.of(change(cap,new WearCue(1),recipe),
            change(hand,new HitCue(1),recipe)),m -> true,x -> {}));
        rejected(() -> catalog.reload(defs,m -> true,x -> { throw new IllegalStateException(); }));
        assert catalog.current()==old;
        System.out.println("PASS sample YAML / invalid thresholds, refs, collisions / rollback");

        var item = Recognition.match(old,cap.material(),true,cap.id(),1,false,false).orElseThrow();
        assert item.origin()==Origin.PDC;
        String helmet = "NETHERITE_HELMET";
        var legacy = Recognition.match(old,helmet,false,null,null,true,false).orElseThrow();
        assert legacy.origin()==Origin.LEGACY;
        assert Recognition.match(old,helmet,false,null,null,false,true).orElseThrow().id().equals("legacy:kei");
        assert Recognition.match(old,helmet,false,null,null,false,false).isEmpty();
        assert Recognition.match(old,helmet,false,null,null,true,true).isEmpty();
        assert Recognition.match(old,helmet,true,cap.id(),1,true,false).isEmpty();
        assert Recognition.match(old,cap.material(),true,cap.id(),2,false,false).isEmpty();
        System.out.println("PASS PDC / legacy markers / vanilla, ambiguous, stale, wrong base");
        recipeEvents(catalog);

        var current = new AtomicReference<DogContextProvider>();
        Gate gate = new Gate(current::get);
        for (var trigger : Trigger.values()) {
            current.set(null);
            assert gate.check(P,W,trigger).reason()==Reason.SERVICE_UNAVAILABLE;
            current.set(provider(Area.UNKNOWN,false));
            assert gate.check(P,W,trigger).reason()==Reason.UNKNOWN;
            current.set(provider(Area.WARZONE,false));
            assert gate.check(P,W,trigger).reason()==Reason.WARZONE;
            current.set(provider(Area.SURVIVAL,true));
            assert gate.check(P,W,trigger).reason()==Reason.WARZONE;
            current.set((p,w,t) -> { throw new IllegalStateException(); });
            assert gate.check(P,W,trigger).reason()==Reason.PROVIDER_ERROR;
            current.set((p,w,t) -> new Context(p,P,Area.SURVIVAL,false));
            assert !gate.check(P,W,trigger).allowed();
            current.set((p,w,t) -> { gate.check(p,w,t); return new Context(p,w,Area.SURVIVAL,false); });
            assert gate.check(P,W,trigger).reason()==Reason.REENTRANT;
            current.set(provider(Area.SURVIVAL,false));
            assert gate.check(P,W,trigger).allowed();
        }
        var session = new Session((id,trigger) -> gate.check(id,W,trigger));
        var count = new AtomicInteger();
        Runnable wear = () -> session.wear(P,item,new WearCue(1),10,
            effect -> { count.incrementAndGet(); return count::decrementAndGet; });
        wear.run(); wear.run(); assert count.get()==1;
        current.set(provider(Area.WARZONE,false)); wear.run(); assert count.get()==0;
        current.set(provider(Area.SURVIVAL,false)); wear.run(); assert count.get()==1;
        current.set(null); wear.run(); assert count.get()==0;
        current.set(provider(Area.SURVIVAL,false)); wear.run();
        session.retain(P,Set.of()); assert count.get()==0;
        wear.run(); session.clear(); session.clear(); assert count.get()==0;
        Session.Handler<HitCue> hit = cue -> { count.incrementAndGet(); return () -> {}; };
        var weapon = Recognition.match(Map.of(hand.id(),change(hand,new HitCue(1),null)),
            hand.material(),true,hand.id(),1,false,false).orElseThrow();
        session.hit(P,legacy,new HitCue(1),3,false,hit);
        session.hit(P,weapon,new HitCue(1),3,true,hit);
        assert count.get()==0;
        session.hit(P,weapon,new HitCue(1),3,false,hit);
        current.set(provider(Area.WARZONE,false));
        session.hit(P,weapon,new HitCue(1),3,false,hit);
        assert count.get()==1;
        System.out.println("PASS all triggers / live provider swap / zone exit, entry / revoke / cancelled, legacy hit");
        assert !Main.permitted(false,true,"give") && !Main.permitted(true,false,"give");
        assert Main.permitted(true,true,"give") && Main.permitted(true,false,"check");
        var once = new Once<Object>();
        var event = new Object();
        assert once.first(event) && !once.first(event) && once.first(new Object());
        current.set((p,w,t) -> { current.set(null); return new Context(p,w,Area.SURVIVAL,false); });
        assert !gate.check(P,W,Trigger.HIT).allowed();
        services(catalog);
        System.out.println("PASS event dedup / mid-query unload / command permissions / simulated service discovery, unregister, stale API");
    }

    private static void recipeEvents(Catalog catalog) {
        var isolation = new RecipeIsolation(catalog,new Recipes());
        var protectedItem = new TestStack(true);
        var normalItem = new TestStack(false);
        var campfireData = (Campfire) Proxy.newProxyInstance(Regression.class.getClassLoader(),
            new Class<?>[]{Campfire.class},(p,m,a) -> null);
        var campfire = (Block) Proxy.newProxyInstance(Regression.class.getClassLoader(),
            new Class<?>[]{Block.class},(p,m,a) -> m.getName().equals("getBlockData") ? campfireData : null);
        var furnace = (Block) Proxy.newProxyInstance(Regression.class.getClassLoader(),
            new Class<?>[]{Block.class},(p,m,a) -> null);
        for (var hand : List.of(EquipmentSlot.HAND,EquipmentSlot.OFF_HAND)) {
            var blocked = new PlayerInteractEvent(null,Action.RIGHT_CLICK_BLOCK,protectedItem,campfire,BlockFace.UP,hand);
            isolation.insertIntoCampfire(blocked);
            assert blocked.useInteractedBlock()==Event.Result.DENY;
            var ordinary = new PlayerInteractEvent(null,Action.RIGHT_CLICK_BLOCK,normalItem,campfire,BlockFace.UP,hand);
            isolation.insertIntoCampfire(ordinary);
            assert ordinary.useInteractedBlock()!=Event.Result.DENY;
        }
        var stranded = new BlockCookEvent(campfire,protectedItem,normalItem,null);
        isolation.cook(stranded);
        assert !stranded.isCancelled() && stranded.getResult()!=protectedItem
            && stranded.getResult() instanceof TestStack stack && stack.tagged;
        var ordinaryCook = new BlockCookEvent(campfire,normalItem,normalItem,null);
        isolation.cook(ordinaryCook);
        assert !ordinaryCook.isCancelled() && ordinaryCook.getResult()==normalItem;
        var furnaceCook = new BlockCookEvent(furnace,protectedItem,normalItem,null);
        isolation.cook(furnaceCook);
        assert furnaceCook.isCancelled();
        for (var fuel : List.of(protectedItem,normalItem)) {
            var furnaceBurn = new FurnaceBurnEvent(furnace,fuel,100);
            isolation.furnaceFuel(furnaceBurn);
            assert furnaceBurn.isCancelled()==fuel.tagged;
            var brewingFuel = new BrewingStandFuelEvent(furnace,fuel,20);
            isolation.brewingFuel(brewingFuel);
            assert brewingFuel.isCancelled()==fuel.tagged;
        }
        System.out.println("PASS campfire interactions / unchanged campfire return / protected furnace and brewing fuel (event fixtures)");
    }

    private static final class TestStack extends ItemStack {
        final boolean tagged;
        TestStack(boolean tagged) { this.tagged = tagged; }
        @Override public boolean isEmpty() { return false; }
        @Override public Material getType() { return Material.COAL; }
        @Override public ItemStack clone() { return new TestStack(tagged); }
        @Override public PersistentDataContainer getPersistentDataContainer() {
            return (PersistentDataContainer) Proxy.newProxyInstance(Regression.class.getClassLoader(),
                new Class<?>[]{PersistentDataContainer.class},(p,m,a) -> m.getName().equals("has")
                    && a.length==1 && tagged && a[0].equals(new NamespacedKey("craftismine","id")));
        }
    }

    private static Definition change(Definition d,Effect e,Recipe r) {
        return new Definition(d.id(),1,true,d.material(),d.display(),d.slot(),d.javaModel(),d.bedrockId(),
            Optional.ofNullable(r),List.of(e));
    }

    private static Definition withRecipe(Definition d,Recipe r,boolean enabled) {
        return new Definition(d.id(),d.revision(),enabled,d.material(),d.display(),d.slot(),d.javaModel(),d.bedrockId(),
            Optional.ofNullable(r),d.effects());
    }

    private static void services(Catalog catalog) {
        Map<Object,Object> registry = new HashMap<>();
        var services = (ServicesManager) Proxy.newProxyInstance(Regression.class.getClassLoader(),
            new Class[]{ServicesManager.class},(proxy,method,args) -> switch(method.getName()) {
                case "register" -> registry.put(args[0],args[1]);
                case "load" -> registry.get(args[0]);
                case "unregister" -> registry.remove(args[0],args[1]);
                default -> throw new AssertionError(method);
            });
        assert services.load(CraftisMine.class)==null;
        var endpoint = new Endpoint(catalog,services,id -> {});
        endpoint.start(services,null);
        var api = services.load(CraftisMine.class);
        assert api.version()==1 && api.find("craftismine:cap").isPresent();
        endpoint.stop(services);
        assert services.load(CraftisMine.class)==null;
        rejected(api::definitions);
    }
}
