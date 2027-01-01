package com.bgsoftware.wildstacker.barrelmenu;

import com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI;
import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.key.Key;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.Player;

import java.math.BigDecimal;

/**
 * What the menu asks SuperiorSkyblock2. Only loaded when it is there.
 */
final class Islands {

    private Islands() {
    }

    /** A member of the island of the barrel, or the staff in /is admin bypass. */
    static boolean canUse(Player player, Location barrel) {
        SuperiorPlayer superiorPlayer = SuperiorSkyblockAPI.getPlayer(player);
        if (superiorPlayer == null)
            return false;
        if (superiorPlayer.hasBypassModeEnabled())
            return true;
        Island island = SuperiorSkyblockAPI.getIslandAt(barrel);
        return island != null && island.isMember(superiorPlayer);
    }

    /**
     * Island levels these blocks stand for. SuperiorSkyblock2 already counts them one by one in the level of the
     * island. Zero outside of an island, where nothing counts.
     */
    static BigDecimal levels(Location barrel, Material material, int amount) {
        if (SuperiorSkyblockAPI.getIslandAt(barrel) == null)
            return BigDecimal.ZERO;
        return SuperiorSkyblockAPI.getBlockValues().getBlockLevel(Key.of(material)).multiply(BigDecimal.valueOf(amount));
    }

}
