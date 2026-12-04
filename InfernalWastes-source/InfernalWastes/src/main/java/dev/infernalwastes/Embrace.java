package dev.infernalwastes;

import dev.infernalwastes.InfernalGenerator.Region;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.*;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.damage.DamageSource;
import org.bukkit.damage.DamageType;
import org.bukkit.entity.Player;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * The Infernal Curse + Hell's Embrace.
 *
 * Time in the dimension (per player, restarts on every entry):
 *   0-5 min  : 1 HP (half a heart) every 30 s
 *   5-10 min : 1 HP every 20 s
 *   10-15min : same, plus random fire eruptions around the player
 *   15+ min  : 2 HP (one heart) every 20 s
 * Crown wearers are immune; Cinder Charm / Hellforged Chestplate shield against the atmosphere damage.
 */
public final class Embrace {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private static final class State {
        int seconds;
        int sinceDamage;
        int heat;
    }

    private final InfernalWastesPlugin plugin;
    private final Map<UUID, State> states = new HashMap<>();
    private BukkitTask task;

    public Embrace(InfernalWastesPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, 20L, 20L);
    }

    public void stop() {
        if (task != null) task.cancel();
    }

    public void begin(Player p) { states.put(p.getUniqueId(), new State()); }
    public void end(Player p) { states.remove(p.getUniqueId()); }
    public void setSeconds(Player p, int s) { states.computeIfAbsent(p.getUniqueId(), k -> new State()).seconds = s; }
    public int seconds(Player p) {
        State s = states.get(p.getUniqueId());
        return s == null ? 0 : s.seconds;
    }

    private void tick() {
        World w = plugin.world();
        states.keySet().removeIf(id -> {
            Player p = Bukkit.getPlayer(id);
            return p == null || !p.getWorld().equals(w);
        });
        ThreadLocalRandom rnd = ThreadLocalRandom.current();

        for (Player p : w.getPlayers()) {
            if (p.isDead() || p.getGameMode() == GameMode.SPECTATOR || p.getGameMode() == GameMode.CREATIVE) continue;
            if (plugin.gate().isDescending(p.getUniqueId())) continue;

            State s = states.computeIfAbsent(p.getUniqueId(), k -> new State());
            s.seconds++;
            boolean crown = plugin.items().wearsCrown(p);
            boolean shielded = crown || plugin.items().hasCinderProtection(p);
            Location loc = p.getLocation();
            Region region = plugin.generator().regionAt(loc.getBlockX(), loc.getBlockZ());

            // falling ash
            p.spawnParticle(Particle.ASH, loc.clone().add(0, 3, 0), 40, 8, 4, 8, 0);

            // Infernal Heat: fire resistance gets smothered now and then
            if (!crown) {
                if (s.heat > 0) {
                    s.heat--;
                    p.removePotionEffect(PotionEffectType.FIRE_RESISTANCE);
                } else if (rnd.nextInt(40) == 0) {
                    s.heat = 10;
                    p.removePotionEffect(PotionEffectType.FIRE_RESISTANCE);
                    p.sendActionBar(MM.deserialize("<dark_red>The heat smothers your protection..."));
                }
            } else {
                s.heat = 0;
            }

            // phase announcements
            if (s.seconds == 300) p.sendActionBar(MM.deserialize("<red>The air sharpens. Hell is noticing you."));
            if (s.seconds == 600) p.sendActionBar(MM.deserialize("<dark_red>The ground begins to erupt."));
            if (s.seconds == 900) p.sendActionBar(MM.deserialize("<dark_red><bold>Hell's Embrace tightens."));

            // Burning Atmosphere
            int interval = s.seconds >= 300 ? 20 : 30;
            double dmg = s.seconds >= 900 ? 2.0 : 1.0;
            if (!shielded) {
                if (++s.sinceDamage >= interval) {
                    s.sinceDamage = 0;
                    p.damage(dmg, DamageSource.builder(DamageType.MAGIC).build());
                    p.getWorld().spawnParticle(Particle.FLAME, p.getLocation().add(0, 1, 0), 10, 0.3, 0.5, 0.3, 0.02);
                }
            } else {
                s.sinceDamage = 0;
            }

            // Ash Blindness in the Ashen Kingdom
            if (region == Region.ASHEN && !shielded && rnd.nextInt(30) == 0) {
                p.addPotionEffect(new PotionEffect(PotionEffectType.DARKNESS, 60, 0, false, true, true));
            }

            // eruptions
            if (s.seconds >= 600 && rnd.nextInt(9) == 0) erupt(p);
            else if (region == Region.PITS && rnd.nextInt(30) == 0) erupt(p);
        }
    }

    private void erupt(Player p) {
        World w = p.getWorld();
        ThreadLocalRandom r = ThreadLocalRandom.current();
        double ang = r.nextDouble(Math.PI * 2), dist = 3 + r.nextDouble(8);
        int x = (int) Math.floor(p.getLocation().getX() + Math.cos(ang) * dist);
        int z = (int) Math.floor(p.getLocation().getZ() + Math.sin(ang) * dist);
        int py = p.getLocation().getBlockY();
        int gy = -1;
        for (int y = py + 4; y > Math.max(1, py - 10); y--) {
            Block b = w.getBlockAt(x, y, z);
            if (b.getType().isSolid() && !b.getRelative(BlockFace.UP).getType().isSolid()) {
                gy = y;
                break;
            }
        }
        if (gy < 0) return;
        Location l = new Location(w, x + 0.5, gy + 1, z + 0.5);
        w.spawnParticle(Particle.LAVA, l, 20, 0.8, 0.1, 0.8, 0);
        w.playSound(l, Sound.BLOCK_LAVA_POP, 1f, 0.6f);
        Bukkit.getScheduler().runTaskLater(plugin, () -> {
            w.spawnParticle(Particle.FLAME, l.clone().add(0, 1, 0), 120, 0.8, 1.6, 0.8, 0.08);
            w.spawnParticle(Particle.LAVA, l.clone().add(0, 1, 0), 40, 0.8, 1, 0.8, 0);
            w.playSound(l, Sound.ENTITY_GENERIC_EXPLODE, 0.8f, 0.7f);
            for (Player o : w.getNearbyPlayers(l, 3.0)) {
                if (plugin.items().wearsCrown(o)) continue;
                if (o.getGameMode() == GameMode.CREATIVE || o.getGameMode() == GameMode.SPECTATOR) continue;
                o.setFireTicks(100);
                o.damage(3.0);
            }
            Block above = l.getBlock();
            if (above.getType() == Material.AIR && r.nextInt(3) == 0) above.setType(Material.FIRE);
        }, 20L);
    }
}
