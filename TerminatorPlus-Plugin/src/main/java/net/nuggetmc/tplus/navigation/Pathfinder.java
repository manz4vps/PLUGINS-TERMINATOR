package net.nuggetmc.tplus.navigation;

import java.util.*;

/**
 * A* di atas grid blok, tanpa ketergantungan Bukkit.
 * Posisi = blok tempat kaki NPC berada.
 */
public final class Pathfinder {

    /** Diimplementasikan oleh adapter dunia (Bukkit World atau dunia tiruan untuk tes). */
    public interface Terrain {
        boolean solid(int x, int y, int z);
        /** Lava, api, kaktus, dan sejenisnya. */
        boolean hazard(int x, int y, int z);
    }

    public record Pos(int x, int y, int z) {}

    /** complete=false berarti jalur hanya menuju titik terdekat yang bisa dicapai. */
    public record Result(List<Pos> path, boolean complete, int expanded) {}

    private record Node(Pos pos, Node parent, int cost, int score) {}

    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    private final Terrain terrain;
    private final int maxNodes;
    private final int maxDrop;

    public Pathfinder(Terrain terrain, int maxNodes, int maxDrop) {
        this.terrain = terrain;
        this.maxNodes = maxNodes;
        this.maxDrop = maxDrop;
    }

    public Result find(Pos start, Pos goal) {
        PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingInt(Node::score));
        Map<Pos, Integer> best = new HashMap<>();
        Node first = new Node(start, null, 0, distance(start, goal));
        Node closest = first;
        open.add(first);
        best.put(start, 0);
        int expanded = 0;

        while (!open.isEmpty() && expanded < maxNodes) {
            Node node = open.poll();
            if (node.cost() > best.get(node.pos())) continue;
            expanded++;
            if (node.pos().equals(goal)) return new Result(trace(node), true, expanded);
            if (distance(node.pos(), goal) < distance(closest.pos(), goal)) closest = node;

            for (int[] d : DIRS) {
                Pos next = step(node.pos(), d[0], d[1]);
                if (next == null) continue;
                int cost = node.cost() + 1 + Math.abs(next.y() - node.pos().y());
                if (cost >= best.getOrDefault(next, Integer.MAX_VALUE)) continue;
                best.put(next, cost);
                open.add(new Node(next, node, cost, cost + distance(next, goal)));
            }
        }
        return new Result(trace(closest), false, expanded);
    }

    /** Jalan datar, lompat naik 1 blok, atau turun maksimal maxDrop blok. */
    private Pos step(Pos from, int dx, int dz) {
        int x = from.x() + dx, y = from.y(), z = from.z() + dz;

        if (fits(x, y, z)) {
            for (int drop = 0; drop <= maxDrop; drop++) {
                int feet = y - drop;
                if (!free(x, feet, z)) return null;
                if (terrain.solid(x, feet - 1, z)) {
                    return terrain.hazard(x, feet - 1, z) ? null : new Pos(x, feet, z);
                }
            }
            return null; // lubang terlalu dalam
        }

        // Lompat: perlu ruang di atas kepala sendiri dan pijakan di depan.
        boolean canJump = free(from.x(), y + 2, from.z())
                && terrain.solid(x, y, z) && !terrain.hazard(x, y, z)
                && fits(x, y + 1, z);
        return canJump ? new Pos(x, y + 1, z) : null;
    }

    private boolean free(int x, int y, int z) {
        return !terrain.solid(x, y, z) && !terrain.hazard(x, y, z);
    }

    private boolean fits(int x, int y, int z) {
        return free(x, y, z) && free(x, y + 1, z);
    }

    private static int distance(Pos a, Pos b) {
        return Math.abs(a.x() - b.x()) + Math.abs(a.y() - b.y()) + Math.abs(a.z() - b.z());
    }

    private static List<Pos> trace(Node node) {
        LinkedList<Pos> path = new LinkedList<>();
        for (; node != null; node = node.parent()) path.addFirst(node.pos());
        return path;
    }
}
