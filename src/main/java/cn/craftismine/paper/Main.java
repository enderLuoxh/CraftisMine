package cn.craftismine.paper;

import cn.craftismine.api.*;
import cn.craftismine.api.CraftisMine.*;
import cn.craftismine.rules.*;
import io.papermc.paper.event.entity.EntityEquipmentChangedEvent;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.*;
import org.bukkit.command.*;
import org.bukkit.entity.Player;
import org.bukkit.event.*;
import org.bukkit.event.entity.*;
import org.bukkit.event.player.*;
import org.bukkit.event.server.*;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.plugin.java.JavaPlugin;
import java.util.*;

public final class Main extends JavaPlugin implements Listener, TabExecutor {
    private final Catalog catalog = new Catalog();
    private final Recipes recipes = new Recipes();
    private final Drops drops = new Drops(catalog);
    private final Session session = new Session(this::livePolicy);

    private Decision livePolicy(UUID id, Trigger trigger) {
        Player player = Bukkit.getPlayer(id);
        return player == null ? new Decision(Reason.OFFLINE) : api.policy(player,trigger);
    }
    private final Once<EntityDamageByEntityEvent> seen = new Once<>();
    private final Map<UUID,Object> epochs = new HashMap<>();
    private final Set<UUID> pending = new HashSet<>();
    private Endpoint api;

    @Override public void onEnable() {
        if (!getDataFolder().toPath().resolve("items").toFile().exists())
            for (String file : List.of("cap","hand","token")) saveResource("items/"+file+".yml",false);
        getDataFolder().toPath().resolve("recipes").toFile().mkdirs();
        getDataFolder().toPath().resolve("drops").toFile().mkdirs();
        api = new Endpoint(catalog,getServer().getServicesManager(),this::invalidate);
        try { load(false); }
        catch (Exception ex) { getLogger().severe("Empty registry. "+ex.getMessage()); }
        getServer().getPluginManager().registerEvents(this,this);
        getServer().getPluginManager().registerEvents(new RecipeIsolation(catalog,recipes),this);
        getServer().getPluginManager().registerEvents(drops,this);
        api.start(getServer().getServicesManager(),this);
        // Other plugins/datapack reloads may append recipes after ours; keep our matches last.
        getServer().getScheduler().runTaskTimer(this,recipes::ensurePriority,1L,100L);
        reset();
        getServer().getScheduler().runTaskTimer(this,() -> {
            if (!catalog.current().isEmpty()) Bukkit.getOnlinePlayers().forEach(this::sync);
        },40L,40L);
    }

    @Override public void onDisable() {
        if (api!=null) api.stop(getServer().getServicesManager());
        session.clear();
        recipes.clear();
        epochs.clear();
        pending.clear();
        seen.clear();
    }

    private void load(boolean dry) throws Exception {
        var definitions = Config.readItems(getDataFolder().toPath().resolve("items"));
        var recipeSpecs = Config.readRecipes(getDataFolder().toPath().resolve("recipes"));
        var dropRules = Config.readDrops(getDataFolder().toPath().resolve("drops"));
        var active = catalog.validate(definitions,Items::material);
        var prepared = recipes.prepare(active,recipeSpecs);
        Drops.validate(active,dropRules);
        if (dry) return;
        recipes.install(prepared);
        catalog.install(active);
        drops.install(dropRules);
    }

    private void reset() {
        session.clear();
        epochs.clear();
        Bukkit.getOnlinePlayers().forEach(p -> queue(p.getUniqueId()));
    }
    private void invalidate(UUID id) {
        session.revoke(id);
        epochs.remove(id);
        queue(id);
    }
    private void queue(UUID id) {
        if (!pending.add(id)) return;
        Bukkit.getScheduler().runTask(this,() -> {
            pending.remove(id);
            var player = Bukkit.getPlayer(id);
            if (player!=null) sync(player);
        });
    }
    private void sync(Player p) {
        UUID id = p.getUniqueId();
        if (!p.isOnline() || p.isDead() || catalog.current().isEmpty()) {
            session.revoke(id);
            return;
        }
        var worn = new HashSet<String>();
        var bySlot = new EnumMap<Slot,Optional<Identity>>(Slot.class);
        for (var d : catalog.current().values()) {
            for (var effect : d.effects()) if (effect instanceof WearCue cue) {
                var item = bySlot.computeIfAbsent(d.slot(), slot ->
                    api.identify(p.getInventory().getItem(EquipmentSlot.valueOf(slot.name()))))
                    .filter(i -> i.id().equals(d.id()));
                if (item.isEmpty()) continue;
                worn.add(d.id());
                session.wear(id,item.get(),cue,p.getFoodLevel(),ignored -> {
                    var bar = BossBar.bossBar(Items.displayName(d),1,BossBar.Color.BLUE,BossBar.Overlay.PROGRESS);
                    p.showBossBar(bar);
                    return () -> p.hideBossBar(bar);
                });
            }
        }
        session.retain(id,worn);
    }

    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void hit(EntityDamageByEntityEvent e) {
        if (!(e.getDamager() instanceof Player p) || e.isCancelled() || !seen.first(e)
                || catalog.current().isEmpty()) return;
        var identity = api.identify(p.getInventory().getItemInMainHand());
        if (identity.isEmpty()) return;
        var d = catalog.current().get(identity.get().id());
        if (d.slot()!=Slot.HAND || !api.policy(p,Trigger.HIT).allowed()) return;
        UUID id = p.getUniqueId(), world = p.getWorld().getUID();
        var epoch = epochs.computeIfAbsent(id,unused -> new Object());
        Bukkit.getScheduler().runTask(this,() -> {
            if (e.isCancelled() || !p.isOnline() || epoch!=epochs.get(id) || !world.equals(p.getWorld().getUID())
                || !identity.equals(api.identify(p.getInventory().getItemInMainHand()))) return;
            for (var effect : d.effects()) if (effect instanceof HitCue cue)
                session.hit(id,identity.get(),cue,e.getFinalDamage(),e.isCancelled(),
                    ignored -> {
                        p.sendActionBar(Items.displayName(d).append(Component.text(" · 命中")));
                        return () -> {};
                    });
        });
    }

    @EventHandler public void equipment(EntityEquipmentChangedEvent e) {
        if (e.getEntity() instanceof Player p) {
            epochs.remove(p.getUniqueId());
            sync(p);
            queue(p.getUniqueId());
        }
    }
    @EventHandler public void world(PlayerChangedWorldEvent e) { invalidate(e.getPlayer().getUniqueId()); }
    @EventHandler public void join(PlayerJoinEvent e) { invalidate(e.getPlayer().getUniqueId()); }
    @EventHandler public void respawn(PlayerRespawnEvent e) { invalidate(e.getPlayer().getUniqueId()); }
    @EventHandler(priority=EventPriority.MONITOR,ignoreCancelled=true)
    public void death(PlayerDeathEvent e) { invalidate(e.getEntity().getUniqueId()); }
    @EventHandler public void quit(PlayerQuitEvent e) {
        var id = e.getPlayer().getUniqueId();
        session.revoke(id);
        epochs.remove(id);
    }
    @EventHandler public void added(ServiceRegisterEvent e) {
        if (e.getProvider().getService()==DogContextProvider.class) reset();
    }
    @EventHandler public void removed(ServiceUnregisterEvent e) {
        if (e.getProvider().getService()==DogContextProvider.class) reset();
    }
    @EventHandler public void disabled(PluginDisableEvent e) {
        if (e.getPlugin().getName().equals("DogServerCore")) reset();
    }

    static boolean permitted(boolean admin, boolean demo, String action) {
        return admin && (!"give".equals(action) || demo);
    }

    @Override public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        return tabComplete(args, catalog.current().keySet(),
            Arrays.stream(Trigger.values()).map(t -> t.name().toLowerCase(Locale.ROOT)).toList(),
            sender.hasPermission("craftismine.admin"), sender.hasPermission("craftismine.demo"),
            sender instanceof Player);
    }

    /** Pure completion logic, kept separate so it can be regression-tested without a server. */
    static List<String> tabComplete(String[] args, Collection<String> itemIds, Collection<String> triggers,
                                    boolean admin, boolean demo, boolean player) {
        if (!admin) return List.of();
        String prefix = args.length == 0 ? "" : args[0].toLowerCase(Locale.ROOT);
        if (args.length <= 1) {
            var actions = new ArrayList<>(List.of("check", "reload", "list", "recipes"));
            if (player) {
                actions.add("inspect");
                actions.add("why");
                if (demo) actions.add("give");
            }
            return actions.stream().filter(a -> a.startsWith(prefix)).sorted().toList();
        }
        String action = args[0].toLowerCase(Locale.ROOT);
        if (args.length != 2) return List.of();
        String value = args[1].toLowerCase(Locale.ROOT);
        if (action.equals("give") && player && demo) {
            return itemIds.stream().filter(id -> id.toLowerCase(Locale.ROOT).startsWith(value)).sorted().toList();
        }
        if (action.equals("why") && player) {
            return triggers.stream().filter(t -> t.toLowerCase(Locale.ROOT).startsWith(value)).sorted().toList();
        }
        return List.of();
    }

    @Override public boolean onCommand(CommandSender sender,Command command,String label,String[] args) {
        if (args.length==0) return false;
        String action = args[0].toLowerCase(Locale.ROOT);
        if (!permitted(sender.hasPermission("craftismine.admin"),sender.hasPermission("craftismine.demo"),action)) {
            sender.sendMessage("权限不足");
            return true;
        }
        try {
            switch (action) {
                case "check" -> { load(true); sender.sendMessage("配置有效，未检查客户端素材"); }
                case "reload" -> { load(false); reset(); sender.sendMessage("已加载 "+catalog.current().size()); }
                case "list" -> sender.sendMessage(catalog.current().keySet().toString());
                case "recipes" -> {
                    var active = recipes.snapshot();
                    if (active.isEmpty()) sender.sendMessage("当前没有已注册配方");
                    else sender.sendMessage(active.entrySet().stream().map(e -> {
                        var r = e.getValue();
                        var kind = switch (r) {
                            case org.bukkit.inventory.ShapedRecipe shaped -> "有序 " + shaped.getShape().length + "x" + shaped.getShape()[0].length();
                            case org.bukkit.inventory.ShapelessRecipe ignored -> "无序";
                            case org.bukkit.inventory.BrewingRecipe ignored -> "酿造台";
                            case org.bukkit.inventory.SmithingTransformRecipe ignored -> "锻造台";
                            case org.bukkit.inventory.StonecuttingRecipe ignored -> "切石机";
                            case org.bukkit.inventory.FurnaceRecipe cooking -> "熔炉 " + cooking.getCookingTime() + "t";
                            case org.bukkit.inventory.BlastingRecipe cooking -> "高炉 " + cooking.getCookingTime() + "t";
                            case org.bukkit.inventory.SmokingRecipe cooking -> "烟熏炉 " + cooking.getCookingTime() + "t";
                            case org.bukkit.inventory.CampfireRecipe cooking -> "营火 " + cooking.getCookingTime() + "t";
                            default -> r.getClass().getSimpleName();
                        };
                        return e.getKey() + " [" + kind + "] -> " + r.getResult().getType().name() + " x" + r.getResult().getAmount();
                    }).toList().toString());
                }
                default -> {
                    if (!(sender instanceof Player p)) return false;
                    switch (action) {
                        case "inspect" -> sender.sendMessage(api.identify(p.getInventory().getItemInMainHand())
                            .map(Object::toString).orElse("未识别"));
                        case "why" -> {
                            var trigger = args.length==1 ? Trigger.PASSIVE : Trigger.valueOf(args[1].toUpperCase(Locale.ROOT));
                            sender.sendMessage(trigger+" "+api.policy(p,trigger).reason());
                        }
                        case "give" -> {
                            if (args.length!=2) return false;
                            var stack = api.create(args[1]).orElseThrow(() -> new IllegalArgumentException("未知或未启用"));
                            if (!p.getInventory().addItem(stack).isEmpty()) sender.sendMessage("背包已满");
                        }
                        default -> { return false; }
                    }
                }
            }
        } catch (Exception ex) { sender.sendMessage("失败 "+ex.getMessage()); }
        return true;
    }
}
