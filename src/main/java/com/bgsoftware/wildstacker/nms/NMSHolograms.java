package com.bgsoftware.wildstacker.nms;

import com.bgsoftware.wildstacker.nms.hologram.EntityHologram;
import com.bgsoftware.wildstacker.utils.holograms.Hologram;
import com.google.common.base.Preconditions;
import net.minecraft.server.level.ServerLevel;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftWorld;

public final class NMSHolograms {

    public Hologram createHologram(Location location) {
        Preconditions.checkNotNull(location.getWorld(), "cannot spawn holograms in null world.");
        ServerLevel serverLevel = ((CraftWorld) location.getWorld()).getHandle();
        EntityHologram entityHologram = new EntityHologram(serverLevel, location.getX(), location.getY(), location.getZ());
        serverLevel.addFreshEntity(entityHologram);
        return entityHologram;
    }

}
