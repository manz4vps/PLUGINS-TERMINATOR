package net.nuggetmc.tplus.bot;

import net.nuggetmc.tplus.TerminatorPlus;
import net.nuggetmc.tplus.api.Terminator;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Monster;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Vector;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

/** Main-thread controller for following and protecting players with original Terminator entities. */
public final class TerminatorAIController implements Listener {
    private final TerminatorPlus plugin;
    private final Map<UUID, UUID> followTargets = new ConcurrentHashMap<>();
    private final Map<UUID, UUID> combatTargets = new ConcurrentHashMap<>();
    private final Map<UUID, Long> attackCooldown = new HashMap<>();
    private BukkitTask task;
    private final long tickPeriod;
    private final double followStopDistance;
    private final double combatRange;
    private final long attackCooldownMs;
    private final int maxSearchDistance;
    private final int maxVisitedNodes;

    public TerminatorAIController(TerminatorPlus plugin) {
        this.plugin = plugin;
        this.tickPeriod = Math.max(1, plugin.getConfig().getLong("ai.tick-period", 2));
        this.followStopDistance = Math.max(1.5, plugin.getConfig().getDouble("ai.follow-stop-distance", 3.2));
        this.combatRange = Math.max(2.0, plugin.getConfig().getDouble("ai.combat-range", 3.4));
        this.attackCooldownMs = Math.max(250, plugin.getConfig().getLong("ai.attack-cooldown-ms", 850));
        this.maxSearchDistance = Math.max(8, plugin.getConfig().getInt("ai.pathfinding.max-search-distance", 36));
        this.maxVisitedNodes = Math.max(40, plugin.getConfig().getInt("ai.pathfinding.max-visited-nodes", 180));
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, tickPeriod, tickPeriod);
    }
    public void shutdown() {
        if (task != null) task.cancel();
        task = null;
        followTargets.clear(); combatTargets.clear(); attackCooldown.clear();
    }
    public void follow(Terminator bot, Player player) { followTargets.put(bot.getGameProfile().getId(), player.getUniqueId()); bot.setTargetPlayer(player.getUniqueId()); }
    public void stop(Terminator bot) { followTargets.remove(bot.getGameProfile().getId()); combatTargets.remove(bot.getGameProfile().getId()); bot.setTargetPlayer(null); }
    public boolean isFollowing(Terminator bot) { return followTargets.containsKey(bot.getGameProfile().getId()); }

    @EventHandler public void onPlayerAttack(EntityDamageByEntityEvent event) {
        if (!(event.getDamager() instanceof Player player) || !(event.getEntity() instanceof Monster)) return;
        assignNearbyBots(player, event.getEntity());
    }
    @EventHandler public void onPlayerDamaged(EntityDamageByEntityEvent event) {
        if (!(event.getEntity() instanceof Player player) || !(event.getDamager() instanceof Monster)) return;
        assignNearbyBots(player, event.getDamager());
    }
    @EventHandler public void onQuit(PlayerQuitEvent event) {
        followTargets.entrySet().removeIf(e -> e.getValue().equals(event.getPlayer().getUniqueId()));
        combatTargets.entrySet().removeIf(e -> e.getValue().equals(event.getPlayer().getUniqueId()));
    }
    private void assignNearbyBots(Player owner, Entity enemy) {
        for (Terminator bot : plugin.getManager().fetch()) {
            if (!bot.isBotAlive() || !bot.getLocation().getWorld().equals(owner.getWorld())) continue;
            UUID targetOwner = followTargets.get(bot.getGameProfile().getId());
            if (targetOwner != null && targetOwner.equals(owner.getUniqueId()) && bot.getLocation().distanceSquared(owner.getLocation()) <= 40 * 40)
                combatTargets.put(bot.getGameProfile().getId(), enemy.getUniqueId());
        }
    }

    private void tick() {
        for (Terminator bot : plugin.getManager().fetch()) {
            if (!bot.isBotAlive()) continue;
            UUID id = bot.getGameProfile().getId();
            Player owner = Bukkit.getPlayer(followTargets.get(id));
            if (owner == null || !owner.isOnline() || !owner.getWorld().equals(bot.getLocation().getWorld())) { combatTargets.remove(id); continue; }
            Entity target = Bukkit.getEntity(combatTargets.get(id));
            if (!(target instanceof LivingEntity living) || !living.isValid() || living.isDead()) {
                target = null; combatTargets.remove(id);
            }
            if (target == null && bot.getLocation().distanceSquared(owner.getLocation()) < 18 * 18) {
                target = owner.getNearbyEntities(12, 6, 12).stream().filter(e -> e instanceof Monster && e.isValid())
                        .min(Comparator.comparingDouble(e -> e.getLocation().distanceSquared(owner.getLocation()))).orElse(null);
            }
            if (target != null && target.getWorld().equals(bot.getLocation().getWorld())) {
                double d2 = bot.getLocation().distanceSquared(target.getLocation());
                if (d2 <= combatRange * combatRange) {
                    long now = System.currentTimeMillis();
                    if (now - attackCooldown.getOrDefault(id, 0L) >= attackCooldownMs) {
                        bot.attack(target); attackCooldown.put(id, now);
                    }
                } else navigate(bot, target.getLocation(), 2.3);
            } else {
                double d2 = bot.getLocation().distanceSquared(owner.getLocation());
                if (d2 > followStopDistance * followStopDistance) navigate(bot, owner.getLocation(), 2.5);
            }
        }
    }

    private void navigate(Terminator bot, Location destination, double stopDistance) {
        Location start = bot.getLocation();
        if (start.getWorld() != destination.getWorld()) return;
        if (start.distanceSquared(destination) <= stopDistance * stopDistance) return;
        Location waypoint = findWaypoint(start, destination);
        if (waypoint == null) waypoint = destination;
        Vector direction = waypoint.toVector().subtract(start.toVector()); direction.setY(0);
        if (direction.lengthSquared() < 0.04) return;
        direction.normalize().multiply(0.12);
        bot.faceLocation(new Location(start.getWorld(), waypoint.getX(), start.getY(), waypoint.getZ()));
        Block feet = start.clone().add(direction.getX() * 1.2, 0, direction.getZ() * 1.2).getBlock();
        if (feet.getType().isSolid() && bot.isBotOnGround()) bot.jump();
        else if (!feet.getRelative(0, -1, 0).getType().isSolid() && bot.isBotOnGround()) {
            // Do not place blocks automatically: player-owned builds and protected regions are unknown.
            direction.multiply(0.25);
        }
        bot.walk(direction);
    }

    /** Bounded local A* over safe, two-block-high walkable cells; all world access stays on server thread. */
    private Location findWaypoint(Location from, Location to) {
        int sx = from.getBlockX(), sy = from.getBlockY(), sz = from.getBlockZ();
        int tx = to.getBlockX(), tz = to.getBlockZ();
        if (Math.abs(tx - sx) + Math.abs(tz - sz) > maxSearchDistance) return to;
        record Node(int x, int y, int z, double g, double f, Node parent) {}
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(Node::f));
        Set<String> closed = new HashSet<>();
        open.add(new Node(sx, sy, sz, 0, Math.abs(tx-sx)+Math.abs(tz-sz), null));
        Node best = null; int visited = 0;
        int[][] dirs = {{1,0},{-1,0},{0,1},{0,-1}};
        while (!open.isEmpty() && visited++ < maxVisitedNodes) {
            Node n = open.poll(); String key = n.x()+":"+n.y()+":"+n.z();
            if (!closed.add(key)) continue;
            if (Math.abs(n.x()-tx)+Math.abs(n.z()-tz) <= 2) { best=n; break; }
            for (int[] d : dirs) for (int dy=-1; dy<=1; dy++) {
                int x=n.x()+d[0], y=n.y()+dy, z=n.z()+d[1];
                if (!safeCell(from, x,y,z)) continue;
                double g=n.g()+1+(dy==0?0:0.65);
                double h=Math.abs(x-tx)+Math.abs(z-tz)+Math.abs(y-to.getBlockY())*1.5;
                open.add(new Node(x,y,z,g,g+h,n));
            }
        }
        if (best == null) return null;
        while (best.parent()!=null && best.parent().parent()!=null) best=best.parent();
        return new Location(from.getWorld(), best.x()+0.5, best.y(), best.z()+0.5);
    }
    private boolean safeCell(Location origin, int x, int y, int z) {
        Block feet=origin.getWorld().getBlockAt(x,y,z), head=feet.getRelative(0,1,0), floor=feet.getRelative(0,-1,0);
        return feet.isPassable() && head.isPassable() && floor.getType().isSolid()
                && floor.getType()!=Material.MAGMA_BLOCK && floor.getType()!=Material.CACTUS
                && feet.getType()!=Material.LAVA && feet.getType()!=Material.FIRE && feet.getType()!=Material.CAMPFIRE;
    }
}
