package dev.infernalwastes;

import com.destroystokyo.paper.event.player.PlayerSetSpawnEvent;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.Tag;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.entity.Enemy;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Piglin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Slime;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityToggleGlideEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerPortalEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerTeleportEvent.TeleportCause;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.LootGenerateEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;

import static dev.infernalwastes.InfernalGenerator.Region;

/** Dimension rules, item handling and loot. */
public final class InfernalListener implements Listener {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    private static final Set<String> HEART_TABLES = Set.of(
            "minecraft:chests/nether_bridge", "minecraft:chests/bastion_treasure", "minecraft:chests/bastion_other",
            "minecraft:chests/bastion_bridge", "minecraft:chests/bastion_hoglin_stable", "minecraft:chests/ruined_portal");

    private final InfernalWastesPlugin plugin;

    public InfernalListener(InfernalWastesPlugin plugin) {
        this.plugin = plugin;
    }

    private World world() { return plugin.world(); }
    private boolean inWorld(Player p) { return p.getWorld().equals(world()); }

    // ------------------------------------------------------------------ interaction

    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent e) {
        Action a = e.getAction();
        if (a != Action.RIGHT_CLICK_AIR && a != Action.RIGHT_CLICK_BLOCK) return;
        Player p = e.getPlayer();
        ItemStack it = e.getItem();
        Items.Id id = plugin.items().idOf(it);

        // no beds in the Infernal Wastes
        if (a == Action.RIGHT_CLICK_BLOCK && inWorld(p) && e.getClickedBlock() != null
                && Tag.BEDS.isTagged(e.getClickedBlock().getType())) {
            e.setCancelled(true);
            p.sendActionBar(MM.deserialize("<dark_red>Nobody sleeps in hell."));
            return;
        }

        if (id == Items.Id.HELLBOUND_LANTERN) {
            e.setCancelled(true);
            plugin.gate().use(p, it);
            return;
        }

        if (e.getHand() != EquipmentSlot.HAND) return;

        // throne-room altars
        if (a == Action.RIGHT_CLICK_BLOCK && inWorld(p) && e.getClickedBlock() != null) {
            if (plugin.builder().tryPedestal(p, e.getClickedBlock(), it)) {
                e.setCancelled(true);
                return;
            }
        }

        // Infernal Fragment: absorb the remains of a fallen soul
        if (id == Items.Id.INFERNAL_FRAGMENT) {
            e.setCancelled(true);
            it.setAmount(it.getAmount() - 1);
            p.addPotionEffect(new PotionEffect(PotionEffectType.ABSORPTION, 600, 1));
            p.addPotionEffect(new PotionEffect(PotionEffectType.REGENERATION, 200, 0));
            p.getWorld().spawnParticle(Particle.SOUL, p.getLocation().add(0, 1, 0), 30, 0.4, 0.6, 0.4, 0.02);
            p.playSound(p.getLocation(), Sound.PARTICLE_SOUL_ESCAPE, 1f, 0.6f);
            return;
        }

        // Crown of the Damned: Infernal Authority (sneak + right-click while wearing it)
        if (p.isSneaking() && plugin.crown().worn(p)) {
            plugin.crown().authority(p);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (plugin.items().idOf(e.getItemInHand()) != null && e.getItemInHand().getType() == Material.LANTERN) {
            e.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------ dimension rules

    @EventHandler(ignoreCancelled = true)
    public void onGlide(EntityToggleGlideEvent e) {
        if (!(e.getEntity() instanceof Player p) || !inWorld(p)) return;
        if (e.isGliding() && !plugin.crown().worn(p)) {
            e.setCancelled(true);
            p.sendActionBar(MM.deserialize("<dark_red>The wings of the living cannot carry you here."));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPortal(PlayerPortalEvent e) {
        if (!e.getFrom().getWorld().equals(world())) return;
        TeleportCause c = e.getCause();
        if (c != TeleportCause.NETHER_PORTAL && c != TeleportCause.END_PORTAL && c != TeleportCause.END_GATEWAY) return;
        if (plugin.crown().worn(e.getPlayer())) return;
        e.setCancelled(true);
        e.getPlayer().sendActionBar(MM.deserialize("<dark_red>There is no easy escape."));
    }

    @EventHandler(ignoreCancelled = true)
    public void onSetSpawn(PlayerSetSpawnEvent e) {
        Location l = e.getLocation();
        if (l != null && l.getWorld() != null && l.getWorld().equals(world())) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onDamage(EntityDamageEvent e) {
        if (!(e.getEntity() instanceof Player p)) return;
        if (e.getCause() == EntityDamageEvent.DamageCause.FALL && plugin.gate().isDescending(p.getUniqueId())) {
            e.setCancelled(true);
            return;
        }
        if (!inWorld(p) || !plugin.crown().worn(p)) return;
        switch (e.getCause()) {
            case FIRE, FIRE_TICK, LAVA, HOT_FLOOR -> {
                e.setCancelled(true);
                p.setFireTicks(0);
            }
            default -> { }
        }
    }

    // ------------------------------------------------------------------ world changes / joins

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        Player p = e.getPlayer();
        if (e.getFrom().equals(world())) plugin.embrace().end(p);
        if (inWorld(p) && !plugin.gate().isDescending(p.getUniqueId())) plugin.embrace().begin(p);
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        if (inWorld(e.getPlayer())) plugin.embrace().begin(e.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        plugin.embrace().end(e.getPlayer());
        plugin.crown().cleanup(e.getPlayer());
    }

    @EventHandler
    public void onChunk(ChunkLoadEvent e) {
        if (e.isNewChunk() && e.getWorld().equals(world())) plugin.builder().onNewChunk(e.getChunk());
    }

    // ------------------------------------------------------------------ death penalty & drops

    @EventHandler
    public void onPlayerDeath(PlayerDeathEvent e) {
        Player p = e.getEntity();
        if (!inWorld(p)) return;
        plugin.embrace().end(p);
        p.getWorld().dropItemNaturally(p.getLocation(), plugin.items().create(Items.Id.INFERNAL_FRAGMENT));
    }

    @EventHandler
    public void onMobDeath(EntityDeathEvent e) {
        LivingEntity le = e.getEntity();
        if (le instanceof Player || !le.getWorld().equals(world())) return;
        if (le instanceof Slime s && s.getSize() < 4) return;
        if (!(le instanceof Enemy) && !(le instanceof Piglin)) return;
        EntityType t = le.getType();
        boolean elite = t == EntityType.BLAZE || t == EntityType.WITHER_SKELETON;
        double chance = elite
                ? plugin.getConfig().getDouble("drops.core-chance-elite", 0.08)
                : plugin.getConfig().getDouble("drops.core-chance", 0.03);
        if (ThreadLocalRandom.current().nextDouble() < chance) {
            e.getDrops().add(plugin.items().create(Items.Id.INFERNAL_CORE));
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Player p = e.getPlayer();
        if (!inWorld(p) || p.getGameMode() == GameMode.CREATIVE) return;
        Material m = e.getBlock().getType();
        Location l = e.getBlock().getLocation().add(0.5, 0.5, 0.5);
        if (m == Material.NETHER_QUARTZ_ORE
                && plugin.generator().regionAt(l.getBlockX(), l.getBlockZ()) == Region.ASHEN) {
            e.setDropItems(false);
            int n = 1 + (ThreadLocalRandom.current().nextInt(100) < 50 ? 1 : 0);
            l.getWorld().dropItemNaturally(l, plugin.items().create(Items.Id.ASHEN_SHARD, n));
        } else if (m == Material.MAGMA_BLOCK
                && ThreadLocalRandom.current().nextDouble() < plugin.getConfig().getDouble("drops.cinder-from-magma-chance", 0.20)) {
            l.getWorld().dropItemNaturally(l, plugin.items().create(Items.Id.CINDER_FRAGMENT));
        }
    }

    /** Infernal Hearts turn up in rare Nether structure chests. */
    @EventHandler
    public void onLoot(LootGenerateEvent e) {
        String key = e.getLootTable().getKey().toString();
        if (!HEART_TABLES.contains(key)) return;
        double chance = key.endsWith("bastion_treasure")
                ? plugin.getConfig().getDouble("loot.heart-chance-treasure", 0.35)
                : plugin.getConfig().getDouble("loot.heart-chance", 0.10);
        if (ThreadLocalRandom.current().nextDouble() < chance) {
            e.getLoot().add(plugin.items().create(Items.Id.INFERNAL_HEART));
        }
    }

    // ------------------------------------------------------------------ one-crown rule

    @EventHandler
    public void onItemSpawn(ItemSpawnEvent e) {
        if (plugin.items().isCrown(e.getEntity().getItemStack())) {
            e.getEntity().setInvulnerable(true);
            e.getEntity().setUnlimitedLifetime(true);
        }
    }

    @EventHandler
    public void onItemDespawn(ItemDespawnEvent e) {
        if (plugin.items().isCrown(e.getEntity().getItemStack())) e.setCancelled(true);
    }
}
