package com.bgsoftware.wildstacker.handlers;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.hooks.FastAsyncWorldEditHook;
import com.bgsoftware.wildstacker.hooks.SpawnersProvider;
import com.bgsoftware.wildstacker.hooks.SuperiorSkyblockHook;
import com.bgsoftware.wildstacker.hooks.VaultHook;
import com.bgsoftware.wildstacker.hooks.WorldGuardHook;
import com.bgsoftware.wildstacker.listeners.ProvidersListener;
import com.bgsoftware.wildstacker.utils.threads.Executor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Player;

import java.util.Collections;
import java.util.List;

/**
 * Links with the other plugins. Each one lives in its own class of the hooks package,
 * which is only loaded when its plugin is there.
 */
public final class ProvidersHandler {

    private final WildStackerPlugin plugin;
    private final SpawnersProvider spawnersProvider = new SpawnersProvider();

    private volatile boolean vault = false;
    private volatile boolean worldGuard = false;

    public ProvidersHandler(WildStackerPlugin plugin) {
        this.plugin = plugin;
        // All the plugins are enabled in the first tick.
        Executor.sync(this::loadProviders, 0L);
    }

    private void loadProviders() {
        WildStackerPlugin.log("Loading providers started...");
        long startTime = System.currentTimeMillis();

        vault = isPluginEnabled("Vault");
        if (vault && VaultHook.hasEconomy())
            WildStackerPlugin.log("Using Vault as an economy provider.");

        worldGuard = isPluginEnabled("WorldGuard");

        if (isPluginEnabled("FastAsyncWorldEdit") && plugin.getSettings().itemsStackingEnabled)
            FastAsyncWorldEditHook.disableItemsLimiter();

        if (isPluginEnabled("SuperiorSkyblock2"))
            loadSuperiorSkyblock();

        Bukkit.getPluginManager().registerEvents(new ProvidersListener(plugin), plugin);

        WildStackerPlugin.log("Loading providers done (Took " + (System.currentTimeMillis() - startTime) + "ms)");
    }

    public void loadSuperiorSkyblock() {
        SuperiorSkyblockHook.register(plugin);
    }

    public SpawnersProvider getSpawnersProvider() {
        return spawnersProvider;
    }

    public double getMoneyInBank(Player player) {
        return vault ? VaultHook.getMoneyInBank(player) : 0D;
    }

    public void withdrawMoney(Player player, double amount) {
        if (vault)
            VaultHook.withdrawMoney(player, amount);
    }

    public boolean hasClaimAccess(Player player, Location location) {
        return !worldGuard || WorldGuardHook.canBuild(player, location);
    }

    public List<String> getRegionNames(Location location) {
        return worldGuard ? WorldGuardHook.getRegionNames(location) : Collections.emptyList();
    }

    private static boolean isPluginEnabled(String pluginName) {
        return Bukkit.getPluginManager().isPluginEnabled(pluginName);
    }

}
