package dev.infernalwastes;

import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.*;
import org.bukkit.block.BlockState;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.util.*;

import static dev.infernalwastes.Consts.*;

/** Crown of the Damned: Infernal Authority ability + "The True Ruler" mechanics. */
public final class CrownManager {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final InfernalWastesPlugin plugin;
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    /** per wearer: packed chest position -> glowing marker only that wearer can see */
    private final Map<UUID, Map<Long, BlockDisplay>> markers = new HashMap<>();
    private final Map<UUID, Integer> portalCharge = new HashMap<>();
    private BukkitTask task;

    public CrownManager(InfernalWastesPlugin plugin) {
        this.plugin = plugin;
    }

    public boolean worn(Player p) {
        return plugin.items().wearsCrown(p);
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 10L, 10L);
    }

    public void stop() {
        if (task != null) task.cancel();
        for (Map<Long, BlockDisplay> m : markers.values()) for (BlockDisplay d : m.values()) d.remove();
        markers.clear();
    }

    public void cleanup(Player p) {
        Map<Long, BlockDisplay> m = markers.remove(p.getUniqueId());
        if (m != null) for (BlockDisplay d : m.values()) d.remove();
        portalCharge.remove(p.getUniqueId());
    }

    // ------------------------------------------------------------------ Infernal Authority

    public void authority(Player p) {
        UUID id = p.getUniqueId();
        long now = System.currentTimeMillis();
        Long until = cooldowns.get(id);
        if (until != null && until > now) {
            p.sendActionBar(MM.deserialize("<red>Infernal Authority recovers in " + ((until - now + 999) / 1000) + "s"));
            return;
        }
        cooldowns.put(id, now + plugin.getConfig().getInt("cooldowns.crown-seconds", 45) * 1000L);

        Location c = p.getLocation();
        World w = c.getWorld();
        w.playSound(c, Sound.ENTITY_ENDER_DRAGON_GROWL, 1.2f, 0.5f);
        w.playSound(c, Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.5f);

        // red shockwave expanding to 10 blocks
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                double r = (t + 1);
                Location l = p.isOnline() ? p.getLocation() : c;
                for (int i = 0; i < 56; i++) {
                    double a = i * (Math.PI * 2 / 56);
                    w.spawnParticle(Particle.DUST, l.getX() + Math.cos(a) * r, l.getY() + 0.3, l.getZ() + Math.sin(a) * r,
                            1, 0, 0, 0, 0, new Particle.DustOptions(Color.fromRGB(200, 0, 0), 2.2f));
                    if (i % 4 == 0) w.spawnParticle(Particle.FLAME, l.getX() + Math.cos(a) * r, l.getY() + 0.2, l.getZ() + Math.sin(a) * r, 1, 0, 0.1, 0, 0.02);
                }
                if (++t >= 10) cancel();
            }
        }.runTaskTimer(plugin, 0L, 1L);

        // 6 seconds of red flames and ash around the wearer
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline() || t >= 24) {
                    cancel();
                    return;
                }
                Location l = p.getLocation().add(0, 1, 0);
                p.getWorld().spawnParticle(Particle.FLAME, l, 12, 0.5, 0.8, 0.5, 0.02);
                p.getWorld().spawnParticle(Particle.ASH, l, 25, 1, 1, 1, 0);
                t++;
            }
        }.runTaskTimer(plugin, 0L, 5L);

        // enemies within 10 blocks
        for (Entity e : p.getNearbyEntities(10, 10, 10)) {
            if (!(e instanceof LivingEntity le)) continue;
            if (e instanceof Player o) {
                if (o.getGameMode() == GameMode.CREATIVE || o.getGameMode() == GameMode.SPECTATOR) continue;
            } else if (!(e instanceof Enemy)) {
                continue;
            }
            if (le.getLocation().distanceSquared(c) > 100) continue;
            le.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 100, 1));
            le.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 100, 0));
            le.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 60, 0));
        }
        p.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 120, 1));
        p.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 120, 1));
    }

    // ------------------------------------------------------------------ The True Ruler (runs twice a second)

    private final boolean[] passageOpen = new boolean[PASSAGES.length];

    private void tick() {
        World w = plugin.world();
        List<Player> wearers = new ArrayList<>();
        for (Player p : w.getPlayers()) if (worn(p)) wearers.add(p);

        passages(w, wearers);
        portal(w);
        markers(w, wearers);
    }

    private void passages(World w, List<Player> wearers) {
        for (int i = 0; i < PASSAGES.length; i++) {
            int px = PASSAGES[i][0], pz = PASSAGES[i][1];
            if (!w.isChunkLoaded(px >> 4, pz >> 4)) continue;
            Location c = new Location(w, px + 0.5, THRONE_Y + 2, pz + 0.5);
            boolean open = w.getBlockAt(px, THRONE_Y + 1, pz).getType() == Material.AIR;
            boolean near = false, far = true;
            for (Player p : wearers) {
                double d = p.getLocation().distanceSquared(c);
                if (d < 36) near = true;
                if (d < 196) far = false;
            }
            if (!open && near) {
                w.getBlockAt(px, THRONE_Y + 1, pz).setType(Material.AIR, false);
                w.getBlockAt(px, THRONE_Y + 2, pz).setType(Material.AIR, false);
                w.playSound(c, Sound.BLOCK_DEEPSLATE_BRICKS_BREAK, 1.2f, 0.5f);
                w.spawnParticle(Particle.SOUL_FIRE_FLAME, c, 20, 0.3, 0.6, 0.3, 0.02);
            } else if (open && far && w.getNearbyPlayers(c, 3).isEmpty()) {
                w.getBlockAt(px, THRONE_Y + 1, pz).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
                w.getBlockAt(px, THRONE_Y + 2, pz).setType(Material.POLISHED_BLACKSTONE_BRICKS, false);
                w.playSound(c, Sound.BLOCK_DEEPSLATE_BRICKS_PLACE, 1.2f, 0.5f);
            }
        }
    }

    private void portal(World w) {
        Location pc = new Location(w, 0.5, THRONE_Y + 3.5, PORTAL_Z + 0.5);
        if (!w.getNearbyPlayers(pc, 24).isEmpty()) {
            w.spawnParticle(Particle.PORTAL, pc, 50, 1, 1.6, 0.2, 0.4);
        }
        Set<UUID> seen = new HashSet<>();
        for (Player p : w.getNearbyPlayers(pc, 2.2)) {
            UUID id = p.getUniqueId();
            if (plugin.gate().isBusy(id)) continue;
            if (worn(p)) {
                seen.add(id);
                int c = portalCharge.merge(id, 1, Integer::sum);
                p.sendActionBar(MM.deserialize("<dark_red>The Original Gate recognises its ruler..."));
                if (c >= 3) {
                    portalCharge.remove(id);
                    plugin.gate().beginAscension(p, 0);
                }
            } else {
                Vector away = p.getLocation().toVector().subtract(pc.toVector()).setY(0);
                if (away.lengthSquared() < 0.01) away = new Vector(0, 0, 1);
                p.setVelocity(away.normalize().multiply(0.7).setY(0.25));
                p.sendActionBar(MM.deserialize("<gray>The gate does not know you."));
            }
        }
        portalCharge.keySet().removeIf(id -> !seen.contains(id));
    }

    private static long pack(int x, int y, int z) {
        return ((long) (x & 0x3FFFFFF) << 38) | ((long) (z & 0x3FFFFFF) << 12) | (y & 0xFFF);
    }

    /** Special Infernal Wastes chests glow through walls for the wearer. */
    private void markers(World w, List<Player> wearers) {
        Set<UUID> active = new HashSet<>();
        for (Player p : wearers) {
            active.add(p.getUniqueId());
            Map<Long, BlockDisplay> mine = markers.computeIfAbsent(p.getUniqueId(), k -> new HashMap<>());
            Set<Long> want = new HashSet<>();
            Location pl = p.getLocation();
            int pcx = pl.getBlockX() >> 4, pcz = pl.getBlockZ() >> 4;
            for (int dx = -3; dx <= 3; dx++) {
                for (int dz = -3; dz <= 3; dz++) {
                    if (!w.isChunkLoaded(pcx + dx, pcz + dz)) continue;
                    Chunk ch = w.getChunkAt(pcx + dx, pcz + dz);
                    for (BlockState bs : ch.getTileEntities(b -> b.getType() == Material.CHEST, false)) {
                        if (!(bs instanceof org.bukkit.block.Chest chest)) continue;
                        if (!chest.getPersistentDataContainer().has(plugin.items().specialKey, PersistentDataType.BYTE)) continue;
                        Location cl = chest.getLocation();
                        if (cl.distanceSquared(pl) > 48 * 48) continue;
                        long key = pack(cl.getBlockX(), cl.getBlockY(), cl.getBlockZ());
                        want.add(key);
                        if (!mine.containsKey(key)) {
                            BlockDisplay d = w.spawn(cl, BlockDisplay.class, e -> {
                                e.setBlock(chest.getBlockData());
                                e.setTransformation(new Transformation(new Vector3f(-0.01f, -0.01f, -0.01f), new AxisAngle4f(0, 0, 0, 1),
                                        new Vector3f(1.02f, 1.02f, 1.02f), new AxisAngle4f(0, 0, 0, 1)));
                                e.setBrightness(new Display.Brightness(15, 15));
                                e.setGlowing(true);
                                e.setGlowColorOverride(Color.fromRGB(255, 80, 0));
                                e.setVisibleByDefault(false);
                                e.setPersistent(false);
                            });
                            p.showEntity(plugin, d);
                            mine.put(key, d);
                        }
                    }
                }
            }
            Iterator<Map.Entry<Long, BlockDisplay>> it = mine.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<Long, BlockDisplay> en = it.next();
                if (!want.contains(en.getKey()) || !en.getValue().isValid()) {
                    en.getValue().remove();
                    it.remove();
                }
            }
        }
        // players who took the crown off / left
        Iterator<Map.Entry<UUID, Map<Long, BlockDisplay>>> it = markers.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Map<Long, BlockDisplay>> en = it.next();
            if (!active.contains(en.getKey())) {
                for (BlockDisplay d : en.getValue().values()) d.remove();
                it.remove();
            }
        }
    }
}
