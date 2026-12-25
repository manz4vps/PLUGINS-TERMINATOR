package net.nuggetmc.tplus.navigation;

import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;

/** Adapter dunia Bukkit untuk Pathfinder. Hanya boleh dipakai di main thread. */
public final class WorldTerrain implements Pathfinder.Terrain {
    private final World world;

    public WorldTerrain(World world) {
        this.world = world;
    }

    @Override
    public boolean solid(int x, int y, int z) {
        // Chunk belum dimuat dianggap tembok agar tidak memicu load chunk.
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return true;
        if (!world.getBlockAt(x, y, z).isPassable()) return true;
        // Pagar dan tembok tingginya 1,5 blok.
        Block below = world.getBlockAt(x, y - 1, z);
        Material type = below.getType();
        return !below.isPassable() && (Tag.FENCES.isTagged(type) || Tag.WALLS.isTagged(type) || Tag.FENCE_GATES.isTagged(type));
    }

    @Override
    public boolean hazard(int x, int y, int z) {
        if (!world.isChunkLoaded(x >> 4, z >> 4)) return false;
        return switch (world.getBlockAt(x, y, z).getType()) {
            case LAVA, FIRE, SOUL_FIRE, CACTUS, MAGMA_BLOCK, CAMPFIRE, SOUL_CAMPFIRE,
                 SWEET_BERRY_BUSH, POWDER_SNOW, WITHER_ROSE -> true;
            default -> false;
        };
    }
}
