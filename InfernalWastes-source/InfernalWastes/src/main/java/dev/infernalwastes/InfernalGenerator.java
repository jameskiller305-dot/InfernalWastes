package dev.infernalwastes;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Biome;
import org.bukkit.generator.BiomeProvider;
import org.bukkit.generator.ChunkGenerator;
import org.bukkit.generator.WorldInfo;
import org.bukkit.util.noise.SimplexOctaveGenerator;

import java.util.List;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;

import static dev.infernalwastes.Consts.*;

/**
 * Terrain for the Infernal Wastes.
 *
 * Regions (see {@link #regionAt}):
 *  - THRONE : flat plateau around 0,0 holding the Throne of the Damned
 *  - FIELDS : Burning Fields (lava rivers, burning netherrack, magma)
 *  - ASHEN  : Ashen Kingdom (ash dunes over blackstone, quartz-ore "ashen" deposits)
 *  - PITS   : Blood Pits (lava-filled arenas with a central platform and a bridge)
 */
public class InfernalGenerator extends ChunkGenerator {

    public enum Region { FIELDS, ASHEN, PITS, THRONE }

    private static final int[] NO_PIT = new int[0];

    private volatile SimplexOctaveGenerator terrain, rivers, borders;
    private volatile long seed;
    private final ConcurrentHashMap<Long, int[]> pitCache = new ConcurrentHashMap<>();

    public synchronized void ensure(long s) {
        if (terrain != null) return;
        seed = s;
        SimplexOctaveGenerator r = new SimplexOctaveGenerator(s + 11, 3);
        r.setScale(1 / 320.0);
        SimplexOctaveGenerator b = new SimplexOctaveGenerator(s + 23, 2);
        b.setScale(1 / 220.0);
        SimplexOctaveGenerator t = new SimplexOctaveGenerator(s, 5);
        t.setScale(1 / 170.0);
        rivers = r;
        borders = b;
        terrain = t; // assigned last: acts as the "initialised" flag
    }

    // ------------------------------------------------------------------ regions

    public Region regionAt(int x, int z) {
        double d = Math.hypot(x, z);
        if (d < 90) return Region.THRONE;
        if (d > 560) return Region.FIELDS;
        double ang = Math.toDegrees(Math.atan2(z, x)) + borders.noise(x, z, 2.0, 0.5, true) * 18;
        if (ang >= -150 && ang < -30) return Region.FIELDS;
        if (ang >= -30 && ang < 100) return Region.ASHEN;
        return Region.PITS;
    }

    // ------------------------------------------------------------------ pits

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        return z ^ (z >>> 31);
    }

    /** Returns {x, z, chunkX, chunkZ} of the pit in a 128x128 cell, or an empty array. */
    private int[] pitCenter(int cellX, int cellZ) {
        long key = (((long) cellX) << 32) ^ (cellZ & 0xffffffffL);
        return pitCache.computeIfAbsent(key, k -> computePit(cellX, cellZ));
    }

    private int[] computePit(int cellX, int cellZ) {
        long h = mix(seed ^ (cellX * 341873128712L) ^ (cellZ * 132897987541L));
        if ((h & 0xFF) > 72) return NO_PIT;
        int chx = cellX * 8 + 1 + (int) ((h >>> 8) & 0x7FFF) % 6;
        int chz = cellZ * 8 + 1 + (int) ((h >>> 24) & 0x7FFF) % 6;
        int px = chx * 16 + 8, pz = chz * 16 + 8;
        if (Math.hypot(px, pz) < 150) return NO_PIT;
        if (Math.hypot(px - ARRIVAL_X, pz - ARRIVAL_Z) < 80) return NO_PIT;
        if (regionAt(px, pz) != Region.PITS) return NO_PIT;
        return new int[]{px, pz, chx, chz};
    }

    /** If this chunk holds the centre of a Blood Pit, returns {x, z, chunkX, chunkZ}; else null. */
    public int[] pitCenterForChunk(int chunkX, int chunkZ) {
        int[] p = pitCenter(Math.floorDiv(chunkX, 8), Math.floorDiv(chunkZ, 8));
        if (p.length > 0 && p[2] == chunkX && p[3] == chunkZ) return p;
        return null;
    }

    // ------------------------------------------------------------------ terrain

    private static final class Col {
        int h;
        boolean pit;
    }

    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private static double clamp01(double v) { return v < 0 ? 0 : Math.min(v, 1); }

    private Col column(int x, int z) {
        Col c = new Col();
        double h = 68 + terrain.noise(x, z, 2.0, 0.5, true) * 15;

        // lava rivers
        double r = Math.abs(rivers.noise(x, z, 2.0, 0.5, true));
        if (r < 0.045) h = Math.min(h, 50 + (r / 0.045) * 16);

        // flat plateau for the throne room
        double d = Math.hypot(x, z);
        if (d < 95) h = lerp(THRONE_Y, h, clamp01((d - 62) / 33.0));

        // lava lake around the arrival platform
        double da = Math.hypot(x - ARRIVAL_X, z - ARRIVAL_Z);
        if (da < 48) h = lerp(44, h, clamp01((da - 30) / 18.0));

        // Blood Pits
        int cellX = Math.floorDiv(x, 128), cellZ = Math.floorDiv(z, 128);
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                int[] p = pitCenter(cellX + i, cellZ + j);
                if (p.length == 0) continue;
                double dx = x - p[0], dz = z - p[1];
                double dp = Math.sqrt(dx * dx + dz * dz);
                if (dp > 24) continue;
                if (dp <= 4.5) {
                    h = 60;
                    c.pit = true;
                } else if (dp <= 14) {
                    if (Math.abs(dx) <= 1) { // north-south bridge
                        h = 59;
                        c.pit = true;
                    } else {
                        h = 47;
                    }
                } else {
                    h = lerp(47, h, clamp01((dp - 14) / 10.0));
                }
            }
        }
        c.h = (int) Math.round(h);
        return c;
    }

    @Override
    public void generateNoise(WorldInfo wi, Random rnd, int cx, int cz, ChunkData data) {
        ensure(wi.getSeed());
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = (cx << 4) + lx, z = (cz << 4) + lz;
                Col c = column(x, z);
                Region reg = regionAt(x, z);
                int h = c.h;
                boolean dark = reg == Region.ASHEN || reg == Region.THRONE || c.pit;

                // base
                data.setBlock(lx, 0, lz, Material.BEDROCK);
                if (rnd.nextInt(10) < 6) data.setBlock(lx, 1, lz, Material.BEDROCK);
                if (rnd.nextInt(10) < 3) data.setBlock(lx, 2, lz, Material.BEDROCK);
                int from = 1;
                data.setRegion(lx, from, lz, lx + 1, h - 3, lz + 1, dark ? Material.BLACKSTONE : Material.NETHERRACK);
                // re-assert bedrock over the base fill
                data.setBlock(lx, 0, lz, Material.BEDROCK);

                // sub-surface
                data.setRegion(lx, h - 3, lz, lx + 1, h - 1, lz + 1, dark ? Material.BLACKSTONE : Material.NETHERRACK);

                // surface (2 thick)
                Material top;
                if (c.pit || reg == Region.THRONE) top = Material.BLACKSTONE;
                else if (reg == Region.ASHEN) top = h >= LAVA_LEVEL ? Material.GRAY_CONCRETE_POWDER : Material.BLACKSTONE;
                else top = rnd.nextInt(14) == 0 ? Material.MAGMA_BLOCK : Material.NETHERRACK;
                data.setRegion(lx, h - 1, lz, lx + 1, h + 1, lz + 1, top);

                // ashen deposits (mined for Ashen Shards)
                if (reg == Region.ASHEN) {
                    for (int y = h - 12; y <= h - 4; y++) {
                        if (y > 3 && rnd.nextInt(260) == 0) data.setBlock(lx, y, lz, Material.NETHER_QUARTZ_ORE);
                    }
                }

                // lava
                if (h < LAVA_LEVEL) data.setRegion(lx, h + 1, lz, lx + 1, LAVA_LEVEL + 1, lz + 1, Material.LAVA);

                // burning ground
                if (reg == Region.FIELDS && h > LAVA_LEVEL && top == Material.NETHERRACK && rnd.nextInt(30) == 0) {
                    data.setBlock(lx, h + 1, lz, Material.FIRE);
                }

                // bedrock ceiling
                data.setBlock(lx, 255, lz, Material.BEDROCK);
                if (rnd.nextInt(10) < 6) data.setBlock(lx, 254, lz, Material.BEDROCK);
                if (rnd.nextInt(10) < 3) data.setBlock(lx, 253, lz, Material.BEDROCK);
            }
        }
    }

    @Override
    public Location getFixedSpawnLocation(World world, Random random) {
        return new Location(world, ARRIVAL_X + 0.5, ARRIVAL_Y + 1, ARRIVAL_Z + 0.5);
    }

    @Override public boolean shouldGenerateNoise() { return false; }
    @Override public boolean shouldGenerateSurface() { return false; }
    @Override public boolean shouldGenerateCaves() { return false; }
    @Override public boolean shouldGenerateDecorations() { return false; }
    @Override public boolean shouldGenerateMobs() { return true; }
    @Override public boolean shouldGenerateStructures() { return false; }

    // ------------------------------------------------------------------ biomes

    public static final class Biomes extends BiomeProvider {
        private final InfernalGenerator gen;

        public Biomes(InfernalGenerator gen) { this.gen = gen; }

        @Override
        public Biome getBiome(WorldInfo wi, int x, int y, int z) {
            gen.ensure(wi.getSeed());
            return gen.regionAt(x, z) == Region.ASHEN ? Biome.BASALT_DELTAS : Biome.NETHER_WASTES;
        }

        @Override
        public List<Biome> getBiomes(WorldInfo wi) {
            return List.of(Biome.NETHER_WASTES, Biome.BASALT_DELTAS);
        }
    }
}
