package com.bgsoftware.wildstacker.listeners;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.api.objects.StackedBarrel;
import com.bgsoftware.wildstacker.objects.WStackedBarrel;
import com.bgsoftware.wildstacker.utils.holograms.Hologram;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 26.3 servers: shows barrels.aim-name above the barrel a player aims at, to that player only.
 * The always shown hologram stays as short as the cauldron is wide, so side by side barrels never overlap,
 * and the long text only exists for the one barrel being looked at.
 */
public final class BarrelAimListener implements Listener {

    // Aim checked at most this often per player, while moving or turning.
    private static final long CHECK_INTERVAL_NANOS = 100_000_000L;
    // The aim line starts just above the always shown line, if any (one line of 9 px x 0.025 + a gap).
    private static final double LINE_ABOVE = 9 * 0.025D + 0.05D;

    private static final Map<UUID, Aim> aims = new ConcurrentHashMap<>();
    private static WildStackerPlugin plugin;

    public BarrelAimListener(WildStackerPlugin plugin) {
        BarrelAimListener.plugin = plugin;
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent e) {
        Player player = e.getPlayer();
        Aim aim = aims.computeIfAbsent(player.getUniqueId(), uuid -> new Aim());

        long now = System.nanoTime();
        if (now < aim.nextCheck)
            return;
        aim.nextCheck = now + CHECK_INTERVAL_NANOS;

        WStackedBarrel target = null;
        if (plugin.getSettings().barrelsStackingEnabled && !plugin.getSettings().barrelsAimName.isEmpty()) {
            int distance = plugin.getSettings().barrelsAimDistance;
            // Where the player goes: during the event the player still has the old position and rotation.
            Location location = e.getTo();
            // Most players have no barrel around: a lookup in the barrels of the nearby chunks, no ray.
            if (location != null && location.getWorld() == player.getWorld() &&
                    !plugin.getDataHandler().stackedBarrelStore.collectInRange(location, distance + 1).isEmpty()) {
                Block block = plugin.getNMSEntities().getAimedBlock(player, location, distance);
                if (block != null && block.getType() == Material.CAULDRON && plugin.getSystemManager().isStackedBarrel(block)) {
                    StackedBarrel stackedBarrel = WStackedBarrel.of(block);
                    if (stackedBarrel.getStackAmount() > 0)
                        target = (WStackedBarrel) stackedBarrel;
                }
            }
        }

        aim.aimAt(player, target);
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent e) {
        aims.remove(e.getPlayer().getUniqueId());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent e) {
        // The client dropped the old world, label included.
        Aim aim = aims.remove(e.getPlayer().getUniqueId());
        if (aim != null)
            aim.forgetLabel();
    }

    /**
     * The barrel is gone: remove its aim line from the players looking at it.
     */
    public static void forget(WStackedBarrel barrel) {
        if (aims.isEmpty())
            return;
        for (Map.Entry<UUID, Aim> entry : aims.entrySet()) {
            if (entry.getValue().barrel == barrel) {
                Player player = plugin.getServer().getPlayer(entry.getKey());
                if (player != null)
                    entry.getValue().aimAt(player, null);
                else
                    entry.getValue().forgetLabel();
            }
        }
    }

    /**
     * The barrel's amount changed: update its aim line for the players looking at it.
     */
    public static void refresh(WStackedBarrel barrel) {
        if (aims.isEmpty() || plugin.getSettings().barrelsAimName.isEmpty())
            return;
        for (Aim aim : aims.values()) {
            if (aim.barrel == barrel)
                aim.updateText();
        }
    }

    private static final class Aim {

        private volatile long nextCheck = 0;
        // Guarded by this.
        private WStackedBarrel barrel;
        private Hologram label;

        synchronized void aimAt(Player player, WStackedBarrel target) {
            if (target == barrel)
                return;

            if (label != null)
                label.removeHologram();
            label = null;
            barrel = target;

            if (target == null)
                return;

            // Above the always shown hologram if there is one, else in its place.
            double raise = plugin.getSettings().barrelsCustomName.isEmpty() ? 0 : LINE_ABOVE;
            Location location = target.getLocation().add(0.5, 1 + raise, 0.5);
            label = plugin.getNMSEntities().createPlayerHologram(location, plugin.getSettings().hologramStyle, player);
            if (label != null)
                label.setHologramName(plugin.getSettings().barrelsAimNameBuilder.build(target));
        }

        synchronized void updateText() {
            if (label != null && barrel != null)
                label.setHologramName(plugin.getSettings().barrelsAimNameBuilder.build(barrel));
        }

        synchronized void forgetLabel() {
            label = null;
            barrel = null;
        }

    }

}
