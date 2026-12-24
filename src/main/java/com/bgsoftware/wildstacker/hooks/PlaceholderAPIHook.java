package com.bgsoftware.wildstacker.hooks;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.listeners.BarrelsListener;
import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;

/**
 * %wildstacker_barrels_toggle%: "on" when the player stacks their blocks, "off" otherwise.
 * Only load this class when PlaceholderAPI is enabled.
 */
public final class PlaceholderAPIHook extends PlaceholderExpansion {

    private final WildStackerPlugin plugin;
    private final BarrelsListener barrelsListener;

    private PlaceholderAPIHook(WildStackerPlugin plugin, BarrelsListener barrelsListener) {
        this.plugin = plugin;
        this.barrelsListener = barrelsListener;
    }

    public static void register(WildStackerPlugin plugin, BarrelsListener barrelsListener) {
        new PlaceholderAPIHook(plugin, barrelsListener).register();
    }

    @Override
    public String getIdentifier() {
        return "wildstacker";
    }

    @Override
    public String getAuthor() {
        return "Ome_R";
    }

    @Override
    public String getVersion() {
        return plugin.getDescription().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, String params) {
        if (!params.equals("barrels_toggle"))
            return null;

        return player == null ? "" : barrelsListener.isStackingBlocks(player.getUniqueId()) ? "on" : "off";
    }

}
