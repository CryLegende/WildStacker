package com.bgsoftware.wildstacker.hooks;

import com.sk89q.worldedit.bukkit.BukkitAdapter;
import com.sk89q.worldedit.util.Location;
import com.sk89q.worldguard.LocalPlayer;
import com.sk89q.worldguard.WorldGuard;
import com.sk89q.worldguard.bukkit.WorldGuardPlugin;
import com.sk89q.worldguard.internal.platform.WorldGuardPlatform;
import com.sk89q.worldguard.protection.regions.ProtectedRegion;
import com.sk89q.worldguard.protection.regions.RegionQuery;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.List;

/**
 * Only load this class when WorldGuard is enabled.
 */
public final class WorldGuardHook {

    private WorldGuardHook() {
    }

    public static boolean canBuild(Player player, org.bukkit.Location bukkitLocation) {
        WorldGuardPlatform platform = WorldGuard.getInstance().getPlatform();
        LocalPlayer localPlayer = WorldGuardPlugin.inst().wrapPlayer(player);

        if (platform.getSessionManager().hasBypass(localPlayer, BukkitAdapter.adapt(bukkitLocation.getWorld())))
            return true;

        Location location = new Location(localPlayer.getExtent(),
                bukkitLocation.getX(), bukkitLocation.getY(), bukkitLocation.getZ());
        return platform.getRegionContainer().createQuery().testBuild(location, localPlayer);
    }

    public static List<String> getRegionNames(org.bukkit.Location bukkitLocation) {
        RegionQuery regionQuery = WorldGuard.getInstance().getPlatform().getRegionContainer().createQuery();
        List<String> regionNames = new ArrayList<>();
        for (ProtectedRegion region : regionQuery.getApplicableRegions(BukkitAdapter.adapt(bukkitLocation)).getRegions())
            regionNames.add(region.getId());
        return regionNames;
    }

}
