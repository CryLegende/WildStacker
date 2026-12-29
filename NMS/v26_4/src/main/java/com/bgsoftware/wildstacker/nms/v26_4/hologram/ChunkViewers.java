package com.bgsoftware.wildstacker.nms.v26_4.hologram;

import net.minecraft.network.protocol.Packet;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;

/**
 * Players that have a chunk on their client, and packet sending for client-side displays.
 */
final class ChunkViewers {

    private ChunkViewers() {
    }

    static Collection<Player> of(World world, int chunkX, int chunkZ) {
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

    static void send(Player player, Packet<?> packet) {
        sendQuietly(player, packet);
        WallCurtain.sent(player, packet);
    }

    /** Without telling the walls. */
    static void sendQuietly(Player player, Packet<?> packet) {
        ServerGamePacketListenerImpl connection = ((CraftPlayer) player).getHandle().connection;
        if (connection != null)
            connection.send(packet);
    }

    static void send(World world, int chunkX, int chunkZ, Packet<?> packet) {
        for (Player player : of(world, chunkX, chunkZ))
            send(player, packet);
    }

}
