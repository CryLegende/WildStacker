package com.bgsoftware.wildstacker.listeners;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.api.events.BarrelStackEvent;
import com.bgsoftware.wildstacker.api.events.SpawnerStackEvent;
import com.bgsoftware.wildstacker.utils.threads.Executor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockPlaceEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@SuppressWarnings("unused")
public final class NoClaimConflictListener implements Listener {

    private final WildStackerPlugin plugin;
    // Blocks are placed on several region threads at once. Each entry lives for two ticks: the time the placed
    // block takes to join the stack next to it.
    private final Map<Location, UUID> placers = new ConcurrentHashMap<>();

    public NoClaimConflictListener(WildStackerPlugin plugin) {
        this.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onBlockPlace(BlockPlaceEvent e) {
        boolean stackable = e.getBlockPlaced().getType() == Material.SPAWNER ?
                plugin.getSettings().spawnersStackingEnabled :
                plugin.getSettings().barrelsStackingEnabled &&
                        plugin.getSystemManager().isBarrelBlock(e.getItemInHand().getType(), e.getPlayer().getWorld());

        if (!stackable)
            return;

        Location location = e.getBlockPlaced().getLocation();
        UUID placer = e.getPlayer().getUniqueId();
        placers.put(location, placer);
        Executor.sync(() -> placers.remove(location, placer), 2L);
    }

    @EventHandler
    public void onSpawnerStack(SpawnerStackEvent e) {
        if (isClaimedByOther(e.getTarget().getLocation(), e.getSpawner().getLocation()))
            e.setCancelled(true);
    }

    @EventHandler
    public void onBarrelStack(BarrelStackEvent e) {
        if (isClaimedByOther(e.getTarget().getLocation(), e.getBarrel().getLocation()))
            e.setCancelled(true);
    }

    private boolean isClaimedByOther(Location placedBlock, Location stack) {
        UUID placerUUID = placers.get(placedBlock);
        Player placer = placerUUID == null ? null : Bukkit.getPlayer(placerUUID);
        return placer != null && !plugin.getProviders().hasClaimAccess(placer, stack);
    }

}
