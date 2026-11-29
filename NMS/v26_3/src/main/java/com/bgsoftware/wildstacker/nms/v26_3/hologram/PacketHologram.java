package com.bgsoftware.wildstacker.nms.v26_3.hologram;

import com.bgsoftware.wildstacker.utils.holograms.Hologram;
import com.bgsoftware.wildstacker.utils.holograms.HologramStyle;
import com.bgsoftware.wildstacker.utils.holograms.PacketDisplay;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.Vec3;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.util.CraftChatMessage;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/**
 * A stack hologram drawn by a text display that only the clients know about: nothing to tick, track or save
 * on the server. It is sent once it has a text, with the chunk to players that receive it, and only the text
 * is sent again when the stack changes.
 */
public final class PacketHologram implements Hologram, PacketDisplay {

    // The armor stand holograms drew their name tag from 0.5 above their feet downwards, one line of
    // 9 px x 0.025. A text display draws upwards from its position: start where that text ended.
    private static final double TEXT_BOTTOM = 0.5D - 9 * 0.025D;
    // Culling box: the client skips the text when this box is off screen. Width from the text length.
    private static final float BLOCKS_PER_CHARACTER = 0.2F;
    private static final float CULLING_HEIGHT = 0.3F;

    private final World world;
    private final int chunkX;
    private final int chunkZ;
    private final int entityId;
    private final Display.TextDisplay display;
    private final ClientboundAddEntityPacket addPacket;
    private final Packet<ClientGamePacketListener> removePacket;

    // Guarded by this.
    private Packet<ClientGamePacketListener> spawnPacket;
    private boolean shown = false;
    private boolean removed = false;

    public PacketHologram(Location location, HologramStyle style) {
        ServerLevel serverLevel = ((CraftWorld) location.getWorld()).getHandle();

        // Never added to the world: only used to build the data the client needs, with the server's own codecs.
        this.display = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, serverLevel);
        display.setBillboardConstraints(billboard(style.getBillboard()));
        display.getEntityData().set(Display.TextDisplay.DATA_BACKGROUND_COLOR_ID, style.getBackground());
        byte flags = 0;
        if (style.hasShadow())
            flags |= Display.TextDisplay.FLAG_SHADOW;
        if (style.isSeeThrough())
            flags |= Display.TextDisplay.FLAG_SEE_THROUGH;
        display.setFlags(flags);
        display.setViewRange(style.getViewDistance() / 64F);
        display.setHeight(CULLING_HEIGHT);

        this.world = location.getWorld();
        this.chunkX = location.getBlockX() >> 4;
        this.chunkZ = location.getBlockZ() >> 4;
        this.entityId = display.getId();

        this.addPacket = new ClientboundAddEntityPacket(entityId, display.getUUID(), location.getX(),
                location.getY() + TEXT_BOTTOM, location.getZ(), 0F, 0F, EntityTypes.TEXT_DISPLAY, 0, Vec3.ZERO, 0D);
        this.removePacket = new ClientboundRemoveEntitiesPacket(entityId);
    }

    @Override
    public synchronized void setHologramName(String name) {
        Component text = CraftChatMessage.fromStringOrNull(name);
        display.setText(text == null ? Component.empty() : text);
        String plain = name == null ? "" : ChatColor.stripColor(name);
        display.setWidth(Math.max(1, plain.length()) * BLOCKS_PER_CHARACTER);

        SynchedEntityData entityData = display.getEntityData();
        List<SynchedEntityData.DataValue<?>> changed = entityData.packDirty();
        this.spawnPacket = new ClientboundBundlePacket(List.of(addPacket,
                new ClientboundSetEntityDataPacket(entityId, entityData.getNonDefaultValues())));

        if (removed)
            return;

        if (!shown) {
            shown = true;
            ChunkViewers.send(world, chunkX, chunkZ, spawnPacket);
        } else if (changed != null && !changed.isEmpty()) {
            ChunkViewers.send(world, chunkX, chunkZ, new ClientboundSetEntityDataPacket(entityId, changed));
        }
    }

    @Override
    public synchronized void removeHologram() {
        if (removed)
            return;
        removed = true;
        if (shown)
            ChunkViewers.send(world, chunkX, chunkZ, removePacket);
    }

    @Override
    public synchronized void show(Player player) {
        if (shown && !removed)
            ChunkViewers.send(player, spawnPacket);
    }

    @Override
    public synchronized void hide(Player player) {
        if (shown && !removed)
            ChunkViewers.send(player, removePacket);
    }

    @Override
    public synchronized void showToViewers() {
        if (shown && !removed)
            ChunkViewers.send(world, chunkX, chunkZ, spawnPacket);
    }

    @Override
    public synchronized void hideFromViewers() {
        if (shown && !removed)
            ChunkViewers.send(world, chunkX, chunkZ, removePacket);
    }

    private static Display.BillboardConstraints billboard(String name) {
        try {
            return Display.BillboardConstraints.valueOf(name.toUpperCase(Locale.ENGLISH));
        } catch (IllegalArgumentException | NullPointerException error) {
            return Display.BillboardConstraints.VERTICAL;
        }
    }

}
