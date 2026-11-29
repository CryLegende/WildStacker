package com.bgsoftware.wildstacker.nms.v26_3.hologram;

import com.bgsoftware.wildstacker.utils.holograms.PacketDisplay;
import com.mojang.math.Transformation;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * The block inside a barrel's cauldron, drawn by an item display that only the clients know about.
 * The server never adds the entity to its world: nothing to tick, track or save, and nothing left
 * behind when the barrel goes away.
 */
public final class PacketItemDisplay implements PacketDisplay {

    /*
     * Same picture as the small invisible armor stand wearing the block that barrels used before.
     * The client draws that helmet with the HEAD item transform, 0.75 (small head) x 0.625 (helmet)
     * = 0.46875 blocks wide, centred 0.891625 above the stand's feet, turned half a turn around Y
     * (stand body + helmet layer). An item display adds that half turn itself.
     */
    private static final float SCALE = 0.46875F;
    private static final float CENTER_Y = 0.891625F;
    // Box the client uses to skip it when off screen: from the cauldron floor to above the block.
    private static final float CULLING_WIDTH = 0.5F;
    private static final float CULLING_HEIGHT = 1.15F;

    private final org.bukkit.World world;
    private final int chunkX;
    private final int chunkZ;
    private final Packet<ClientGamePacketListener> spawnPacket;
    private final Packet<ClientGamePacketListener> removePacket;

    public PacketItemDisplay(Location blockLocation, ItemStack barrelItem, int viewDistance) {
        ServerLevel serverLevel = ((CraftWorld) blockLocation.getWorld()).getHandle();

        // Never added to the world: only used to build the data the client needs, with the server's own codecs.
        Display.ItemDisplay display = new Display.ItemDisplay(EntityTypes.ITEM_DISPLAY, serverLevel);
        net.minecraft.world.item.ItemStack item = CraftItemStack.asNMSCopy(barrelItem);
        item.setCount(1);
        display.setItemStack(item);
        display.setItemTransform(ItemDisplayContext.HEAD);
        display.setTransformation(new Transformation(new Vector3f(0F, CENTER_Y, 0F), new Quaternionf(),
                new Vector3f(SCALE, SCALE, SCALE), new Quaternionf()));
        display.setViewRange(Math.max(1, viewDistance) / 64F);
        display.setWidth(CULLING_WIDTH);
        display.setHeight(CULLING_HEIGHT);

        this.world = blockLocation.getWorld();
        this.chunkX = blockLocation.getBlockX() >> 4;
        this.chunkZ = blockLocation.getBlockZ() >> 4;
        int entityId = display.getId();

        double x = blockLocation.getBlockX() + 0.5D;
        double y = blockLocation.getBlockY();
        double z = blockLocation.getBlockZ() + 0.5D;

        ClientboundAddEntityPacket addPacket = new ClientboundAddEntityPacket(entityId, display.getUUID(),
                x, y, z, 0F, 0F, EntityTypes.ITEM_DISPLAY, 0, Vec3.ZERO, 0D);
        ClientboundSetEntityDataPacket dataPacket = new ClientboundSetEntityDataPacket(entityId,
                display.getEntityData().getNonDefaultValues());

        // One bundle: the client applies the spawn and its data in the same tick, no frame without the block.
        this.spawnPacket = new ClientboundBundlePacket(List.of(addPacket, dataPacket));
        this.removePacket = new ClientboundRemoveEntitiesPacket(entityId);
    }

    @Override
    public void show(Player player) {
        send(player, spawnPacket);
    }

    @Override
    public void hide(Player player) {
        send(player, removePacket);
    }

    @Override
    public void showToViewers() {
        for (Player player : getViewers())
            send(player, spawnPacket);
    }

    @Override
    public void hideFromViewers() {
        for (Player player : getViewers())
            send(player, removePacket);
    }

    private Collection<Player> getViewers() {
        try {
            return world.getPlayersSeeingChunk(chunkX, chunkZ);
        } catch (RuntimeException error) {
            // The chunk's player list changed on another thread while being read: players close enough instead.
            // One that does not have the chunk yet gets the display again with it (same id, so it replaces it).
            List<Player> players = new ArrayList<>();
            int range = Bukkit.getViewDistance() + 1;
            for (Player player : new ArrayList<>(world.getPlayers())) {
                Location location = player.getLocation();
                if (Math.abs((location.getBlockX() >> 4) - chunkX) <= range &&
                        Math.abs((location.getBlockZ() >> 4) - chunkZ) <= range)
                    players.add(player);
            }
            return players;
        }
    }

    private static void send(Player player, Packet<?> packet) {
        ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
        ServerGamePacketListenerImpl connection = serverPlayer.connection;
        if (connection != null)
            connection.send(packet);
    }

}
