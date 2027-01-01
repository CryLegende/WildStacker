package com.bgsoftware.wildstacker.barrelmenu;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.api.objects.StackedBarrel;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;

public final class BarrelMenuListener implements Listener {

    private final WildStackerPlugin plugin;
    private final BarrelMenuManager manager;

    public BarrelMenuListener(WildStackerPlugin plugin, BarrelMenuManager manager) {
        this.plugin = plugin;
        this.manager = manager;
    }

    // After SuperiorSkyblock2, which cancels the click of players who cannot break on the island
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onLeftClick(PlayerInteractEvent e) {
        if (e.getAction() != Action.LEFT_CLICK_BLOCK)
            return;

        Block block = e.getClickedBlock();
        // isStackedBarrel first: getStackedBarrel would make a barrel of any block
        if (!plugin.getSystemManager().isStackedBarrel(block) || !Bukkit.getPluginManager().isPluginEnabled("SuperiorSkyblock2"))
            return;

        StackedBarrel barrel = plugin.getSystemManager().getStackedBarrel(block);
        int stock = barrel.getStackAmount();
        if (stock <= 1)
            return;

        Player player = e.getPlayer();
        String permission = manager.settings().requiredPermission();
        if (!permission.isEmpty() && !player.hasPermission(permission)) {
            e.setCancelled(true);
            manager.messages().send(player, "block-destroy-permission", "%permission%", permission);
            manager.debug(player.getName() + " n'a pas la permission " + permission + ".");
            return;
        }

        if (!Islands.canUse(player, block.getLocation())) {
            manager.messages().send(player, "no-island");
            manager.debug(player.getName() + " n'est pas membre de l'île du tonneau " + BarrelWithdrawMenu.position(block) + ".");
            return;
        }

        e.setCancelled(true);
        player.openInventory(new BarrelWithdrawMenu(manager, player, block, barrel.getType(), stock).getInventory());
        manager.debug("Menu ouvert pour " + player.getName() + " (" + barrel.getType().name() + " x" + stock + ", " +
                BarrelWithdrawMenu.position(block) + ").");
    }

}
