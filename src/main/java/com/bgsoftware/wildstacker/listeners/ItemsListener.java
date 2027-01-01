package com.bgsoftware.wildstacker.listeners;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.api.enums.EntityFlag;
import com.bgsoftware.wildstacker.api.objects.StackedItem;
import com.bgsoftware.wildstacker.objects.WStackedEntity;
import com.bgsoftware.wildstacker.objects.WStackedItem;
import com.bgsoftware.wildstacker.utils.entity.EntityStorage;
import com.bgsoftware.wildstacker.utils.entity.EntityUtils;
import com.bgsoftware.wildstacker.utils.items.ItemUtils;
import com.bgsoftware.wildstacker.utils.legacy.Materials;
import com.bgsoftware.wildstacker.utils.threads.Executor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Hopper;
import org.bukkit.entity.Armadillo;
import org.bukkit.entity.Chicken;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Turtle;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.ItemDespawnEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

@SuppressWarnings("unused")
public final class ItemsListener implements Listener {

    private final WildStackerPlugin plugin;

    public ItemsListener(WildStackerPlugin plugin) {
        this.plugin = plugin;

        plugin.getServer().getPluginManager().registerEvents(new MergeListener(plugin), plugin);
        plugin.getServer().getPluginManager().registerEvents(new BlockDropItemListener(plugin), plugin);
    }

    // The items a whole stack drops by itself: the server only counts the one mob it sees.
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onMobItemDrop(ItemSpawnEvent e) {
        Item item = e.getEntity();
        ItemStack itemStack = item.getItemStack();

        switch (itemStack.getType()) {
            case ARMADILLO_SCUTE:
                if (plugin.getSettings().multiplyArmadilloScutes)
                    multiplyDrop(item, itemStack, entity -> entity instanceof Armadillo);
                break;
            case TURTLE_SCUTE:
                if (plugin.getSettings().multiplyTurtleScutes)
                    multiplyDrop(item, itemStack, entity -> entity instanceof Turtle);
                break;
            default:
                if (plugin.getSettings().multiplyChickenEggs && Materials.isChickenEgg(itemStack))
                    multiplyDrop(item, itemStack, entity -> entity instanceof Chicken chicken &&
                            plugin.getNMSEntities().getEggLayTime(chicken) <= 0);
                break;
        }
    }

    private void multiplyDrop(Item item, ItemStack itemStack, Predicate<Entity> dropper) {
        List<Entity> droppers = plugin.getNMSWorld().getNearbyEntities(item.getLocation(), 2, dropper);

        if (droppers.isEmpty() || !EntityUtils.isStackable(droppers.get(0)))
            return;

        int stackAmount = WStackedEntity.of(droppers.get(0)).getStackAmount();

        if (stackAmount > 1) {
            itemStack.setAmount(itemStack.getAmount() * stackAmount);
            item.setItemStack(itemStack);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent e) {
        if (!plugin.getSettings().itemsStackingEnabled || e.getEntity().getType() != EntityType.ITEM)
            return;

        StackedItem stackedItem = WStackedItem.ofBypass(e.getEntity());

        if (!stackedItem.isCached())
            return;

        ((WStackedItem) stackedItem).readSpawnedAmount();

        int limit = stackedItem.getStackLimit();

        if (stackedItem.getStackAmount() > limit) {
            ItemStack cloned = stackedItem.getItemStack().clone();
            cloned.setAmount(cloned.getAmount() - limit);
            stackedItem.setStackAmount(limit, true);
            StackedItem spawnedItem = plugin.getSystemManager().spawnItemWithAmount(e.getEntity().getLocation(), cloned);
            spawnedItem.getItem().setPickupDelay(40);
        }

        stackedItem.runStackAsync(optionalItem -> {
            if (optionalItem.isPresent())
                return;

            Executor.sync(() -> {
                if (EntityStorage.hasMetadata(e.getEntity(), EntityFlag.DROPPED_BY_PLAYER))
                    EntityStorage.removeMetadata(e.getEntity(), EntityFlag.DROPPED_BY_PLAYER);
                else if (isChunkLimit(e.getLocation()))
                    stackedItem.remove();
            });
        });
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlayerItemDrop(PlayerDropItemEvent e) {
        EntityStorage.setMetadata(e.getItemDrop(), EntityFlag.DROPPED_BY_PLAYER, true);
    }

    //This method will be fired even if stacking-drops is disabled.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemDespawn(ItemDespawnEvent e) {
        if (ItemUtils.isStackable(e.getEntity()))
            WStackedItem.of(e.getEntity()).remove();
    }

    //This method will be fired even if stacking-drops is disabled.
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onInventoryPickup(InventoryPickupItemEvent e) {
        if (!ItemUtils.isStackable(e.getItem()))
            return;

        // We don't want removed items to be picked up.
        if (EntityStorage.hasMetadata(e.getItem(), EntityFlag.REMOVED_ENTITY)) {
            e.getItem().remove(); // Remove it again, synchronized.
            e.setCancelled(true);
            return;
        }

        StackedItem stackedItem = WStackedItem.of(e.getItem());

        if (stackedItem.getStackAmount() > 1) {
            e.setCancelled(true);
            stackedItem.giveItemStack(e.getInventory());
            InventoryHolder inventoryHolder = e.getInventory().getHolder(false);
            if (inventoryHolder instanceof Hopper)
                ((Hopper) inventoryHolder).getBlock().getState().update();
        }
    }

    private boolean isChunkLimit(Location location) {
        int chunkLimit = plugin.getSettings().itemsChunkLimit;

        if (chunkLimit <= 0)
            return false;

        World world = location.getWorld();

        // Never load a chunk synchronously only to count the items inside it.
        if (world == null || !world.isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4))
            return false;

        return (int) Arrays.stream(location.getChunk().getEntities()).filter(entity -> entity instanceof Item).count() > chunkLimit;
    }

    private static class MergeListener implements Listener {

        private final WildStackerPlugin plugin;

        private MergeListener(WildStackerPlugin plugin) {
            this.plugin = plugin;
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onItemMerge(ItemMergeEvent e) {
            if (!plugin.getSettings().itemsStackingEnabled || !ItemUtils.isStackable(e.getEntity()) ||
                    !ItemUtils.isStackable(e.getTarget()))
                return;

            StackedItem stackedItem = WStackedItem.ofBypass(e.getEntity());

            if (!stackedItem.isCached())
                return;

            //We are overriding the merge system
            e.setCancelled(true);

            Executor.sync(() -> {
                if (e.getEntity().isValid() && e.getTarget().isValid()) {
                    StackedItem targetItem = WStackedItem.ofBypass(e.getTarget());
                    stackedItem.runStackAsync(targetItem, null);
                }
            }, 5L);
        }

    }

    private static class BlockDropItemListener implements Listener {

        private final WildStackerPlugin plugin;

        private BlockDropItemListener(WildStackerPlugin plugin) {
            this.plugin = plugin;
        }

        @EventHandler
        public void onBlockDropItem(BlockDropItemEvent e) {
            if (!plugin.getSettings().itemsStackingEnabled)
                return;

            Map<ItemStack, Item> itemsMap = new HashMap<>();
            List<Item> itemsToRemove = new ArrayList<>();

            for (Item item : e.getItems()) {
                ItemStack clone = item.getItemStack().clone();
                clone.setAmount(1);

                StackedItem stackedItem = WStackedItem.ofBypass(item);

                if (stackedItem.isCached()) {
                    Item currentItem = itemsMap.get(clone);

                    if (currentItem == null) {
                        itemsMap.put(clone, item);
                    } else {
                        itemsToRemove.add(item);
                        currentItem.getItemStack().setAmount(currentItem.getItemStack().getAmount() + item.getItemStack().getAmount());
                    }

                    plugin.getSystemManager().removeStackObject(stackedItem);
                }
            }

            e.getItems().removeAll(itemsToRemove);
        }

    }

}
