package com.bgsoftware.wildstacker.utils.events;

import com.bgsoftware.wildstacker.api.events.BarrelDropEvent;
import com.bgsoftware.wildstacker.api.events.BarrelPlaceEvent;
import com.bgsoftware.wildstacker.api.events.BarrelPlaceInventoryEvent;
import com.bgsoftware.wildstacker.api.events.BarrelStackEvent;
import com.bgsoftware.wildstacker.api.events.BarrelUnstackEvent;
import com.bgsoftware.wildstacker.api.events.DuplicateSpawnEvent;
import com.bgsoftware.wildstacker.api.events.EntityStackEvent;
import com.bgsoftware.wildstacker.api.events.EntityUnstackEvent;
import com.bgsoftware.wildstacker.api.events.ItemStackEvent;
import com.bgsoftware.wildstacker.api.events.SpawnerDropEvent;
import com.bgsoftware.wildstacker.api.events.SpawnerPlaceEvent;
import com.bgsoftware.wildstacker.api.events.SpawnerPlaceInventoryEvent;
import com.bgsoftware.wildstacker.api.events.SpawnerStackEvent;
import com.bgsoftware.wildstacker.api.events.SpawnerStackedEntitySpawnEvent;
import com.bgsoftware.wildstacker.api.events.SpawnerUnstackEvent;
import com.bgsoftware.wildstacker.api.events.SpawnerUpgradeEvent;
import com.bgsoftware.wildstacker.api.objects.StackedBarrel;
import com.bgsoftware.wildstacker.api.objects.StackedEntity;
import com.bgsoftware.wildstacker.api.objects.StackedItem;
import com.bgsoftware.wildstacker.api.objects.StackedSpawner;
import com.bgsoftware.wildstacker.api.upgrades.SpawnerUpgrade;
import com.bgsoftware.wildstacker.utils.pair.Pair;
import org.bukkit.Bukkit;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.inventory.ItemStack;

public final class EventsCaller {

    private EventsCaller() {

    }

    // Our own events are called for every stack, spawn and unstack: with no listener there is nothing to tell, so the
    // plugin manager is not entered (the event object is still built and read back, so the results do not change).
    private static void callEvent(Event event) {
        if (event.getHandlers().getRegisteredListeners().length == 0)
            return;

        Bukkit.getPluginManager().callEvent(event);
    }

    public static ItemStack callBarrelDropEvent(StackedBarrel stackedBarrel, Player player, int amount) {
        BarrelDropEvent barrelDropEvent = new BarrelDropEvent(stackedBarrel, player, stackedBarrel.getBarrelItem(amount));
        callEvent(barrelDropEvent);
        return barrelDropEvent.getItemStack();
    }

    public static boolean callBarrelPlaceEvent(Player player, StackedBarrel stackedBarrel, ItemStack inHand) {
        BarrelPlaceEvent barrelPlaceEvent = new BarrelPlaceEvent(player, stackedBarrel, inHand);
        callEvent(barrelPlaceEvent);
        return !barrelPlaceEvent.isCancelled();
    }

    public static boolean callBarrelPlaceInventoryEvent(Player player, StackedBarrel stackedBarrel, int increaseAmount) {
        BarrelPlaceInventoryEvent barrelPlaceInventoryEvent = new BarrelPlaceInventoryEvent(player, stackedBarrel, increaseAmount);
        callEvent(barrelPlaceInventoryEvent);
        return !barrelPlaceInventoryEvent.isCancelled();
    }

    public static boolean callBarrelStackEvent(StackedBarrel barrel, StackedBarrel target) {
        BarrelStackEvent barrelStackEvent = new BarrelStackEvent(barrel, target);
        callEvent(barrelStackEvent);
        return !barrelStackEvent.isCancelled();
    }

    public static boolean callBarrelUnstackEvent(StackedBarrel barrel, Entity unstackSource, int unstackAmount) {
        BarrelUnstackEvent barrelUnstackEvent = new BarrelUnstackEvent(barrel, unstackSource, unstackAmount);
        callEvent(barrelUnstackEvent);
        return !barrelUnstackEvent.isCancelled();
    }

    public static void callDuplicateSpawnEvent(StackedEntity stackedEntity, StackedEntity duplicate) {
        DuplicateSpawnEvent duplicateSpawnEvent = new DuplicateSpawnEvent(stackedEntity, duplicate);
        callEvent(duplicateSpawnEvent);
    }

    public static boolean callEntityStackEvent(StackedEntity entity, StackedEntity target) {
        EntityStackEvent entityStackEvent = new EntityStackEvent(entity, target);
        callEvent(entityStackEvent);
        return !entityStackEvent.isCancelled();
    }

    public static Pair<Boolean, Integer> callEntityUnstackEvent(StackedEntity entity, Entity unstackSource, int unstackAmount) {
        EntityUnstackEvent entityUnstackEvent = new EntityUnstackEvent(entity, unstackSource, unstackAmount);
        callEvent(entityUnstackEvent);
        return new Pair<>(!entityUnstackEvent.isCancelled(), entityUnstackEvent.getAmount());
    }

    public static boolean callItemStackEvent(StackedItem item, StackedItem target) {
        ItemStackEvent itemStackEvent = new ItemStackEvent(item, target);
        callEvent(itemStackEvent);
        return !itemStackEvent.isCancelled();
    }

    public static ItemStack callSpawnerDropEvent(StackedSpawner stackedSpawner, Player player, int amount) {
        SpawnerDropEvent spawnerDropEvent = new SpawnerDropEvent(stackedSpawner, player, stackedSpawner.getDropItem(amount));
        callEvent(spawnerDropEvent);
        return spawnerDropEvent.getItemStack();
    }

    public static boolean callSpawnerPlaceEvent(Player player, StackedSpawner stackedSpawner, ItemStack inHand) {
        SpawnerPlaceEvent spawnerPlaceEvent = new SpawnerPlaceEvent(player, stackedSpawner, inHand);
        callEvent(spawnerPlaceEvent);
        return !spawnerPlaceEvent.isCancelled();
    }

    public static boolean callSpawnerPlaceInventoryEvent(Player player, StackedSpawner stackedSpawner, int increaseAmount) {
        SpawnerPlaceInventoryEvent spawnerPlaceInventoryEvent = new SpawnerPlaceInventoryEvent(player, stackedSpawner, increaseAmount);
        callEvent(spawnerPlaceInventoryEvent);
        return !spawnerPlaceInventoryEvent.isCancelled();
    }

    public static boolean callSpawnerStackEvent(StackedSpawner spawner, StackedSpawner target) {
        SpawnerStackEvent spawnerStackEvent = new SpawnerStackEvent(spawner, target);
        callEvent(spawnerStackEvent);
        return !spawnerStackEvent.isCancelled();
    }

    public static boolean callSpawnerUnstackEvent(StackedSpawner spawner, Entity unstackSource, int unstackAmount) {
        SpawnerUnstackEvent spawnerUnstackEvent = new SpawnerUnstackEvent(spawner, unstackSource, unstackAmount);
        callEvent(spawnerUnstackEvent);
        return !spawnerUnstackEvent.isCancelled();
    }

    public static void callSpawnerUpgradeEvent(StackedSpawner stackedSpawner, SpawnerUpgrade spawnerUpgrade, Player who) {
        SpawnerUpgradeEvent spawnerUpgradeEvent = new SpawnerUpgradeEvent(stackedSpawner, spawnerUpgrade, who);
        callEvent(spawnerUpgradeEvent);
    }

    public static boolean callSpawnerStackedEntitySpawnEvent(CreatureSpawner creatureSpawner) {
        SpawnerStackedEntitySpawnEvent spawnerStackedEntitySpawnEvent = new SpawnerStackedEntitySpawnEvent(creatureSpawner);
        callEvent(spawnerStackedEntitySpawnEvent);
        return spawnerStackedEntitySpawnEvent.shouldBeStacked();
    }

}
