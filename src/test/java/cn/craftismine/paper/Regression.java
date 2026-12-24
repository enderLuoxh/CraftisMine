package cn.craftismine.paper;

import cn.craftismine.api.*;
import cn.craftismine.api.CraftisMine.*;
import cn.craftismine.api.DogContextProvider.*;
import cn.craftismine.rules.*;
import cn.craftismine.rules.RecipeSpec.*;
import java.lang.reflect.Proxy;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.*;
import org.bukkit.Material;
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
        assert defs.size()==3;
        var catalog = new Catalog();
        assert catalog.validate(defs, Items::material).isEmpty();
        var cap = defs.stream().filter(d -> d.id().equals("craftismine:cap")).findFirst().orElseThrow();
        assert cap.slot()==Slot.HEAD && cap.components().containsKey("minecraft:custom_name")
            && cap.effects().size()==1 && cap.effects().getFirst() instanceof WearCue cue && cue.minFood()==1;
        var token = defs.stream().filter(d -> d.id().equals("craftismine:token")).findFirst().orElseThrow();
        assert token.slot()==Slot.NONE && token.effects().isEmpty();
        var hand = defs.stream().filter(d -> d.id().equals("craftismine:hand")).findFirst().orElseThrow();
        assert hand.slot()==Slot.HAND && hand.effects().getFirst() instanceof HitCue;
        System.out.println("PASS new item YAML schema: material/components/effects/default slot");

        var enabledCap = withEnabled(cap, true);
        var enabledToken = withEnabled(token, true);
        var book = catalog.validate(List.of(enabledCap, enabledToken), Items::material);
        assert book.size()==2 && book.containsKey("craftismine:cap");
        for (var bad : List.of(
                new Definition(cap.id(), true, cap.material(), cap.components(), Slot.NONE, List.of(new WearCue(1))),
                new Definition(cap.id(), true, cap.material(), cap.components(), Slot.HEAD, List.of(new WearCue(21))),
                new Definition(hand.id(), true, hand.material(), hand.components(), Slot.NONE, List.of(new HitCue(2))),
                new Definition(cap.id(), true, cap.material(), cap.components(), Slot.HEAD, List.of(new WearCue(1), new WearCue(1))))) {
            rejected(() -> catalog.validate(List.of(bad), Items::material));
        }
        rejected(() -> catalog.validate(List.of(enabledToken, enabledToken), Items::material));
        rejected(() -> catalog.validate(List.of(new Definition("bad id",true,"minecraft:paper",Map.of(),Slot.NONE,List.of())), Items::material));
        rejected(() -> catalog.validate(List.of(new Definition("craftismine:missing",true,"minecraft:not_an_item",Map.of(),Slot.NONE,List.of())), Items::material));
        var dup = new Definition("craftismine:dupe",true,token.material(),token.components(),Slot.NONE,List.of());
        rejected(() -> catalog.validate(List.of(enabledToken, dup), Items::material));
        System.out.println("PASS item validation: effects/thresholds, duplicates, materials, rollback-free install");

        // Recipe JSON parser, including all five directories and 26.3 brewing.
        var dir = Files.createTempDirectory("craftismine-recipes");
        try {
            write(dir, "crafting/shaped.json", """
                {
                  "_comment": "allowed comment",
                  "type": "minecraft:crafting_shaped",
                  "raw": [
                    {"key":"S","id":"craftismine:arcane_sugar"},
                    {"key":"R","id":"minecraft:redstone","components":{}}
                  ],
                  "pattern": [" S ", "SRS", " S "],
                  "result": {"id":"craftismine:alice_halo","count":1,"components":{"minecraft:enchantment_glint_override":true}}
                }
                """);
            write(dir, "crafting/shapeless.json", """
                {"type":"minecraft:crafting_shapeless",
                 "raw":[{"key":"S","id":"craftismine:arcane_sugar"},{"key":"P","id":"minecraft:paper"}],
                 "ingredients":["S","P"],
                 "result":{"id":"craftismine:shiroko_halo"}}
                """);
            write(dir, "stonecutting/cut.json", """
                {"type":"minecraft:stonecutting","raw":[{"key":"I","id":"craftismine:star_core"}],
                 "ingredient":"I","result":{"id":"craftismine:hasumi_halo","count":2}}
                """);
            write(dir, "furnace/smelt.json", """
                {"type":"minecraft:smelting","raw":[{"key":"I","id":"craftismine:raw_caramel"}],
                 "ingredient":"I","cookingtime":40,"experience":0.35,
                 "result":{"id":"craftismine:hasumi_halo"}}
                """);
            write(dir, "furnace/blast.json", """
                {"type":"minecraft:blasting","raw":[{"key":"I","id":"craftismine:raw_caramel"}],
                 "ingredient":"I","result":{"id":"craftismine:hifumi_halo"}}
                """);
            write(dir, "furnace/smoke.json", """
                {"type":"minecraft:smoking","raw":[{"key":"I","id":"craftismine:raw_caramel"}],
                 "ingredient":"I","result":{"id":"craftismine:noa_halo"}}
                """);
            write(dir, "furnace/camp.json", """
                {"type":"minecraft:campfire_cooking","raw":[{"key":"I","id":"craftismine:raw_caramel"}],
                 "ingredient":"I","result":{"id":"craftismine:azusa_halo"}}
                """);
            write(dir, "smithing/forge.json", """
                {"type":"minecraft:smithing_transform",
                 "raw":[{"key":"T","id":"craftismine:star_template"},
                        {"key":"B","id":"craftismine:starlight_blade_base"},
                        {"key":"A","id":"craftismine:star_core"}],
                 "template":"T","base":"B","addition":"A",
                 "result":{"id":"craftismine:mika_halo","components":{"minecraft:unbreakable":{}}}}
                """);
            write(dir, "brewing/brew.json", """
                {"type":"minecraft:brewing",
                 "raw":[{"key":"I","id":"minecraft:potion","components":{
                     "minecraft:potion_contents":{"effects":{"contains":[
                       {"minecraft:regeneration":{"amplifier":{"min":1,"max":1},"duration":{"min":200,"max":200}}}]}}}},
                   {"key":"R","id":"minecraft:nether_star"}],
                 "input":"I","reagent":"R",
                 "output":{"id":"craftismine:hoshino_halo","components":{
                   "minecraft:potion_contents":{"custom_effects":[{"id":"minecraft:regeneration","amplifier":2,"duration":400}]},
                   "minecraft:custom_name":"附魔金苹果药水"}}}
                """);
            var recipes = Config.readRecipes(dir);
            assert recipes.size()==9;
            var shaped = (Shaped) byKey(recipes,"craftismine:crafting/shaped");
            assert shaped.pattern().equals(List.of(" S ","SRS"," S ")) && shaped.raw().get('S').id().equals("craftismine:arcane_sugar")
                && shaped.raw().get('R').id().equals("minecraft:redstone")
                && shaped.result().components().get("minecraft:enchantment_glint_override").equals(true);
            var shapeless = (Shapeless) byKey(recipes,"craftismine:crafting/shapeless");
            assert shapeless.ingredients().size()==2 && shapeless.ingredients().get(0).id().equals("craftismine:arcane_sugar");
            var stone = (Stonecutting) byKey(recipes,"craftismine:stonecutting/cut");
            assert stone.ingredient().id().equals("craftismine:star_core") && stone.result().count()==2;
            var smelt = (Cooking) byKey(recipes,"craftismine:furnace/smelt");
            assert smelt.type()==CookingType.SMELTING && smelt.time()==40 && smelt.experience()==0.35f;
            var blast = (Cooking) byKey(recipes,"craftismine:furnace/blast");
            assert blast.type()==CookingType.BLASTING && blast.time()==200 && blast.experience()==0f;
            var smoke = (Cooking) byKey(recipes,"craftismine:furnace/smoke");
            assert smoke.type()==CookingType.SMOKING && smoke.time()==200;
            var camp = (Cooking) byKey(recipes,"craftismine:furnace/camp");
            assert camp.type()==CookingType.CAMPFIRE_COOKING && camp.time()==600;
            var smithing = (Smithing) byKey(recipes,"craftismine:smithing/forge");
            assert smithing.template().id().equals("craftismine:star_template")
                && smithing.base().id().equals("craftismine:starlight_blade_base")
                && smithing.addition().id().equals("craftismine:star_core")
                && smithing.result().components().containsKey("minecraft:unbreakable");
            var brewing = (Brewing) byKey(recipes,"craftismine:brewing/brew");
            assert brewing.input().components().containsKey("minecraft:potion_contents")
                && brewing.reagent().id().equals("minecraft:nether_star")
                && brewing.result().id().equals("craftismine:hoshino_halo")
                && brewing.result().components().containsKey("minecraft:potion_contents");
            System.out.println("PASS separated recipe tree: all five folders, raw bindings, result/output components, defaults");

            // Invalid configurations must be rejected during parsing.
            var bad = Files.createTempDirectory("craftismine-bad-recipes");
            try {
                rejected(() -> parse(bad, "crafting/wrong.json", """
                    {"type":"minecraft:smelting","raw":[{"key":"I","id":"minecraft:paper"}],"ingredient":"I","result":{"id":"minecraft:paper"}}
                    """));
                rejected(() -> parse(bad, "crafting/unsupported.json", """
                    {"type":"minecraft:crafting_transmute","raw":[{"key":"I","id":"minecraft:paper"}],"ingredient":"I","result":{"id":"minecraft:paper"}}
                    """));
                rejected(() -> parse(bad, "crafting/unused_raw.json", """
                    {"type":"minecraft:crafting_shapeless","raw":[{"key":"A","id":"minecraft:paper"},{"key":"B","id":"minecraft:redstone"}],"ingredients":["A"],"result":{"id":"minecraft:paper"}}
                    """));
                rejected(() -> parse(bad, "crafting/missing_raw.json", """
                    {"type":"minecraft:crafting_shapeless","raw":[{"key":"A","id":"minecraft:paper"}],"ingredients":["B"],"result":{"id":"minecraft:paper"}}
                    """));
                rejected(() -> parse(bad, "crafting/dupe_raw.json", """
                    {"type":"minecraft:crafting_shapeless","raw":[{"key":"A","id":"minecraft:paper"},{"key":"A","id":"minecraft:redstone"}],"ingredients":["A"],"result":{"id":"minecraft:paper"}}
                    """));
                rejected(() -> parse(bad, "brewing/result.json", """
                    {"type":"minecraft:brewing","raw":[{"key":"I","id":"minecraft:potion"},{"key":"R","id":"minecraft:redstone"}],"input":"I","reagent":"R","result":{"id":"minecraft:potion"}}
                    """));
                rejected(() -> parse(bad, "furnace/exp.json", """
                    {"type":"minecraft:smelting","raw":[{"key":"I","id":"minecraft:paper"}],"ingredient":"I","experience":-1,"result":{"id":"minecraft:paper"}}
                    """));
                rejected(() -> parse(bad, "stonecutting/no_raw.json", """
                    {"type":"minecraft:stonecutting","raw":[],"ingredient":"I","result":{"id":"minecraft:stone"}}
                    """));
            } finally { deleteTree(bad); }
        } finally { deleteTree(dir); }
        System.out.println("PASS recipe validation: folder/type mismatch, unsupported types, raw references, brewing output, numeric ranges");

        // Drop rules: probability, count, optional player-kill constraint and item references.
        var dropDir = Files.createTempDirectory("craftismine-drops");
        try {
            write(dropDir, "zombie.yml", """
                entity: minecraft:zombie
                drops:
                  - id: craftismine:token
                    unenchanted_chance: 0.25
                    enchanted_chance:
                      type: minecraft:linear
                      base: 0.35
                      per_level_above_first: 0.01
                    count: 2
                  - id: craftismine:cap
                    chance: 0.25
                    only_player_kill: true
                """);
            var rules = Config.readDrops(dropDir);
            assert rules.size()==1 && rules.getFirst().entity().equals("minecraft:zombie");
            var drops = rules.getFirst().drops();
            assert drops.size()==2 && drops.get(0).unenchantedChance()==0.25 && drops.get(0).count()==2
                && !drops.get(0).onlyPlayerKill() && drops.get(0).enchantedChance()!=null
                && Drops.effectiveChance(drops.get(0),0)==0.25
                && Drops.effectiveChance(drops.get(0),1)==0.35
                && Drops.effectiveChance(drops.get(0),2)==0.36
                && Drops.effectiveChance(drops.get(0),3)==0.37;
            assert drops.get(1).unenchantedChance()==0.25 && drops.get(1).enchantedChance()==null
                && drops.get(1).count()==1 && drops.get(1).onlyPlayerKill()
                && Drops.effectiveChance(drops.get(1),3)==0.25;
            Drops.validate(book, rules);
            for (var bad : List.of(
                    "entity: bad\ndrops:\n  - id: craftismine:token\n",
                    "entity: minecraft:zombie\ndrops:\n  - id: minecraft:paper\n",
                    "entity: minecraft:zombie\ndrops:\n  - id: craftismine:token\n    chance: 1.1\n",
                    "entity: minecraft:zombie\ndrops:\n  - id: craftismine:token\n    count: 0\n",
                    "entity: minecraft:zombie\ndrops:\n  - id: craftismine:token\n    count: 65\n",
                    "entity: minecraft:zombie\ndrops:\n  - id: craftismine:token\n    chance: 0.2\n    unenchanted_chance: 0.2\n",
                    "entity: minecraft:zombie\ndrops:\n  - id: craftismine:token\n    enchanted_chance:\n      type: minecraft:linear\n      base: 0.35\n",
                    "entity: minecraft:zombie\ndrops:\n  - id: craftismine:token\n    unenchanted_chance: 0.25\n    enchanted_chance:\n      type: minecraft:quadratic\n",
                    "entity: minecraft:zombie\ndrops:\n  - id: craftismine:token\n    unenchanted_chance: 0.25\n    enchanted_chance: 1.5\n",
                    "entity: minecraft:zombie\ndrops:\n  - id: craftismine:token\n    unenchanted_chance: 0.25\n    enchantment: minecraft:unbreaking\n",
                    "entity: minecraft:zombie\ndrops: []\n")) {
                var bd = Files.createTempDirectory("craftismine-bad-drops");
                try {
                    Files.writeString(bd.resolve("bad.yml"), bad);
                    rejected(() -> {
                        try { Drops.validate(book, Config.readDrops(bd)); }
                        catch (java.io.IOException e) { throw new IllegalStateException(e); }
                    });
                } finally { deleteTree(bd); }
            }
            var bd = Files.createTempDirectory("craftismine-unknown-drop");
            try {
                Files.writeString(bd.resolve("bad.yml"),
                    "entity: minecraft:zombie\ndrops:\n  - id: craftismine:missing\n");
                rejected(() -> {
                    try { Drops.validate(book, Config.readDrops(bd)); }
                    catch (java.io.IOException e) { throw new IllegalStateException(e); }
                });
            } finally { deleteTree(bd); }
        } finally { deleteTree(dropDir); }
        System.out.println("PASS drop rules: chance/count bounds, refs, player-kill flag, unknown item rejection");

        // Old YAML shape must not be silently accepted.
        var old = Files.createTempDirectory("craftismine-old-yaml");
        try {
            Files.writeString(old.resolve("cap.yml"), """
                schema: 1
                id: craftismine:cap
                revision: 1
                enabled: true
                material: LEATHER_HELMET
                display: 测试帽
                slot: HEAD
                java_model: minecraft:leather_helmet
                bedrock_id: craftismine:cap
                effects: []
                """);
            rejected(() -> { try { Config.readItems(old); } catch (java.io.IOException e) { throw new IllegalStateException(e); } });
        } finally { deleteTree(old); }
        System.out.println("PASS old inline-recipe YAML is rejected (no migration)");

        // API identity and cues still work with the new DEFINITION origin.
        var item = new Identity("craftismine:cap", Origin.DEFINITION);
        var current = new AtomicReference<DogContextProvider>();
        Gate gate = new Gate(current::get);
        current.set(provider(Area.SURVIVAL,false));
        var session = new Session((id,trigger) -> gate.check(id,W,trigger));
        var count = new AtomicInteger();
        Runnable wear = () -> session.wear(P,item,new WearCue(1),10,
            effect -> { count.incrementAndGet(); return count::decrementAndGet; });
        wear.run(); wear.run(); assert count.get()==1;
        current.set(provider(Area.WARZONE,false)); wear.run(); assert count.get()==0;
        current.set(provider(Area.SURVIVAL,false)); wear.run(); assert count.get()==1;
        session.retain(P,Set.of()); assert count.get()==0;
        session.clear(); session.clear(); assert count.get()==0;
        Session.Handler<HitCue> hit = cue -> { count.incrementAndGet(); return () -> {}; };
        session.hit(P,item,new HitCue(1),3,false,hit);
        assert count.get()==1;
        session.hit(P,item,new HitCue(1),3,true,hit);
        current.set(provider(Area.WARZONE,false));
        session.hit(P,item,new HitCue(1),3,false,hit);
        assert count.get()==1;
        System.out.println("PASS API definition/origin + session cues");

        assert !Main.permitted(false,true,"give") && !Main.permitted(true,false,"give");
        assert Main.permitted(true,true,"give") && Main.permitted(true,false,"check");
        var tabIds = List.of("craftismine:cap","craftismine:token");
        var tabTriggers = Arrays.stream(Trigger.values()).map(t -> t.name().toLowerCase(Locale.ROOT)).toList();
        assert Main.tabComplete(new String[]{"g"}, tabIds, tabTriggers, true, true, true).equals(List.of("give"));
        assert Main.tabComplete(new String[]{"give","craft"}, tabIds, tabTriggers, true, true, true).equals(tabIds);
        assert Main.tabComplete(new String[]{"give",""}, tabIds, tabTriggers, true, false, true).isEmpty();
        assert Main.tabComplete(new String[]{"why","h"}, tabIds, tabTriggers, true, false, true).equals(List.of("hit"));
        assert Main.tabComplete(new String[]{"inspect"}, tabIds, tabTriggers, true, true, false).isEmpty();
        assert Main.tabComplete(new String[]{"check"}, tabIds, tabTriggers, true, true, false).equals(List.of("check"));
        assert Main.tabComplete(new String[]{"give","craft"}, tabIds, tabTriggers, false, true, true).isEmpty();
        var once = new Once<Object>();
        var e = new Object();
        assert once.first(e) && !once.first(e) && once.first(new Object());
        System.out.println("PASS command permissions and event dedup");

        // Service lifecycle smoke test.
        Map<Object,Object> registry = new HashMap<>();
        var services = (ServicesManager) Proxy.newProxyInstance(Regression.class.getClassLoader(),
            new Class[]{ServicesManager.class},(proxy,method,args) -> switch(method.getName()) {
                case "register" -> registry.put(args[0],args[1]);
                case "load" -> registry.get(args[0]);
                case "unregister" -> registry.remove(args[0],args[1]);
                default -> throw new AssertionError(method);
            });
        catalog.install(book);
        var endpoint = new Endpoint(catalog,services,id -> {});
        endpoint.start(services,null);
        var api = services.load(CraftisMine.class);
        assert api.version()==2 && api.find("craftismine:cap").isPresent();
        endpoint.stop(services);
        assert services.load(CraftisMine.class)==null;
        rejected(api::definitions);
        System.out.println("PASS simulated service discovery, unregister, stale API");
    }

    private static Definition withEnabled(Definition d, boolean enabled) {
        return new Definition(d.id(), enabled, d.material(), d.components(), d.slot(), d.effects());
    }

    private static void write(Path root, String relative, String text) throws Exception {
        var path = root.resolve(relative);
        Files.createDirectories(path.getParent());
        Files.writeString(path, text);
    }

    private static RecipeSpec byKey(List<RecipeSpec> recipes, String key) {
        return recipes.stream().filter(r -> r.key().equals(key)).findFirst().orElseThrow();
    }

    private static void parse(Path root, String relative, String text) {
        try { write(root, relative, text); } catch (Exception e) { throw new IllegalStateException(e); }
        try { Config.readRecipes(root); } catch (java.io.IOException e) { throw new IllegalStateException(e); }
    }

    private static void deleteTree(Path root) throws Exception {
        if (!Files.exists(root)) return;
        try (var paths = Files.walk(root)) {
            for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
    }
}
