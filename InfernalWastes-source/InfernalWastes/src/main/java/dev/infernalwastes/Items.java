package dev.infernalwastes;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Keyed;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.PrepareItemCraftEvent;
import org.bukkit.inventory.*;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/** All custom items, their identification (PDC) and crafting recipes. */
public final class Items implements Listener {
    private static final MiniMessage MM = MiniMessage.miniMessage();

    public enum Id {
        HELLBOUND_LANTERN(Material.LANTERN, "<!italic><gradient:#ff4a1c:#8b0000>Hellbound Lantern</gradient>", true,
                "<!italic><dark_gray>\"It doesn't light the way. It shows you where the way ends.\"",
                "",
                "<!italic><gray>Right-click: <red>Gate of Damnation",
                "<!italic><dark_gray>Consumes an Infernal Heart to descend.",
                "<!italic><dark_gray>Works as an exit only at designated exits."),
        INFERNAL_HEART(Material.RED_DYE, "<!italic><dark_red>Infernal Heart", true,
                "<!italic><gray>One journey into the Infernal Wastes.",
                "<!italic><dark_gray>Powers the Hellbound Lantern."),
        INFERNAL_CORE(Material.NETHER_STAR, "<!italic><red>Infernal Core", true,
                "<!italic><gray>Used to forge powerful hell-themed gear."),
        ASHEN_SHARD(Material.ECHO_SHARD, "<!italic><gray>Ashen Shard", false,
                "<!italic><dark_gray>Found in the Ashen Kingdom."),
        HEART_OF_DAMNATION(Material.HEART_OF_THE_SEA, "<!italic><dark_red><bold>Heart of Damnation", true,
                "<!italic><gray>Still beating. Used to awaken the Hellbound Lantern."),
        CINDER_FRAGMENT(Material.CHARCOAL, "<!italic><gold>Cinder Fragment", false,
                "<!italic><gray>Used to craft gear that shields you from the dimension's heat."),
        INFERNAL_FRAGMENT(Material.MAGMA_CREAM, "<!italic><red>Infernal Fragment", true,
                "<!italic><gray>All that remains of a fallen soul.",
                "<!italic><dark_gray>Right-click to absorb it."),
        CINDER_CHARM(Material.BLAZE_POWDER, "<!italic><gold>Cinder Charm", true,
                "<!italic><gray>Hold in your <white>off-hand</white> to shrug off the",
                "<!italic><gray>Burning Atmosphere and Ash Blindness."),
        CROWN_OF_THE_DAMNED(Material.NETHERITE_HELMET, "<!italic><gradient:#ff0000:#ffaa00>Crown of the Damned</gradient>", true,
                "<!italic><dark_gray>\"Even hell must bow to its king.\"",
                "",
                "<!italic><red>Ruler of Hell <gray>(worn)",
                "<!italic><gray>Free of every curse of the Infernal Wastes.",
                "<!italic><red>Infernal Authority <gray>(sneak + right-click, worn)",
                "<!italic><dark_gray>Only one can exist."),
        INFERNAL_BLADE(Material.NETHERITE_SWORD, "<!italic><gradient:#ff6a00:#8b0000>Infernal Blade</gradient>", true,
                "<!italic><gray>Forged from an Infernal Core and Ashen Shards."),
        HELLFORGED_CHESTPLATE(Material.NETHERITE_CHESTPLATE, "<!italic><gradient:#ff6a00:#8b0000>Hellforged Chestplate</gradient>", true,
                "<!italic><gray>Cinder-lined. Protects against the Burning Atmosphere.");

        final Material material;
        final String name;
        final boolean glint;
        final String[] lore;

        Id(Material material, String name, boolean glint, String... lore) {
            this.material = material;
            this.name = name;
            this.glint = glint;
            this.lore = lore;
        }

        public String plainName() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final String[] FIRST_PRISONER = {
            "They told us this place would hold our sins. They never told us it would remember them.",
            "I stopped counting the days when the ash stopped looking like ash. It looks like faces now.",
            "The walls were not built to keep us out. Read the marks on the inside of the throne room door.",
            "Whatever sits upon the throne is not a king. A king can be crowned. This was only ever patient.",
            "They built this place to hold what even the Nether refused. We were the lock, not the prisoners.",
            "If you wear the crown, the curse leaves you. Ask yourself why it was ever made to.",
            "The lantern does not light the way. I carried it down. I do not remember who carried it before me."
    };

    private final InfernalWastesPlugin plugin;
    public final NamespacedKey itemKey;
    public final NamespacedKey tierKey;
    public final NamespacedKey specialKey;
    private final List<NamespacedKey> recipeKeys = new ArrayList<>();

    public Items(InfernalWastesPlugin plugin) {
        this.plugin = plugin;
        this.itemKey = new NamespacedKey(plugin, "item");
        this.tierKey = new NamespacedKey(plugin, "tier");
        this.specialKey = new NamespacedKey(plugin, "special_chest");
    }

    // ------------------------------------------------------------------ creation

    public ItemStack create(Id id) {
        return create(id, 1);
    }

    public ItemStack create(Id id, int amount) {
        ItemStack stack = new ItemStack(id.material, amount);
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(MM.deserialize(id.name));
        List<Component> lore = new ArrayList<>();
        for (String line : id.lore) lore.add(MM.deserialize(line));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(itemKey, PersistentDataType.STRING, id.name());
        if (id.glint) meta.setEnchantmentGlintOverride(true);
        switch (id) {
            case CROWN_OF_THE_DAMNED -> {
                meta.addEnchant(Enchantment.PROTECTION, 4, true);
                meta.addEnchant(Enchantment.UNBREAKING, 3, true);
                meta.setUnbreakable(true);
            }
            case INFERNAL_BLADE -> {
                meta.addEnchant(Enchantment.SHARPNESS, 5, true);
                meta.addEnchant(Enchantment.FIRE_ASPECT, 2, true);
                meta.addEnchant(Enchantment.UNBREAKING, 3, true);
            }
            case HELLFORGED_CHESTPLATE -> {
                meta.addEnchant(Enchantment.PROTECTION, 4, true);
                meta.addEnchant(Enchantment.FIRE_PROTECTION, 4, true);
                meta.addEnchant(Enchantment.UNBREAKING, 3, true);
            }
            default -> { }
        }
        stack.setItemMeta(meta);
        return stack;
    }

    public ItemStack createLantern(int tier) {
        ItemStack stack = create(Id.HELLBOUND_LANTERN);
        if (tier <= 0) return stack;
        ItemMeta meta = stack.getItemMeta();
        meta.displayName(MM.deserialize("<!italic><gradient:#ffcc00:#ff2a00>Hellbound Lantern <dark_red>(Awakened)</dark_red></gradient>"));
        List<Component> lore = new ArrayList<>(meta.lore());
        lore.add(MM.deserialize("<!italic><gold>Awakened: <gray>faster gate, shorter cooldown."));
        meta.lore(lore);
        meta.getPersistentDataContainer().set(tierKey, PersistentDataType.INTEGER, tier);
        stack.setItemMeta(meta);
        return stack;
    }

    public ItemStack loreBook(int index) {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        BookMeta meta = (BookMeta) book.getItemMeta();
        meta.title(Component.text("The First Prisoner, " + roman(index)));
        meta.author(Component.text("The First Prisoner"));
        meta.addPages(Component.text(FIRST_PRISONER[Math.floorMod(index, FIRST_PRISONER.length)]));
        book.setItemMeta(meta);
        return book;
    }

    private static String roman(int i) {
        String[] r = {"I", "II", "III", "IV", "V", "VI", "VII"};
        return r[Math.floorMod(i, r.length)];
    }

    public ItemStack randomLoreBook(Random r) {
        return loreBook(r.nextInt(FIRST_PRISONER.length));
    }

    // ------------------------------------------------------------------ identification

    public Id idOf(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return null;
        String s = stack.getItemMeta().getPersistentDataContainer().get(itemKey, PersistentDataType.STRING);
        if (s == null) return null;
        try {
            return Id.valueOf(s);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    public int lanternTier(ItemStack stack) {
        if (stack == null || !stack.hasItemMeta()) return 0;
        Integer t = stack.getItemMeta().getPersistentDataContainer().get(tierKey, PersistentDataType.INTEGER);
        return t == null ? 0 : t;
    }

    public boolean isCrown(ItemStack stack) {
        return idOf(stack) == Id.CROWN_OF_THE_DAMNED;
    }

    public boolean wearsCrown(Player p) {
        return isCrown(p.getInventory().getHelmet());
    }

    /** Offhand Cinder Charm or Hellforged Chestplate shields against the Burning Atmosphere. */
    public boolean hasCinderProtection(Player p) {
        return idOf(p.getInventory().getItemInOffHand()) == Id.CINDER_CHARM
                || idOf(p.getInventory().getChestplate()) == Id.HELLFORGED_CHESTPLATE;
    }

    public boolean consume(Player p, Id id, int amount) {
        PlayerInventory inv = p.getInventory();
        int have = 0;
        for (ItemStack s : inv.getContents()) if (idOf(s) == id) have += s.getAmount();
        if (have < amount) return false;
        int left = amount;
        for (int i = 0; i < inv.getSize() && left > 0; i++) {
            ItemStack s = inv.getItem(i);
            if (idOf(s) != id) continue;
            int take = Math.min(left, s.getAmount());
            s.setAmount(s.getAmount() - take);
            if (s.getAmount() <= 0) inv.setItem(i, null);
            left -= take;
        }
        return true;
    }

    // ------------------------------------------------------------------ recipes

    public void registerRecipes() {
        if (plugin.getConfig().getBoolean("recipes.lantern", true)) {
            ShapedRecipe r = shaped("hellbound_lantern", createLantern(0));
            r.shape("BSB", "SLS", "BSB");
            r.setIngredient('B', Material.BLAZE_ROD);
            r.setIngredient('S', Material.NETHERITE_SCRAP);
            r.setIngredient('L', Material.SOUL_LANTERN);
            add(r);
        }

        NamespacedKey upKey = new NamespacedKey(plugin, "hellbound_lantern_awakened");
        ShapelessRecipe up = new ShapelessRecipe(upKey, createLantern(1));
        up.addIngredient(new RecipeChoice.ExactChoice(createLantern(0)));
        up.addIngredient(new RecipeChoice.ExactChoice(create(Id.HEART_OF_DAMNATION)));
        add(up);

        ShapedRecipe charm = shaped("cinder_charm", create(Id.CINDER_CHARM));
        charm.shape(" C ", "CGC", " C ");
        charm.setIngredient('C', new RecipeChoice.ExactChoice(create(Id.CINDER_FRAGMENT)));
        charm.setIngredient('G', Material.GOLD_INGOT);
        add(charm);

        ShapedRecipe blade = shaped("infernal_blade", create(Id.INFERNAL_BLADE));
        blade.shape("ACA", " N ", " R ");
        blade.setIngredient('A', new RecipeChoice.ExactChoice(create(Id.ASHEN_SHARD)));
        blade.setIngredient('C', new RecipeChoice.ExactChoice(create(Id.INFERNAL_CORE)));
        blade.setIngredient('N', Material.NETHERITE_SWORD);
        blade.setIngredient('R', Material.BLAZE_ROD);
        add(blade);

        ShapedRecipe plate = shaped("hellforged_chestplate", create(Id.HELLFORGED_CHESTPLATE));
        plate.shape("FKF", " P ", "F F");
        plate.setIngredient('F', new RecipeChoice.ExactChoice(create(Id.CINDER_FRAGMENT)));
        plate.setIngredient('K', new RecipeChoice.ExactChoice(create(Id.INFERNAL_CORE)));
        plate.setIngredient('P', Material.NETHERITE_CHESTPLATE);
        add(plate);
    }

    private ShapedRecipe shaped(String key, ItemStack result) {
        return new ShapedRecipe(new NamespacedKey(plugin, key), result);
    }

    private void add(Recipe recipe) {
        if (recipe instanceof Keyed k) {
            plugin.getServer().removeRecipe(k.getKey());
            recipeKeys.add(k.getKey());
        }
        plugin.getServer().addRecipe(recipe);
    }

    public void unregisterRecipes() {
        for (NamespacedKey k : recipeKeys) plugin.getServer().removeRecipe(k);
        recipeKeys.clear();
    }

    // ------------------------------------------------------------------ guards

    /** Custom items must never be usable as ingredients in vanilla recipes (e.g. Infernal Core = Nether Star). */
    @EventHandler
    public void onPrepare(PrepareItemCraftEvent e) {
        Recipe r = e.getRecipe();
        if (r == null) return;
        if (r instanceof Keyed k && k.getKey().getNamespace().equals(plugin.getName().toLowerCase(Locale.ROOT))) return;
        for (ItemStack s : e.getInventory().getMatrix()) {
            if (idOf(s) != null) {
                e.getInventory().setResult(null);
                return;
            }
        }
    }

    @EventHandler
    public void onFuel(FurnaceBurnEvent e) {
        if (idOf(e.getFuel()) != null) e.setCancelled(true);
    }
}
