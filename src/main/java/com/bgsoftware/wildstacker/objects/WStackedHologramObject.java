package com.bgsoftware.wildstacker.objects;

import com.bgsoftware.wildstacker.utils.holograms.Hologram;
import com.bgsoftware.wildstacker.utils.holograms.PacketDisplay;
import org.bukkit.Location;
import org.bukkit.entity.Player;

public abstract class WStackedHologramObject<T> extends WStackedObject<T> {

    // Read by the chunk send listeners on other threads.
    protected volatile Hologram hologram;

    protected WStackedHologramObject(T object, int stackAmount) {
        super(object, stackAmount);
    }

    public void removeHologram() {
        Hologram hologram = this.hologram;
        if (hologram != null) {
            this.hologram = null;
            hologram.removeHologram();
        }
    }

    public void setHologramName(String name, boolean createIfNull) {
        Hologram hologram = this.hologram;
        if (hologram == null) {
            if (!createIfNull)
                return;
            hologram = this.hologram = newHologram();
        }

        hologram.setHologramName(name);
    }

    public Hologram createHologram() {
        hologram = newHologram();
        return hologram;
    }

    /**
     * Send the hologram to a player that just received this object's chunk (client-side holograms only).
     */
    public void showHologram(Player player) {
        Hologram hologram = this.hologram;
        if (hologram instanceof PacketDisplay)
            ((PacketDisplay) hologram).show(player);
    }

    /**
     * Remove the hologram from a player whose client dropped this object's chunk (client-side holograms only).
     */
    public void hideHologram(Player player) {
        Hologram hologram = this.hologram;
        if (hologram instanceof PacketDisplay)
            ((PacketDisplay) hologram).hide(player);
    }

    /**
     * Widest the client-side hologram may be, in blocks (0 = any width).
     */
    protected float getHologramMaxWidth() {
        return 0F;
    }

    private Hologram newHologram() {
        Location location = getLocation().add(0.5, 1, 0.5);
        Hologram packetHologram = plugin.getNMSEntities().createPacketHologram(location, plugin.getSettings().hologramStyle,
                getHologramMaxWidth());
        return packetHologram != null ? packetHologram : plugin.getNMSHolograms().createHologram(location);
    }

}
