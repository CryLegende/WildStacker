package com.bgsoftware.wildstacker.listeners;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginEnableEvent;

/**
 * Plugins which are enabled while the server runs.
 */
@SuppressWarnings("unused")
public final class ProvidersListener implements Listener {

    private final WildStackerPlugin plugin;

    public ProvidersListener(WildStackerPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPluginEnable(PluginEnableEvent e) {
        if (e.getPlugin().getName().equals("SuperiorSkyblock2"))
            plugin.getProviders().loadSuperiorSkyblock();
    }

}
