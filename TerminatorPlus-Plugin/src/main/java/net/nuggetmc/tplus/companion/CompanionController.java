package net.nuggetmc.tplus.companion;

import net.nuggetmc.tplus.TerminatorPlus;
import net.nuggetmc.tplus.api.Terminator;
import net.nuggetmc.tplus.navigation.Pathfinder;
import net.nuggetmc.tplus.navigation.Pathfinder.Pos;
import net.nuggetmc.tplus.navigation.WorldTerrain;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.*;

/** Satu task untuk semua Terminator pendamping: follow, come, dan bertarung. */
public final class CompanionController implements Listener {

    private static final class State {
        UUID follow;          // player yang diikuti
        Location come;        // tujuan sekali jalan
        LivingEntity enemy;   // monster yang sedang dilawan
        List<Pos> path = List.of();
        int index, sinceRepath = 1000, sinceAttack = 1000;
        boolean complete = true;
    }

    private final TerminatorPlus plugin;
    private final Map<Terminator, State> states = new HashMap<>();
    private final Map<Block, BukkitTask> pillars = new HashMap<>();
    private final BukkitTask task;

    public CompanionController(TerminatorPlus plugin) {
        this.plugin = plugin;
        this.task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 1, 1);
    }

    // ---------- Dipakai command ----------

    private State control(Terminator bot) {
        plugin.getManager().getAgent().getControlled().add(bot);
        return states.computeIfAbsent(bot, b -> new State());
    }

    public void idle(Terminator bot) {
        State s = control(bot);
        s.follow = null;
        s.come = null;
        s.enemy = null;
        s.path = List.of();
        bot.setVelocity(new Vector());
    }

    public void follow(Terminator bot, Player player) {
        idle(bot);
        states.get(bot).follow = player.getUniqueId();
    }

    public void come(Terminator bot, Location location) {
        idle(bot);
        states.get(bot).come = location.clone();
    }

    /** Kembalikan bot ke AI bawaan TerminatorPlus. */
    public void release(Terminator bot) {
        states.remove(bot);
        plugin.getManager().getAgent().getControlled().remove(bot);
    }

    public String describe(Terminator bot) {
        State s = states.get(bot);
        if (s == null) return "AI bawaan";
        String text = "diam";
        if (s.follow != null) {
            Player p = Bukkit.getPlayer(s.follow);
            text = p == null ? "menunggu player online" : "mengikuti " + p.getName();
        } else if (s.come != null) {
            text = "menuju lokasi";
        }
        if (s.enemy != null) text += ", melawan " + s.enemy.getType().name().toLowerCase();
        if (!s.complete) text += " (jalur penuh tidak ditemukan)";
        return text;
    }

    public void shutdown() {
        task.cancel();
        new ArrayList<>(states.keySet()).forEach(this::release);
        pillars.forEach((block, removal) -> {
            removal.cancel();
            clearPillar(block);
        });
        pillars.clear();
    }

    // ---------- Loop ----------

    private void tick() {
        Iterator<Map.Entry<Terminator, State>> it = states.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Terminator, State> entry = it.next();
            Terminator bot = entry.getKey();
            if (!bot.isBotAlive() || !plugin.getManager().fetch().contains(bot)) {
                plugin.getManager().getAgent().getControlled().remove(bot);
                it.remove();
                continue;
            }
            update(bot, entry.getValue());
        }
    }

    private void update(Terminator bot, State s) {
        s.sinceRepath++;
        s.sinceAttack++;
        Location loc = bot.getLocation();
        Player player = s.follow == null ? null : Bukkit.getPlayer(s.follow);
        if (player != null && (!player.getWorld().equals(loc.getWorld()) || player.isDead())) player = null;

        if (s.enemy != null && (player == null || !s.enemy.isValid() || s.enemy.isDead()
                || !s.enemy.getWorld().equals(loc.getWorld())
                || s.enemy.getLocation().distance(player.getLocation())
                > plugin.getConfig().getDouble("combat.max-chase-distance", 16))) {
            s.enemy = null;
        }

        Location goal;
        double stopAt;
        if (s.enemy != null) {
            goal = s.enemy.getLocation();
            stopAt = plugin.getConfig().getDouble("combat.attack-range", 3);
            if (loc.distance(goal) <= stopAt && bot.getBukkitEntity().hasLineOfSight(s.enemy)) {
                if (s.sinceAttack >= plugin.getConfig().getInt("combat.attack-cooldown-ticks", 12)) {
                    s.sinceAttack = 0;
                    bot.attack(s.enemy);
                }
                return;
            }
        } else if (player != null) {
            goal = player.getLocation();
            stopAt = plugin.getConfig().getDouble("follow.distance", 3);
            if (loc.distance(goal) <= stopAt && bot.getBukkitEntity().hasLineOfSight(player)) {
                if (bot.tickDelay(5)) bot.faceLocation(player.getLocation().clone().add(0, 0.9, 0));
                return;
            }
        } else if (s.come != null && s.come.getWorld().equals(loc.getWorld())) {
            goal = s.come;
            if (loc.distance(goal) <= 1.2) {
                s.come = null;
                return;
            }
        } else {
            return;
        }
        walk(bot, s, loc, goal);
    }

    private void walk(Terminator bot, State s, Location loc, Location goal) {
        double speed = Math.max(0.1, Math.min(0.35, plugin.getConfig().getDouble("follow.speed", 0.25)));

        if (bot.isBotInWater()) {
            Vector swim = horizontal(goal.getX() - loc.getX(), goal.getZ() - loc.getZ(), speed);
            bot.setVelocity(swim.setY(0.1));
            return;
        }
        if (!bot.isBotOnGround()) return;

        boolean finished = s.index >= s.path.size();
        int interval = Math.max(5, plugin.getConfig().getInt("follow.repath-ticks", 10));
        if (s.sinceRepath >= interval || (finished && s.sinceRepath >= 5)) {
            repath(s, loc, goal);
        }

        // Lewati titik yang sudah dicapai.
        while (s.index < s.path.size()) {
            Pos p = s.path.get(s.index);
            if (Math.abs(p.x() + 0.5 - loc.getX()) < 0.35 && Math.abs(p.z() + 0.5 - loc.getZ()) < 0.35
                    && Math.abs(p.y() - loc.getY()) < 1.1) {
                s.index++;
            } else {
                break;
            }
        }

        if (s.index >= s.path.size()) {
            if (!s.complete) pillar(bot, loc, goal);
            return;
        }

        Pos next = s.path.get(s.index);
        double dx = next.x() + 0.5 - loc.getX(), dz = next.z() + 0.5 - loc.getZ();
        bot.faceLocation(new Location(loc.getWorld(), next.x() + 0.5, loc.getY() + 0.9, next.z() + 0.5));
        if (next.y() > loc.getY() + 0.6) {
            bot.jump(horizontal(dx, dz, Math.min(speed, 0.2)).setY(0.42));
        } else {
            // Gesekan tanah membagi dua kecepatan, jadi diberi dua kali.
            bot.setVelocity(horizontal(dx, dz, Math.min(speed * 2, Math.hypot(dx, dz) * 2)));
        }
    }

    private static Vector horizontal(double x, double z, double length) {
        Vector v = new Vector(x, 0, z);
        return v.lengthSquared() < 1.0E-6 ? new Vector() : v.normalize().multiply(length);
    }

    private void repath(State s, Location loc, Location goal) {
        WorldTerrain terrain = new WorldTerrain(loc.getWorld());
        Pathfinder finder = new Pathfinder(terrain,
                Math.min(10000, plugin.getConfig().getInt("follow.max-path-nodes", 2000)),
                plugin.getConfig().getInt("follow.max-drop", 3));
        Pathfinder.Result result = finder.find(feet(terrain, loc), feet(terrain, goal));
        s.path = result.path();
        s.complete = result.complete();
        s.index = 1; // titik 0 adalah posisi sekarang
        s.sinceRepath = 0;
    }

    private static Pos feet(WorldTerrain terrain, Location l) {
        int x = l.getBlockX(), y = (int) Math.floor(l.getY() + 0.01), z = l.getBlockZ();
        if (terrain.solid(x, y, z)) y++; // berdiri di slab, soul sand, dll.
        return new Pos(x, y, z);
    }

    // ---------- Pijakan sementara ----------

    private void pillar(Terminator bot, Location loc, Location goal) {
        if (!plugin.getConfig().getBoolean("blocks.allow-pillar", true)) return;
        if (goal.getY() - loc.getY() < 2 || Math.hypot(goal.getX() - loc.getX(), goal.getZ() - loc.getZ()) > 2.5) return;
        Block block = loc.getBlock();
        if (!block.getType().isAir() || !block.getRelative(0, 2, 0).isPassable()
                || !block.getRelative(0, 3, 0).isPassable()) return;
        bot.jump();
        Bukkit.getScheduler().runTaskLater(plugin, () -> place(bot, block), 6);
    }

    private void place(Terminator bot, Block block) {
        if (!plugin.isEnabled() || !bot.isBotAlive() || !block.getType().isAir()
                || bot.getLocation().getY() < block.getY() + 0.9) return;
        Material material = Material.matchMaterial(plugin.getConfig().getString("blocks.material", "COBBLESTONE"));
        if (material == null || !material.isBlock() || !material.isSolid()) material = Material.COBBLESTONE;
        // Beri kesempatan plugin proteksi membatalkan.
        EntityChangeBlockEvent event = new EntityChangeBlockEvent(bot.getBukkitEntity(), block, material.createBlockData());
        Bukkit.getPluginManager().callEvent(event);
        if (event.isCancelled()) return;
        block.setType(material);
        long ticks = 20L * Math.max(1, plugin.getConfig().getInt("blocks.lifetime-seconds", 15));
        pillars.put(block, Bukkit.getScheduler().runTaskLater(plugin, () -> {
            pillars.remove(block);
            clearPillar(block);
        }, ticks));
    }

    private void clearPillar(Block block) {
        block.setType(Material.AIR);
    }

    /** Pijakan sementara tidak boleh bisa dipanen. */
    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent event) {
        BukkitTask removal = pillars.remove(event.getBlock());
        if (removal != null) {
            removal.cancel();
            event.setDropItems(false);
        }
    }

    // ---------- Bantu dan proteksi ----------

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageByEntityEvent event) {
        Entity attacker = event.getDamager();
        if (attacker instanceof Projectile projectile && projectile.getShooter() instanceof Entity shooter) {
            attacker = shooter;
        }
        Entity victim = event.getEntity();

        if (attacker instanceof Player player && victim instanceof Enemy && victim instanceof LivingEntity enemy
                && plugin.getConfig().getBoolean("combat.assist-player", true)) {
            engage(player, enemy, false);
        } else if (victim instanceof Player player && attacker instanceof Enemy && attacker instanceof LivingEntity enemy
                && plugin.getConfig().getBoolean("combat.protect-player", true)) {
            engage(player, enemy, true);
        }
    }

    private void engage(Player player, LivingEntity enemy, boolean protect) {
        states.values().forEach(s -> {
            // Ancaman terhadap player diprioritaskan.
            if (player.getUniqueId().equals(s.follow) && (protect || s.enemy == null)) s.enemy = enemy;
        });
    }
}
