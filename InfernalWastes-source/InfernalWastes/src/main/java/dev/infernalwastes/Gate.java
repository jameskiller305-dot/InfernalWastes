package dev.infernalwastes;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.title.Title;
import org.bukkit.*;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Display;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.util.Transformation;
import org.bukkit.util.Vector;
import org.joml.AxisAngle4f;
import org.joml.Vector3f;

import java.time.Duration;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

import static dev.infernalwastes.Consts.*;

/** The Hellbound Lantern: Gate of Damnation (descent) and the exit back to the world. */
public final class Gate {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private final InfernalWastesPlugin plugin;
    private final Map<UUID, Long> cooldowns = new HashMap<>();
    private final Set<UUID> busy = new HashSet<>();
    private final Set<UUID> descending = new HashSet<>();
    private final NamespacedKey originKey, firstKey;

    public Gate(InfernalWastesPlugin plugin) {
        this.plugin = plugin;
        this.originKey = new NamespacedKey(plugin, "origin");
        this.firstKey = new NamespacedKey(plugin, "first_descent");
    }

    public boolean isDescending(UUID id) { return descending.contains(id); }
    public boolean isBusy(UUID id) { return busy.contains(id); }

    // ------------------------------------------------------------------ entry point

    public void use(Player p, ItemStack lantern) {
        UUID id = p.getUniqueId();
        if (busy.contains(id)) return;
        long now = System.currentTimeMillis();
        Long until = cooldowns.get(id);
        if (until != null && until > now) {
            long s = (until - now + 999) / 1000;
            p.sendActionBar(Component.text("The lantern is still cooling... " + s + "s", NamedTextColor.RED));
            return;
        }
        int tier = plugin.items().lanternTier(lantern);
        long cd = tier >= 1
                ? plugin.getConfig().getInt("cooldowns.lantern-upgraded-seconds", 60)
                : plugin.getConfig().getInt("cooldowns.lantern-seconds", 120);

        if (p.getWorld().equals(plugin.world())) {
            if (!plugin.builder().isNearExit(p.getLocation())) {
                p.sendActionBar(MM.deserialize("<dark_red>The lantern shows you where the way ends. <gray>Find an exit."));
                return;
            }
            cooldowns.put(id, now + cd * 1000);
            beginAscension(p, tier);
        } else {
            if (!plugin.items().consume(p, Items.Id.INFERNAL_HEART, 1)) {
                p.sendActionBar(MM.deserialize("<red>The lantern flickers. <gray>It needs an <dark_red>Infernal Heart</dark_red>."));
                return;
            }
            cooldowns.put(id, now + cd * 1000);
            saveOrigin(p);
            beginDescent(p, tier);
        }
    }

    // ------------------------------------------------------------------ descent

    private void beginDescent(Player p, int tier) {
        UUID id = p.getUniqueId();
        busy.add(id);
        int ringTicks = tier >= 1
                ? plugin.getConfig().getInt("descent.upgraded-ring-ticks", 30)
                : plugin.getConfig().getInt("descent.ring-ticks", 60);
        p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, ringTicks + 60, 0, false, false, false));
        p.playSound(p.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 1f, 0.5f);
        p.playSound(p.getLocation(), Sound.BLOCK_LAVA_AMBIENT, 1f, 0.5f);

        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead()) {
                    busy.remove(id);
                    cancel();
                    return;
                }
                Location l = p.getLocation();
                World w = l.getWorld();
                if (t < ringTicks) {
                    double radius = 2.2 - 0.4 * ((double) t / ringTicks);
                    for (int i = 0; i < 18; i++) {
                        double a = i * (Math.PI * 2 / 18) + t * 0.25;
                        w.spawnParticle(Particle.FLAME, l.getX() + Math.cos(a) * radius, l.getY() + 0.1 + (t % 12) * 0.12,
                                l.getZ() + Math.sin(a) * radius, 1, 0, 0, 0, 0.01);
                    }
                    if (t % 20 == 0) w.playSound(l, Sound.BLOCK_FIRE_AMBIENT, 1f, 0.6f);
                } else if (t < ringTicks + 20) {
                    double prog = (t - ringTicks) / 20.0;
                    double rad = 0.5 + prog * 4;
                    if (t == ringTicks) w.playSound(l, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 0.6f);
                    ThreadLocalRandom r = ThreadLocalRandom.current();
                    for (int k = 0; k < 26; k++) {
                        double a = r.nextDouble(Math.PI * 2), d = r.nextDouble(rad);
                        Location pl = l.clone().add(Math.cos(a) * d, 0.1, Math.sin(a) * d);
                        w.spawnParticle(Particle.LAVA, pl, 1, 0, 0, 0, 0);
                        w.spawnParticle(Particle.DUST, pl, 1, 0.05, 0.05, 0.05, 0, new Particle.DustOptions(Color.fromRGB(255, 90, 0), 1.6f));
                    }
                } else {
                    cancel();
                    teleportDown(p, tier);
                    return;
                }
                t++;
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    private void teleportDown(Player p, int tier) {
        UUID id = p.getUniqueId();
        World w = plugin.world();
        Location top = new Location(w, ARRIVAL_X + 0.5, 232, ARRIVAL_Z + 0.5, 0f, 25f);
        p.teleportAsync(top).thenAccept(ok -> Bukkit.getScheduler().runTask(plugin, () -> {
            if (!ok || !p.isOnline()) {
                busy.remove(id);
                return;
            }
            runFall(p);
        }));
    }

    private void runFall(Player p) {
        UUID id = p.getUniqueId();
        boolean first = !p.getPersistentDataContainer().has(firstKey, PersistentDataType.BYTE);
        descending.add(id);
        p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 220, 0, false, false, false));
        List<BlockDisplay> throne = new ArrayList<>();
        List<BlockDisplay> silhouette = new ArrayList<>();
        if (first) spawnVision(p, throne, silhouette);

        new BukkitRunnable() {
            int t = 0;
            boolean silhouetteGone = false;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead()) {
                    finish(false);
                    return;
                }
                Location l = p.getLocation();
                World w = l.getWorld();
                double y = l.getY();
                ThreadLocalRandom r = ThreadLocalRandom.current();

                // the tunnel: fire, ash and falling lava around the player's path
                w.spawnParticle(Particle.FLAME, l, 10, 1.5, 3, 1.5, 0.02);
                w.spawnParticle(Particle.ASH, l, 25, 3, 5, 3, 0);
                w.spawnParticle(Particle.LARGE_SMOKE, l, 3, 2, 3, 2, 0.01);
                for (int i = 0; i < 4; i++) {
                    double a = r.nextDouble(Math.PI * 2);
                    w.spawnParticle(Particle.FALLING_LAVA, l.getX() + Math.cos(a) * 4.5, y + r.nextInt(-3, 8),
                            l.getZ() + Math.sin(a) * 4.5, 2, 0.2, 0.5, 0.2, 0);
                    w.spawnParticle(Particle.DRIPPING_LAVA, l.getX() + Math.cos(a) * 4.0, y + r.nextInt(-3, 8),
                            l.getZ() + Math.sin(a) * 4.0, 1, 0.1, 0.1, 0.1, 0);
                }

                if (y > ARRIVAL_Y + 14) p.setVelocity(new Vector(0, -1.3, 0));
                else if (y > ARRIVAL_Y + 3) p.setVelocity(new Vector(0, -0.6, 0));
                p.setFallDistance(0f);

                if (first && !silhouetteGone && y < ARRIVAL_Y + 38) {
                    silhouetteGone = true;
                    for (BlockDisplay d : silhouette) d.remove();
                    p.sendActionBar(Component.text("Another soul has fallen.", NamedTextColor.DARK_RED, TextDecoration.ITALIC));
                    p.sendMessage(Component.text("Another soul has fallen.", NamedTextColor.DARK_RED, TextDecoration.ITALIC));
                }

                if (y <= ARRIVAL_Y + 1.3 || (t > 20 && p.isOnGround()) || t > 400) {
                    if (t > 400) p.teleport(new Location(w, ARRIVAL_X + 0.5, ARRIVAL_Y + 1, ARRIVAL_Z + 0.5));
                    finish(true);
                    return;
                }
                t++;
            }

            private void finish(boolean land) {
                cancel();
                descending.remove(id);
                busy.remove(id);
                for (BlockDisplay d : throne) d.remove();
                for (BlockDisplay d : silhouette) d.remove();
                if (!land || !p.isOnline()) return;

                Location l = p.getLocation();
                World w = l.getWorld();
                w.spawnParticle(Particle.EXPLOSION_EMITTER, l, 3, 1, 0.5, 1, 0);
                w.spawnParticle(Particle.DUST, l.clone().add(0, 1, 0), 300, 3, 1.5, 3, 0, new Particle.DustOptions(Color.RED, 2f));
                w.spawnParticle(Particle.FLAME, l, 150, 4, 0.5, 4, 0.1);
                w.playSound(l, Sound.ENTITY_GENERIC_EXPLODE, 1f, 0.6f);
                w.playSound(l, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.8f, 0.6f);
                p.removePotionEffect(PotionEffectType.DARKNESS);
                p.showTitle(Title.title(
                        Component.text("THE INFERNAL WASTES", NamedTextColor.DARK_RED, TextDecoration.BOLD),
                        Component.text("\"There is no forgiveness down here.\"", NamedTextColor.GRAY, TextDecoration.ITALIC),
                        Title.Times.times(Duration.ofMillis(500), Duration.ofSeconds(4), Duration.ofSeconds(2))));
                p.getPersistentDataContainer().set(firstKey, PersistentDataType.BYTE, (byte) 1);
                plugin.embrace().begin(p);
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    /** The first-ever descent: a throne floating over a lava sea, a silhouette sitting on it. Visible only to this player. */
    private void spawnVision(Player p, List<BlockDisplay> throne, List<BlockDisplay> silhouette) {
        World w = plugin.world();
        double cx = ARRIVAL_X + 0.5, cy = ARRIVAL_Y + 70, cz = ARRIVAL_Z + 40;
        // lava "sea" below the throne
        throne.add(display(p, w, cx - 9, cy - 3, cz - 9, Material.LAVA, 18, 1, 18, false));
        // throne: base, seat, back (south side, so its front faces the falling player), armrests
        throne.add(display(p, w, cx - 1.5, cy, cz - 1.5, Material.BLACKSTONE, 3, 1, 3, false));
        throne.add(display(p, w, cx - 0.8, cy + 1, cz - 0.8, Material.POLISHED_BLACKSTONE_BRICKS, 1.6f, 0.6f, 1.6f, false));
        throne.add(display(p, w, cx - 1.1, cy + 1, cz + 0.6, Material.POLISHED_BLACKSTONE_BRICKS, 2.2f, 5f, 0.7f, false));
        throne.add(display(p, w, cx - 1.3, cy + 1, cz - 0.8, Material.POLISHED_BLACKSTONE_BRICKS, 0.5f, 1.2f, 1.6f, false));
        throne.add(display(p, w, cx + 0.8, cy + 1, cz - 0.8, Material.POLISHED_BLACKSTONE_BRICKS, 0.5f, 1.2f, 1.6f, false));
        // silhouette: body + head, glowing red
        silhouette.add(display(p, w, cx - 0.35, cy + 1.6, cz - 0.3, Material.BLACK_CONCRETE, 0.7f, 1.2f, 0.5f, true));
        silhouette.add(display(p, w, cx - 0.25, cy + 2.8, cz - 0.25, Material.BLACK_CONCRETE, 0.5f, 0.5f, 0.5f, true));
    }

    private BlockDisplay display(Player p, World w, double x, double y, double z, Material m,
                                 float sx, float sy, float sz, boolean glow) {
        BlockDisplay d = w.spawn(new Location(w, x, y, z), BlockDisplay.class, e -> {
            e.setBlock(m.createBlockData());
            e.setTransformation(new Transformation(new Vector3f(0, 0, 0), new AxisAngle4f(0, 0, 0, 1),
                    new Vector3f(sx, sy, sz), new AxisAngle4f(0, 0, 0, 1)));
            e.setBrightness(new Display.Brightness(15, 15));
            e.setVisibleByDefault(false);
            e.setPersistent(false);
            if (glow) {
                e.setGlowing(true);
                e.setGlowColorOverride(Color.RED);
            }
        });
        p.showEntity(plugin, d);
        return d;
    }

    // ------------------------------------------------------------------ ascension

    public void beginAscension(Player p, int tier) {
        UUID id = p.getUniqueId();
        if (!busy.add(id)) return;
        int ringTicks = tier >= 1 ? 20 : 40;
        p.playSound(p.getLocation(), Sound.BLOCK_PORTAL_TRIGGER, 0.6f, 0.5f);
        new BukkitRunnable() {
            int t = 0;

            @Override
            public void run() {
                if (!p.isOnline() || p.isDead()) {
                    busy.remove(id);
                    cancel();
                    return;
                }
                Location l = p.getLocation();
                World w = l.getWorld();
                if (t < ringTicks) {
                    for (int i = 0; i < 14; i++) {
                        double a = i * (Math.PI * 2 / 14) + t * 0.3;
                        w.spawnParticle(Particle.SOUL_FIRE_FLAME, l.getX() + Math.cos(a) * 1.8, l.getY() + t * 0.05,
                                l.getZ() + Math.sin(a) * 1.8, 1, 0, 0.1, 0, 0.01);
                    }
                    t++;
                    return;
                }
                cancel();
                Location dest = readOrigin(p);
                p.teleportAsync(dest).thenAccept(ok -> Bukkit.getScheduler().runTask(plugin, () -> {
                    busy.remove(id);
                    if (!ok || !p.isOnline()) return;
                    plugin.embrace().end(p);
                    p.removePotionEffect(PotionEffectType.DARKNESS);
                    Location a = p.getLocation();
                    a.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, a.clone().add(0, 1, 0), 80, 0.6, 1, 0.6, 0.05);
                    a.getWorld().playSound(a, Sound.ENTITY_ENDERMAN_TELEPORT, 1f, 0.5f);
                    p.sendActionBar(Component.text("You have climbed out of hell... for now.", NamedTextColor.GRAY));
                }));
            }
        }.runTaskTimer(plugin, 0L, 1L);
    }

    // ------------------------------------------------------------------ origin storage

    private void saveOrigin(Player p) {
        Location l = p.getLocation();
        String s = l.getWorld().getName() + ";" + l.getX() + ";" + l.getY() + ";" + l.getZ() + ";" + l.getYaw() + ";" + l.getPitch();
        p.getPersistentDataContainer().set(originKey, PersistentDataType.STRING, s);
    }

    private Location readOrigin(Player p) {
        String s = p.getPersistentDataContainer().get(originKey, PersistentDataType.STRING);
        if (s != null) {
            try {
                String[] a = s.split(";");
                World w = Bukkit.getWorld(a[0]);
                if (w != null) {
                    return new Location(w, Double.parseDouble(a[1]), Double.parseDouble(a[2]), Double.parseDouble(a[3]),
                            Float.parseFloat(a[4]), Float.parseFloat(a[5]));
                }
            } catch (RuntimeException ignored) {
                // fall through to the fallback below
            }
        }
        Location bed = p.getRespawnLocation();
        return bed != null ? bed : Bukkit.getWorlds().get(0).getSpawnLocation();
    }
}
