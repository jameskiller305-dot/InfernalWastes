package dev.infernalwastes;

import dev.infernalwastes.InfernalGenerator.Region;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.type.Stairs;
import org.bukkit.entity.Display;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.TextDisplay;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static dev.infernalwastes.Consts.*;

/** Builds the fixed structures (arrival platform, Throne of the Damned) and the procedural ones (shrines, ruins, pits). */
public final class WorldBuilder {
    private static final MiniMessage MM = MiniMessage.miniMessage();
    private static final Items.Id[] OFFERINGS = {
            Items.Id.INFERNAL_CORE, Items.Id.ASHEN_SHARD, Items.Id.HEART_OF_DAMNATION, Items.Id.CINDER_FRAGMENT};
    private static final String[] OFFERING_NAMES = {"Infernal Core", "Ashen Shard", "Heart of Damnation", "Cinder Fragment"};

    private final InfernalWastesPlugin plugin;
    private final World world;
    private final InfernalGenerator gen;

    public WorldBuilder(InfernalWastesPlugin plugin) {
        this.plugin = plugin;
        this.world = plugin.world();
        this.gen = plugin.generator();
    }

    // ------------------------------------------------------------------ helpers

    private void set(int x, int y, int z, Material m) {
        world.getBlockAt(x, y, z).setType(m, false);
    }

    private void fill(int x1, int y1, int z1, int x2, int y2, int z2, Material m) {
        for (int x = Math.min(x1, x2); x <= Math.max(x1, x2); x++)
            for (int y = Math.min(y1, y2); y <= Math.max(y1, y2); y++)
                for (int z = Math.min(z1, z2); z <= Math.max(z1, z2); z++)
                    set(x, y, z, m);
    }

    private void label(double x, double y, double z, String mini) {
        world.spawn(new Location(world, x, y, z), TextDisplay.class, td -> {
            td.text(MM.deserialize(mini));
            td.setBillboard(Display.Billboard.CENTER);
            td.setPersistent(true);
        });
    }

    private void clearLabels(double x, double y, double z, double rx, double ry, double rz) {
        for (Entity e : world.getNearbyEntities(new Location(world, x, y, z), rx, ry, rz, en -> en instanceof TextDisplay)) {
            e.remove();
        }
    }

    private void placeChest(int x, int y, int z, BlockFace facing, boolean special, List<ItemStack> loot, Random r) {
        Block b = world.getBlockAt(x, y, z);
        org.bukkit.block.data.type.Chest cd = (org.bukkit.block.data.type.Chest) Material.CHEST.createBlockData();
        cd.setFacing(facing);
        b.setBlockData(cd, false);
        if (special && b.getState() instanceof org.bukkit.block.Chest st) {
            st.getPersistentDataContainer().set(plugin.items().specialKey, PersistentDataType.BYTE, (byte) 1);
            st.update(true, false);
        }
        if (b.getState() instanceof org.bukkit.block.Chest st) {
            Inventory inv = st.getBlockInventory();
            inv.clear();
            for (ItemStack it : loot) {
                int slot = r.nextInt(inv.getSize());
                for (int tries = 0; tries < inv.getSize() && inv.getItem(slot) != null; tries++) slot = (slot + 1) % inv.getSize();
                inv.setItem(slot, it);
            }
        }
    }

    // ------------------------------------------------------------------ one-time structures

    public void buildAll() {
        plugin.getLogger().info("Building the arrival platform...");
        buildArrival();
        plugin.getLogger().info("Building the Throne of the Damned (this can take a few seconds)...");
        buildThrone();
        world.setSpawnLocation(ARRIVAL_X, ARRIVAL_Y + 1, ARRIVAL_Z);
        plugin.data().setBuilt(true);
        plugin.data().save();
    }

    private void buildArrival() {
        int ax = ARRIVAL_X, az = ARRIVAL_Z, y = ARRIVAL_Y;
        for (int dx = -10; dx <= 10; dx++) {
            for (int dz = -10; dz <= 10; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > 9.5) continue;
                for (int yy = 40; yy < y; yy++) set(ax + dx, yy, az + dz, Material.BLACKSTONE);
                Material top = ((dx + dz) & 1) == 0 ? Material.POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BLACKSTONE;
                if (d <= 1.9) top = Material.CRYING_OBSIDIAN;
                else if (d <= 2.9) top = Material.GILDED_BLACKSTONE;
                set(ax + dx, y, az + dz, top);
                for (int yy = y + 1; yy <= y + 12; yy++) set(ax + dx, yy, az + dz, Material.AIR);
            }
        }
        for (int sx = -1; sx <= 1; sx += 2) {
            for (int sz = -1; sz <= 1; sz += 2) {
                set(ax + 7 * sx, y + 1, az + 7 * sz, Material.POLISHED_BLACKSTONE_BRICK_WALL);
                set(ax + 7 * sx, y + 2, az + 7 * sz, Material.SOUL_LANTERN);
            }
        }
        // bridge toward the throne (south)
        for (int z = az + 10; z <= az + 62; z++) {
            for (int x = -1; x <= 1; x++) {
                set(ax + x, y, z, Material.POLISHED_BLACKSTONE_BRICKS);
                for (int yy = y + 1; yy <= y + 3; yy++) set(ax + x, yy, z, Material.AIR);
            }
        }
        clearLabels(ax + 0.5, y + 3, az + 0.5, 3, 3, 3);
        label(ax + 0.5, y + 3.2, az + 0.5, "<red><bold>EXIT</bold><newline><gray>Use the Hellbound Lantern here");
    }

    private void buildThrone() {
        int fy = THRONE_Y;
        Random rnd = new Random(world.getSeed());

        // clear volume
        clearLabels(0, fy + 2, -8, 40, 10, 40);
        fill(-26, fy + 1, -32, 26, fy + 18, 24, Material.AIR);

        // floor
        for (int x = -25; x <= 25; x++) {
            for (int z = -31; z <= 23; z++) {
                set(x, fy, z, ((x + z) & 1) == 0 ? Material.POLISHED_BLACKSTONE : Material.POLISHED_BLACKSTONE_BRICKS);
            }
        }
        // carpet
        for (int z = -20; z <= 21; z++) for (int x = -1; x <= 1; x++) set(x, fy + 1, z, Material.RED_CARPET);

        // lava channels (flush with the floor, each side of the carpet)
        for (int z = -20; z <= 20; z++) {
            for (int x : new int[]{-6, -5, 5, 6}) {
                set(x, fy - 1, z, Material.BLACKSTONE);
                set(x, fy, z, Material.LAVA);
            }
        }

        // walls (ruined at the top)
        for (int y = fy + 1; y <= fy + 14; y++) {
            for (int z = -31; z <= 23; z++) {
                wallBlock(-25, y, z, fy, rnd);
                wallBlock(25, y, z, fy, rnd);
            }
            for (int x = -24; x <= 24; x++) {
                wallBlock(x, y, -31, fy, rnd);
                wallBlock(x, y, 23, fy, rnd);
            }
        }
        // entrance gap in the south wall
        fill(-3, fy + 1, 23, 3, fy + 6, 23, Material.AIR);

        // pillars
        for (int x : new int[]{-18, -12, 12, 18}) {
            for (int z : new int[]{-22, -10, 2, 14}) {
                int hgt = 6 + rnd.nextInt(8);
                for (int y = fy + 1; y <= fy + hgt; y++) set(x, y, z, Material.POLISHED_BLACKSTONE_BRICKS);
                set(x, fy + 1, z, Material.CHISELED_POLISHED_BLACKSTONE);
            }
        }

        // dais + throne
        fill(-8, fy + 1, -29, 8, fy + 1, -22, Material.POLISHED_BLACKSTONE);
        fill(-5, fy + 2, -29, 5, fy + 2, -23, Material.POLISHED_BLACKSTONE_BRICKS);
        Stairs seat = (Stairs) Material.POLISHED_BLACKSTONE_BRICK_STAIRS.createBlockData();
        seat.setFacing(BlockFace.NORTH);
        world.getBlockAt(0, fy + 3, -26).setBlockData(seat, false);
        fill(-2, fy + 3, -27, 2, fy + 10, -27, Material.POLISHED_BLACKSTONE_BRICKS);
        fill(-1, fy + 5, -27, 1, fy + 8, -27, Material.GILDED_BLACKSTONE);
        set(-2, fy + 11, -27, Material.CHISELED_POLISHED_BLACKSTONE);
        set(2, fy + 11, -27, Material.CHISELED_POLISHED_BLACKSTONE);
        set(0, fy + 11, -27, Material.CHISELED_POLISHED_BLACKSTONE);
        set(-2, fy + 3, -26, Material.POLISHED_BLACKSTONE_SLAB);
        set(2, fy + 3, -26, Material.POLISHED_BLACKSTONE_SLAB);
        set(-4, fy + 3, -24, Material.SOUL_CAMPFIRE);
        set(4, fy + 3, -24, Material.SOUL_CAMPFIRE);

        // offering altars
        for (int i = 0; i < PEDESTALS.length; i++) {
            int px = PEDESTALS[i][0], pz = PEDESTALS[i][1];
            set(px, fy + 1, pz, Material.GILDED_BLACKSTONE);
            clearLabels(px + 0.5, fy + 2.4, pz + 0.5, 0.6, 0.6, 0.6);
            label(px + 0.5, fy + 2.4, pz + 0.5, pedestalText(i, plugin.data().pedestal(i)));
        }

        // sealed chamber behind the throne
        fill(-3, fy, -37, 3, fy + 5, -32, Material.POLISHED_BLACKSTONE_BRICKS);
        fill(-2, fy + 1, -36, 2, fy + 4, -32, Material.AIR);
        set(-2, fy + 1, -36, Material.SOUL_TORCH);
        set(2, fy + 1, -36, Material.SOUL_TORCH);
        // door (3x3) in the north wall
        if (plugin.data().doorOpen()) {
            fill(-1, fy + 1, DOOR_Z, 1, fy + 3, DOOR_Z, Material.AIR);
        } else {
            fill(-1, fy + 1, DOOR_Z, 1, fy + 3, DOOR_Z, Material.CHISELED_POLISHED_BLACKSTONE);
            set(0, fy + 2, DOOR_Z, Material.GILDED_BLACKSTONE);
        }
        List<ItemStack> crownLoot = new ArrayList<>();
        if (!plugin.data().crownPlaced()) {
            crownLoot.add(plugin.items().create(Items.Id.CROWN_OF_THE_DAMNED));
            plugin.data().setCrownPlaced(true);
        }
        placeChest(0, fy + 1, CHAMBER_CHEST_Z, BlockFace.SOUTH, true, crownLoot, rnd);

        // hidden passages with special chests
        for (int[] p : PASSAGES) {
            int px = p[0], pz = p[1], s = px > 0 ? 1 : -1;
            fill(px, fy, pz - 2, px + 4 * s, fy + 4, pz + 2, Material.POLISHED_BLACKSTONE_BRICKS);
            fill(px + s, fy + 1, pz - 1, px + 3 * s, fy + 3, pz + 1, Material.AIR);
            set(px + s, fy + 1, pz - 1, Material.SOUL_TORCH);
            set(px + s, fy + 1, pz + 1, Material.SOUL_TORCH);
            List<ItemStack> loot = new ArrayList<>();
            loot.add(plugin.items().create(Items.Id.CINDER_FRAGMENT, 2 + rnd.nextInt(4)));
            loot.add(plugin.items().create(Items.Id.INFERNAL_CORE, 1 + rnd.nextInt(2)));
            if (rnd.nextInt(3) == 0) loot.add(plugin.items().create(Items.Id.HEART_OF_DAMNATION));
            if (rnd.nextInt(3) == 0) loot.add(plugin.items().create(Items.Id.INFERNAL_HEART));
            loot.add(plugin.items().randomLoreBook(rnd));
            placeChest(px + 2 * s, fy + 1, pz, s > 0 ? BlockFace.WEST : BlockFace.EAST, true, loot, rnd);
            // the plug that hides the passage (kept identical to the wall)
            set(px, fy + 1, pz, Material.POLISHED_BLACKSTONE_BRICKS);
            set(px, fy + 2, pz, Material.POLISHED_BLACKSTONE_BRICKS);
        }

        // original exit portal frame (only the Crown's wearer can use it)
        for (int x = -2; x <= 2; x++) {
            set(x, fy + 1, PORTAL_Z, Material.CRYING_OBSIDIAN);
            set(x, fy + 6, PORTAL_Z, Material.CRYING_OBSIDIAN);
        }
        for (int y = fy + 1; y <= fy + 6; y++) {
            set(-2, y, PORTAL_Z, Material.CRYING_OBSIDIAN);
            set(2, y, PORTAL_Z, Material.CRYING_OBSIDIAN);
        }
        for (int y = fy + 2; y <= fy + 5; y++) for (int x = -1; x <= 1; x++) set(x, y, PORTAL_Z, Material.AIR);
        clearLabels(0.5, fy + 7.4, PORTAL_Z + 0.5, 1, 1, 1);
        label(0.5, fy + 7.4, PORTAL_Z + 0.5, "<dark_red>The Original Gate<newline><gray>It only opens for its ruler");
        clearLabels(0.5, fy + 1.5, 21.5, 1, 1, 1);
    }

    private void wallBlock(int x, int y, int z, int fy, Random rnd) {
        if (y - fy > 8 && rnd.nextInt(100) < 35) {
            set(x, y, z, Material.AIR);
            return;
        }
        set(x, y, z, rnd.nextInt(100) < 12 ? Material.CRACKED_POLISHED_BLACKSTONE_BRICKS : Material.POLISHED_BLACKSTONE_BRICKS);
    }

    private String pedestalText(int i, boolean done) {
        return done
                ? "<green>Offered<newline><gray>" + OFFERING_NAMES[i]
                : "<gold>Altar<newline><gray>Offer: <red>" + OFFERING_NAMES[i];
    }

    // ------------------------------------------------------------------ throne puzzle

    /** Called when a player right-clicks a block with an item. Returns true if it was an altar. */
    public boolean tryPedestal(Player p, Block b, ItemStack held) {
        for (int i = 0; i < PEDESTALS.length; i++) {
            if (b.getX() != PEDESTALS[i][0] || b.getY() != THRONE_Y + 1 || b.getZ() != PEDESTALS[i][1]) continue;
            DataStore data = plugin.data();
            if (data.pedestal(i)) {
                p.sendActionBar(MM.deserialize("<gray>This altar has already been fed."));
                return true;
            }
            if (plugin.items().idOf(held) != OFFERINGS[i]) {
                p.sendActionBar(MM.deserialize("<red>The altar demands: <gold>" + OFFERING_NAMES[i]));
                return true;
            }
            held.setAmount(held.getAmount() - 1);
            data.setPedestal(i, true);
            data.save();
            Location l = b.getLocation().add(0.5, 1.2, 0.5);
            world.spawnParticle(Particle.SOUL_FIRE_FLAME, l, 40, 0.3, 0.5, 0.3, 0.05);
            world.playSound(l, Sound.BLOCK_BEACON_ACTIVATE, 1f, 0.5f);
            clearLabels(b.getX() + 0.5, THRONE_Y + 2.4, b.getZ() + 0.5, 0.6, 0.6, 0.6);
            label(b.getX() + 0.5, THRONE_Y + 2.4, b.getZ() + 0.5, pedestalText(i, true));
            if (data.allPedestals()) openDoor();
            return true;
        }
        return false;
    }

    public void openDoor() {
        fill(-1, THRONE_Y + 1, DOOR_Z, 1, THRONE_Y + 3, DOOR_Z, Material.AIR);
        plugin.data().setDoorOpen(true);
        plugin.data().save();
        Location l = new Location(world, 0.5, THRONE_Y + 2, DOOR_Z + 0.5);
        world.spawnParticle(Particle.EXPLOSION_EMITTER, l, 2, 1, 1, 1, 0);
        world.playSound(l, Sound.ENTITY_WITHER_BREAK_BLOCK, 2f, 0.6f);
        for (Player pl : world.getPlayers()) {
            pl.sendMessage(MM.deserialize("<dark_red><italic>A seal breaks somewhere behind the throne..."));
        }
    }

    /** Admin: put a fresh Crown in the sealed chamber chest. */
    public boolean restoreCrown() {
        Block b = world.getBlockAt(0, THRONE_Y + 1, CHAMBER_CHEST_Z);
        if (b.getType() != Material.CHEST) {
            List<ItemStack> loot = new ArrayList<>();
            loot.add(plugin.items().create(Items.Id.CROWN_OF_THE_DAMNED));
            placeChest(0, THRONE_Y + 1, CHAMBER_CHEST_Z, BlockFace.SOUTH, true, loot, new Random());
            return true;
        }
        BlockState st = b.getState();
        if (st instanceof org.bukkit.block.Chest chest) {
            chest.getBlockInventory().addItem(plugin.items().create(Items.Id.CROWN_OF_THE_DAMNED));
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ exits

    public static boolean isShrineChunk(int cx, int cz) {
        return Math.floorMod(cx, 12) == 5 && Math.floorMod(cz, 12) == 5;
    }

    private boolean shrineValid(int cx, int cz) {
        if (!isShrineChunk(cx, cz)) return false;
        int bx = cx * 16 + 8, bz = cz * 16 + 8;
        if (gen.regionAt(bx, bz) == Region.THRONE) return false;
        return Math.hypot(bx - ARRIVAL_X, bz - ARRIVAL_Z) >= 70;
    }

    /** True at the arrival platform and at every generated exit shrine. */
    public boolean isNearExit(Location loc) {
        if (loc.getWorld() == null || !loc.getWorld().equals(world)) return false;
        double dx = loc.getX() - (ARRIVAL_X + 0.5), dz = loc.getZ() - (ARRIVAL_Z + 0.5);
        if (dx * dx + dz * dz <= 100 && Math.abs(loc.getY() - (ARRIVAL_Y + 1)) < 6) return true;
        int cx = loc.getBlockX() >> 4, cz = loc.getBlockZ() >> 4;
        for (int i = -1; i <= 1; i++) {
            for (int j = -1; j <= 1; j++) {
                int a = cx + i, b = cz + j;
                if (!shrineValid(a, b)) continue;
                double sx = a * 16 + 8.5 - loc.getX(), sz = b * 16 + 8.5 - loc.getZ();
                if (sx * sx + sz * sz <= 64) return true;
            }
        }
        return false;
    }

    // ------------------------------------------------------------------ procedural structures (new chunks only)

    public void onNewChunk(org.bukkit.Chunk ch) {
        int cx = ch.getX(), cz = ch.getZ();
        int bx = cx * 16 + 8, bz = cz * 16 + 8;
        Region reg = gen.regionAt(bx, bz);
        if (reg == Region.THRONE) return;
        if (Math.hypot(bx - ARRIVAL_X, bz - ARRIVAL_Z) < 70) return;
        Random r = new Random(world.getSeed() * 31 + cx * 341873128712L + cz * 132897987541L);

        if (shrineValid(cx, cz)) {
            buildShrine(bx, bz);
            return;
        }
        int[] pit = gen.pitCenterForChunk(cx, cz);
        if (pit != null) {
            buildPitChest(pit[0], pit[1], r);
            return;
        }
        if (reg == Region.ASHEN && r.nextInt(100) < 8) buildRuin(bx, bz, r);
        else if (reg == Region.FIELDS && r.nextInt(100) < 4) buildOutpost(bx, bz, r);
    }

    private int groundY(int x, int z) {
        for (int y = 200; y > 1; y--) {
            Material m = world.getBlockAt(x, y, z).getType();
            if (m.isSolid()) return y;
        }
        return 45;
    }

    private void buildShrine(int bx, int bz) {
        int ground = groundY(bx, bz);
        int base = Math.max(ground, 61);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                for (int y = ground; y < base; y++) set(bx + dx, y, bz + dz, Material.BLACKSTONE);
                Material m = (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) ? Material.GILDED_BLACKSTONE : Material.POLISHED_BLACKSTONE_BRICKS;
                set(bx + dx, base, bz + dz, m);
                for (int y = base + 1; y <= base + 6; y++) set(bx + dx, y, bz + dz, Material.AIR);
            }
        }
        set(bx, base, bz, Material.CRYING_OBSIDIAN);
        for (int sx = -3; sx <= 3; sx += 6) {
            for (int sz = -3; sz <= 3; sz += 6) {
                set(bx + sx, base + 1, bz + sz, Material.POLISHED_BLACKSTONE_BRICK_WALL);
                set(bx + sx, base + 2, bz + sz, Material.POLISHED_BLACKSTONE_BRICK_WALL);
                set(bx + sx, base + 3, bz + sz, Material.SOUL_LANTERN);
            }
        }
        final int fy = base;
        Bukkit.getScheduler().runTask(plugin, () -> label(bx + 0.5, fy + 2.6, bz + 0.5,
                "<red><bold>EXIT SHRINE</bold><newline><gray>Use the Hellbound Lantern here"));
    }

    private void buildPitChest(int px, int pz, Random r) {
        List<ItemStack> loot = new ArrayList<>();
        Items items = plugin.items();
        if (r.nextInt(100) < 40) loot.add(items.create(Items.Id.HEART_OF_DAMNATION));
        loot.add(items.create(Items.Id.INFERNAL_CORE, 1 + r.nextInt(2)));
        loot.add(items.create(Items.Id.CINDER_FRAGMENT, 2 + r.nextInt(4)));
        if (r.nextInt(100) < 5) loot.add(items.create(Items.Id.INFERNAL_HEART));
        if (r.nextInt(100) < 50) loot.add(items.randomLoreBook(r));
        set(px, 61, pz, Material.AIR);
        placeChest(px, 61, pz, BlockFace.NORTH, true, loot, r);
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (int i = 0; i < 3; i++) {
                world.spawnEntity(new Location(world, px + 0.5 + (i - 1) * 2, 62, pz + 0.5), EntityType.BLAZE);
            }
        });
    }

    private void buildRuin(int bx, int bz, Random r) {
        int y0 = groundY(bx, bz);
        for (int dx = -4; dx <= 4; dx++) {
            for (int dz = -4; dz <= 4; dz++) {
                boolean edge = Math.abs(dx) == 4 || Math.abs(dz) == 4;
                set(bx + dx, y0, bz + dz, Material.POLISHED_DEEPSLATE);
                for (int y = y0 + 1; y <= y0 + 5; y++) {
                    if (edge && y <= y0 + 1 + r.nextInt(5) && r.nextInt(100) < 80) {
                        set(bx + dx, y, bz + dz, r.nextInt(4) == 0 ? Material.CRACKED_DEEPSLATE_BRICKS : Material.DEEPSLATE_BRICKS);
                    } else {
                        set(bx + dx, y, bz + dz, Material.AIR);
                    }
                }
            }
        }
        List<ItemStack> loot = new ArrayList<>();
        Items items = plugin.items();
        loot.add(items.create(Items.Id.ASHEN_SHARD, 1 + r.nextInt(3)));
        if (r.nextInt(100) < 15) loot.add(items.create(Items.Id.INFERNAL_CORE));
        if (r.nextInt(100) < 40) loot.add(items.create(Items.Id.CINDER_FRAGMENT, 1 + r.nextInt(2)));
        if (r.nextInt(100) < 3) loot.add(items.create(Items.Id.INFERNAL_HEART));
        if (r.nextInt(100) < 45) loot.add(items.randomLoreBook(r));
        placeChest(bx, y0 + 1, bz, BlockFace.SOUTH, true, loot, r);
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (int i = 0; i < 2; i++) {
                world.spawnEntity(new Location(world, bx + 0.5, y0 + 1, bz + 2.5 - i), EntityType.WITHER_SKELETON);
            }
        });
    }

    private void buildOutpost(int bx, int bz, Random r) {
        int y0 = groundY(bx, bz);
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                for (int y = y0; y <= y0 + 6; y++) {
                    if (y == y0) set(bx + dx, y, bz + dz, Material.POLISHED_BLACKSTONE_BRICKS);
                    else if (edge && !(dx == 0 && dz == 2 && y <= y0 + 2) && r.nextInt(100) < 90) set(bx + dx, y, bz + dz, Material.BLACKSTONE);
                    else set(bx + dx, y, bz + dz, Material.AIR);
                }
            }
        }
        List<ItemStack> loot = new ArrayList<>();
        Items items = plugin.items();
        if (r.nextInt(100) < 80) loot.add(items.create(Items.Id.CINDER_FRAGMENT, 2 + r.nextInt(3)));
        if (r.nextInt(100) < 25) loot.add(items.create(Items.Id.INFERNAL_CORE));
        if (r.nextInt(100) < 8) loot.add(items.create(Items.Id.INFERNAL_HEART));
        if (r.nextInt(100) < 30) loot.add(items.randomLoreBook(r));
        placeChest(bx, y0 + 1, bz, BlockFace.SOUTH, false, loot, r);
        Bukkit.getScheduler().runTask(plugin, () -> {
            for (int i = 0; i < 2; i++) {
                world.spawnEntity(new Location(world, bx + 0.5, y0 + 1, bz + 0.5), EntityType.WITHER_SKELETON);
            }
        });
    }
}
