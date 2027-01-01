package com.bgsoftware.wildstacker;

import com.bgsoftware.common.dependencies.DependenciesManager;
import com.bgsoftware.wildstacker.api.WildStacker;
import com.bgsoftware.wildstacker.api.WildStackerAPI;
import com.bgsoftware.wildstacker.barrelmenu.BarrelMenuListener;
import com.bgsoftware.wildstacker.barrelmenu.BarrelMenuManager;
import com.bgsoftware.wildstacker.command.CommandsHandler;
import com.bgsoftware.wildstacker.handlers.DataHandler;
import com.bgsoftware.wildstacker.handlers.LootHandler;
import com.bgsoftware.wildstacker.handlers.ProvidersHandler;
import com.bgsoftware.wildstacker.handlers.SettingsHandler;
import com.bgsoftware.wildstacker.handlers.SystemHandler;
import com.bgsoftware.wildstacker.handlers.UpgradesHandler;
import com.bgsoftware.wildstacker.hooks.PaperChunksHook;
import com.bgsoftware.wildstacker.hooks.PlaceholderAPIHook;
import com.bgsoftware.wildstacker.listeners.BarrelAimListener;
import com.bgsoftware.wildstacker.listeners.BarrelsListener;
import com.bgsoftware.wildstacker.listeners.ChunksListener;
import com.bgsoftware.wildstacker.listeners.EntitiesListener;
import com.bgsoftware.wildstacker.listeners.ItemsListener;
import com.bgsoftware.wildstacker.listeners.MenusListener;
import com.bgsoftware.wildstacker.listeners.NoClaimConflictListener;
import com.bgsoftware.wildstacker.listeners.PaperListener;
import com.bgsoftware.wildstacker.listeners.PickupItemListener;
import com.bgsoftware.wildstacker.listeners.PlayersListener;
import com.bgsoftware.wildstacker.listeners.ServerTickListener;
import com.bgsoftware.wildstacker.listeners.ShulkerOversizedPatch;
import com.bgsoftware.wildstacker.listeners.SpawnersListener;
import com.bgsoftware.wildstacker.listeners.ToolsListener;
import com.bgsoftware.wildstacker.menu.WildMenu;
import com.bgsoftware.wildstacker.nms.NMSAdapter;
import com.bgsoftware.wildstacker.nms.NMSEntities;
import com.bgsoftware.wildstacker.nms.NMSHolograms;
import com.bgsoftware.wildstacker.nms.NMSSpawners;
import com.bgsoftware.wildstacker.nms.NMSWorld;
import com.bgsoftware.wildstacker.utils.entity.EntityStorage;
import com.bgsoftware.wildstacker.utils.entity.logic.DeathSimulation;
import com.bgsoftware.wildstacker.utils.threads.Executor;
import com.bgsoftware.wildstacker.utils.threads.StackService;
import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Chunk;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.InventoryView;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import java.util.logging.Level;

public final class WildStackerPlugin extends JavaPlugin implements WildStacker {

    private static WildStackerPlugin plugin;

    private volatile SettingsHandler settingsHandler;
    private SystemHandler systemManager;
    private UpgradesHandler upgradesHandler;
    private DataHandler dataHandler;
    private ProvidersHandler providersHandler;
    private BarrelMenuManager barrelMenu;
    private volatile LootHandler lootHandler;

    private NMSAdapter nmsAdapter;
    private NMSHolograms nmsHolograms;
    private NMSSpawners nmsSpawners;
    private NMSEntities nmsEntities;
    private NMSWorld nmsWorld;

    private boolean shouldEnable = true;

    public static void log(String message) {
        message = ChatColor.translateAlternateColorCodes('&', message);
        if (message.contains(ChatColor.COLOR_CHAR + "")) {
            Bukkit.getConsoleSender().sendMessage("[WildStacker] " + message);
        } else {
            plugin.getLogger().info(message);
        }
    }

    public static WildStackerPlugin getPlugin() {
        return plugin;
    }

    @Override
    public void onLoad() {
        plugin = this;

        DependenciesManager.inject(this);
        DeathSimulation.injectEntityDamageHandlerList();
        PickupItemListener.injectHandlerLists();

        // Setting the default locale to English will fix issues related to using upper case in Turkish.
        // https://stackoverflow.com/questions/11063102/using-locales-with-javas-tolowercase-and-touppercase
        java.util.Locale.setDefault(java.util.Locale.ENGLISH);

        shouldEnable = loadNMSAdapter();
        loadAPI();

        // The table of legacy materials takes three seconds to compute: about 1,500 items through every data fixer.
        // It is computed beside the startup, and not because this plugin needs it: the server computes it the first
        // time any old plugin asks for a legacy material, and would freeze for that long with players online.
        if (shouldEnable) {
            Thread legacyMaterials = new Thread(this.nmsAdapter::loadLegacy, "WildStacker legacy materials");
            legacyMaterials.setDaemon(true);
            legacyMaterials.start();
        }

        if (!shouldEnable)
            log("&cThere was an error while loading the plugin.");
    }

    @Override
    public void onDisable() {
        if (nmsAdapter != null)
            nmsAdapter.stopSpawnerItemConversion();

        log("Cancelling tasks...");

        Bukkit.getScheduler().cancelTasks(this);

        log("Shutting down stacking service...");

        StackService.stop();

        if (shouldEnable) {
            closeMenus();

            log("Performing entity&items save");

            for (World world : Bukkit.getWorlds()) {
                for (Chunk chunk : world.getLoadedChunks())
                    systemManager.handleChunkUnload(chunk, SystemHandler.CHUNK_FULL_STAGE);
            }

            //We need to save the entire database
            systemManager.performCacheSave();

            log("Clearing database...");
            //We need to close the connection
            dataHandler.clearDatabase();
        }

        log("Stopping executor...");

        Executor.stop();

        EntityStorage.clearCache();
    }

    @Override
    public void onEnable() {
        if (!shouldEnable) {
            Bukkit.getPluginManager().disablePlugin(this);
            return;
        }

        log("******** ENABLE START ********");

        dataHandler = new DataHandler(this);
        systemManager = new SystemHandler(this);
        upgradesHandler = new UpgradesHandler();
        settingsHandler = new SettingsHandler(this);
        providersHandler = new ProvidersHandler(this);
        lootHandler = new LootHandler(this);

        barrelMenu = new BarrelMenuManager(this);

        Locale.reload();

        BarrelsListener barrelsListener = new BarrelsListener(this);
        getServer().getPluginManager().registerEvents(barrelsListener, this);
        if (getServer().getPluginManager().isPluginEnabled("PlaceholderAPI"))
            PlaceholderAPIHook.register(this, barrelsListener);
        getServer().getPluginManager().registerEvents(new BarrelAimListener(this), this);
        getServer().getPluginManager().registerEvents(new BarrelMenuListener(this, barrelMenu), this);
        getServer().getPluginManager().registerEvents(new ChunksListener(this), this);
        getServer().getPluginManager().registerEvents(new EntitiesListener(this), this);
        getServer().getPluginManager().registerEvents(new ItemsListener(this), this);
        getServer().getPluginManager().registerEvents(new MenusListener(), this);
        getServer().getPluginManager().registerEvents(new NoClaimConflictListener(this), this);
        getServer().getPluginManager().registerEvents(new PlayersListener(this), this);
        getServer().getPluginManager().registerEvents(new ShulkerOversizedPatch(), this);
        getServer().getPluginManager().registerEvents(new SpawnersListener(this), this);
        getServer().getPluginManager().registerEvents(new ToolsListener(this), this);

        getServer().getPluginManager().registerEvents(new ServerTickListener(), this);
        getServer().getPluginManager().registerEvents(new PaperListener(), this);
        PaperChunksHook.register(this);

        CommandsHandler commandsHandler = new CommandsHandler(this);
        getCommand("stacker").setExecutor(commandsHandler);
        getCommand("stacker").setTabCompleter(commandsHandler);

        // Old spawner items (they hold the position of a block) become the current one, and stack with the new ones
        nmsAdapter.startSpawnerItemConversion(this);

        log("******** ENABLE DONE ********");
    }

    /**
     * The listeners are already gone: a menu left open would give its buttons to the player, and what was put in
     * the menu of a barrel would be lost.
     */
    private void closeMenus() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            InventoryView view = player.getOpenInventory();
            if (!(view.getTopInventory().getHolder(false) instanceof WildMenu wildMenu))
                continue;

            try {
                wildMenu.onMenuClose(new InventoryCloseEvent(view));
            } catch (Exception error) {
                getLogger().log(Level.SEVERE, "Error while closing the menu of " + player.getName(), error);
            }
            player.closeInventory();
        }
    }

    private void loadAPI() {
        try {
            WildStackerAPI.setPluginInstance(this);
        } catch (UnsupportedOperationException ex) {
            log("Failed to set-up API - disabling plugin...");
            ex.printStackTrace();
            shouldEnable = false;
        }
    }

    private boolean loadNMSAdapter() {
        // The nms package calls the internals of one version: on another one, it must not even be tried.
        String supportedVersion = getSupportedVersion();
        String serverVersion = Bukkit.getMinecraftVersion();
        if (!serverVersion.equals(supportedVersion) && !serverVersion.startsWith(supportedVersion + ".")) {
            log("&cThis build is for Minecraft " + supportedVersion + ", the server runs " + serverVersion + ".");
            log("&cSee \"Following a new version\" in the README of the plugin.");
            return false;
        }

        this.nmsAdapter = new NMSAdapter();
        this.nmsEntities = new NMSEntities();
        this.nmsHolograms = new NMSHolograms();
        this.nmsSpawners = new NMSSpawners();
        this.nmsWorld = new NMSWorld();
        return true;
    }

    private String getSupportedVersion() {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(
                Objects.requireNonNull(getResource("plugin.yml")), StandardCharsets.UTF_8)).getString("minecraft-version", "");
    }

    public NMSAdapter getNMSAdapter() {
        return nmsAdapter;
    }

    public NMSHolograms getNMSHolograms() {
        return nmsHolograms;
    }

    public NMSSpawners getNMSSpawners() {
        return nmsSpawners;
    }

    public NMSEntities getNMSEntities() {
        return nmsEntities;
    }

    public NMSWorld getNMSWorld() {
        return nmsWorld;
    }

    public LootHandler getLootHandler() {
        return lootHandler;
    }

    public void setLootHandler(LootHandler lootHandler) {
        this.lootHandler = lootHandler;
    }

    public ProvidersHandler getProviders() {
        return providersHandler;
    }

    public BarrelMenuManager getBarrelMenu() {
        return barrelMenu;
    }

    public DataHandler getDataHandler() {
        return dataHandler;
    }

    @Override
    public SystemHandler getSystemManager() {
        return systemManager;
    }

    @Override
    public UpgradesHandler getUpgradesManager() {
        return upgradesHandler;
    }

    public SettingsHandler getSettings() {
        return settingsHandler;
    }

    public void setSettings(SettingsHandler settingsHandler) {
        this.settingsHandler = settingsHandler;
    }

}
