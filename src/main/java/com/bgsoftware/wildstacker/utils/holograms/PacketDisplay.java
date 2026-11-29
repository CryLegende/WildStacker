package com.bgsoftware.wildstacker.utils.holograms;

import org.bukkit.entity.Player;

/**
 * A display that only exists on the clients: it is sent with packets and the server keeps no entity for it,
 * so nothing is ticked, tracked or saved with the chunk.
 */
public interface PacketDisplay {

    /**
     * Send the display to a player. Sending it again replaces it on the client.
     */
    void show(Player player);

    /**
     * Remove the display from a player's client. Harmless if the player never got it.
     */
    void hide(Player player);

    /**
     * Send the display to every player that currently has its chunk.
     */
    void showToViewers();

    /**
     * Remove the display from every player that currently has its chunk.
     */
    void hideFromViewers();

}
