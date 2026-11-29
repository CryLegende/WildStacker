package com.bgsoftware.wildstacker.hooks;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.api.objects.StackedBarrel;
import com.bgsoftware.wildstacker.api.objects.StackedSpawner;
import com.bgsoftware.wildstacker.objects.WStackedBarrel;
import com.bgsoftware.wildstacker.objects.WStackedSpawner;
import io.papermc.paper.event.packet.PlayerChunkLoadEvent;
import io.papermc.paper.event.packet.PlayerChunkUnloadEvent;
import org.bukkit.entity.Player;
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

    // Client-side barrel blocks and stack holograms follow the chunks the client has: sent with the chunk,
    // removed when the client drops it.

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerChunkLoad(PlayerChunkLoadEvent e) {
        Player player = e.getPlayer();
        int chunkX = e.getChunk().getX(), chunkZ = e.getChunk().getZ();

        if (plugin.getSettings().barrelsStackingEnabled) {
            for (StackedBarrel stackedBarrel : plugin.getSystemManager().getStackedBarrels(e.getWorld(), chunkX, chunkZ)) {
                ((WStackedBarrel) stackedBarrel).showDisplayBlock(player);
                ((WStackedBarrel) stackedBarrel).showHologram(player);
            }
        }

        if (plugin.getSettings().spawnersStackingEnabled) {
            for (StackedSpawner stackedSpawner : plugin.getSystemManager().getStackedSpawners(e.getWorld(), chunkX, chunkZ))
                ((WStackedSpawner) stackedSpawner).showHologram(player);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPlayerChunkUnload(PlayerChunkUnloadEvent e) {
        Player player = e.getPlayer();
        int chunkX = e.getChunk().getX(), chunkZ = e.getChunk().getZ();

        if (plugin.getSettings().barrelsStackingEnabled) {
            for (StackedBarrel stackedBarrel : plugin.getSystemManager().getStackedBarrels(e.getWorld(), chunkX, chunkZ)) {
                ((WStackedBarrel) stackedBarrel).hideDisplayBlock(player);
                ((WStackedBarrel) stackedBarrel).hideHologram(player);
            }
        }

        if (plugin.getSettings().spawnersStackingEnabled) {
            for (StackedSpawner stackedSpawner : plugin.getSystemManager().getStackedSpawners(e.getWorld(), chunkX, chunkZ))
                ((WStackedSpawner) stackedSpawner).hideHologram(player);
        }
    }

}
