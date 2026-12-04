package dev.infernalwastes;

import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.WorldCreator;
import org.bukkit.plugin.java.JavaPlugin;

public final class InfernalWastesPlugin extends JavaPlugin {
    private World world;
    private InfernalGenerator generator;
    private Items items;
    private DataStore data;
    private WorldBuilder builder;
    private Gate gate;
    private Embrace embrace;
    private CrownManager crown;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        items = new Items(this);
        data = new DataStore(this);
        generator = new InfernalGenerator();

        String name = getConfig().getString("world-name", "infernal_wastes");
        WorldCreator wc = new WorldCreator(name)
                .environment(World.Environment.NETHER)
                .generator(generator)
                .biomeProvider(new InfernalGenerator.Biomes(generator))
                .generateStructures(false);
        world = wc.createWorld();
        if (world == null) {
            getLogger().severe("Could not create the Infernal Wastes world - disabling.");
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }
        world.setSpawnLocation(Consts.ARRIVAL_X, Consts.ARRIVAL_Y + 1, Consts.ARRIVAL_Z);

        builder = new WorldBuilder(this);
        gate = new Gate(this);
        embrace = new Embrace(this);
        crown = new CrownManager(this);

        items.registerRecipes();
        Bukkit.getPluginManager().registerEvents(items, this);
        Bukkit.getPluginManager().registerEvents(new InfernalListener(this), this);

        InfernalCommand cmd = new InfernalCommand(this);
        getCommand("infernal").setExecutor(cmd);
        getCommand("infernal").setTabCompleter(cmd);

        embrace.start();
        crown.start();

        if (!data.built()) {
            getLogger().info("First start: building the Infernal Wastes structures...");
            builder.buildAll();
        }
        getLogger().info("The Infernal Wastes are open.");
    }

    @Override
    public void onDisable() {
        if (embrace != null) embrace.stop();
        if (crown != null) crown.stop();
        if (items != null) items.unregisterRecipes();
        if (data != null) data.save();
    }

    public World world() { return world; }
    public InfernalGenerator generator() { return generator; }
    public Items items() { return items; }
    public DataStore data() { return data; }
    public WorldBuilder builder() { return builder; }
    public Gate gate() { return gate; }
    public Embrace embrace() { return embrace; }
    public CrownManager crown() { return crown; }
}
