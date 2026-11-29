package com.bgsoftware.wildstacker.hooks;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.api.objects.StackedBarrel;
import com.bgsoftware.wildstacker.objects.WStackedBarrel;
import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import io.papermc.paper.event.packet.PlayerChunkUnloadEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.EntitiesUnloadEvent;

import static com.bgsoftware.wildstacker.handlers.SystemHandler.ENTITIES_STAGE;

public class PaperChunksHook implements Listener {

    public static void register(WildStackerPlugin plugin) {
        plugin.getServer().getPluginManager().registerEvents(new PaperChunksHook(plugin), plugin);
    }

    private final WildStackerPlugin plugin;

    public PaperChunksHook(WildStackerPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntitiesLoad(EntitiesLoadEvent e) {
        plugin.getSystemManager().handleChunkLoad(e.getChunk(), ENTITIES_STAGE, e.getEntities());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onEntitiesUnload(EntitiesUnloadEvent e) {
        plugin.getSystemManager().handleChunkUnload(e.getChunk(), ENTITIES_STAGE, e.getEntities());
    }

    // Client-side barrel blocks follow the chunks the client has: sent with the chunk, removed when the client drops it.

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerChunkLoad(PlayerChunkLoadEvent e) {
        if (!plugin.getSettings().barrelsStackingEnabled)
            return;

        for (StackedBarrel stackedBarrel : plugin.getSystemManager().getStackedBarrels(e.getWorld(), e.getChunk().getX(), e.getChunk().getZ()))
            ((WStackedBarrel) stackedBarrel).showDisplayBlock(e.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerChunkUnload(PlayerChunkUnloadEvent e) {
        if (!plugin.getSettings().barrelsStackingEnabled)
            return;

        for (StackedBarrel stackedBarrel : plugin.getSystemManager().getStackedBarrels(e.getWorld(), e.getChunk().getX(), e.getChunk().getZ()))
            ((WStackedBarrel) stackedBarrel).hideDisplayBlock(e.getPlayer());
    }

}
