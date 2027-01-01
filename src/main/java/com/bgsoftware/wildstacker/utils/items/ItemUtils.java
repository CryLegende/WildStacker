package com.bgsoftware.wildstacker.utils.items;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.api.upgrades.SpawnerUpgrade;
import com.bgsoftware.wildstacker.utils.entity.EntityUtils;
import com.bgsoftware.wildstacker.utils.legacy.EntityTypes;
import com.bgsoftware.wildstacker.utils.legacy.Materials;
import com.bgsoftware.wildstacker.utils.threads.Executor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.player.PlayerBucketEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.util.Vector;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.HashMap;
import java.util.OptionalInt;

public final class ItemUtils {

    private static final WildStackerPlugin plugin = WildStackerPlugin.getPlugin();
    private static final int MAX_PICKUP_DELAY = 32767;

    public static void addItems(ItemStack[] itemStacks, Inventory inventory, Location location) {
        Arrays.stream(itemStacks)
                .filter(itemStack -> itemStack != null && itemStack.getType() != Material.AIR)
                .forEach(itemStack -> addItem(itemStack, inventory, location));
    }

    public static void addItem(ItemStack itemStack, Inventory inventory, Location location) {
        HashMap<Integer, ItemStack> additionalItems = inventory.addItem(itemStack);

        if (location != null && !additionalItems.isEmpty()) {
            for (ItemStack additional : additionalItems.values())
                dropItem(additional, location);
        }
    }

    /**
     * Gives an item to a player. What does not fit is dropped at their feet for them alone, like /give does: regular stacks,
     * with the player as owner before the item spawns. Nobody else can pick it up, and an inventory plugin sees a gift with
     * its real amount.
     */
    public static void giveItem(ItemStack itemStack, Player player) {
        for (ItemStack additional : player.getInventory().addItem(itemStack).values()) {
            int maxStackSize = Math.max(1, additional.getMaxStackSize());
            for (int amount = additional.getAmount(); amount > 0; amount -= maxStackSize) {
                ItemStack stack = additional.clone();
                stack.setAmount(Math.min(maxStackSize, amount));
                player.getWorld().dropItem(player.getLocation(), stack, item -> {
                    item.setOwner(player.getUniqueId());
                    item.setPickupDelay(0);
                    item.setVelocity(new Vector());
                });
            }
        }
    }

    public static void dropItem(ItemStack itemStack, Location location) {
        if (!Bukkit.isPrimaryThread()) {
            Executor.sync(() -> dropItem(itemStack, location));
            return;
        }

        if (itemStack.getType() == Material.AIR || itemStack.getAmount() <= 0)
            return;

        int amount = itemStack.getAmount();

        try {
            if (canBeStacked(itemStack, location.getWorld())) {
                ItemStack cloned = itemStack.clone();
                cloned.setAmount(Math.min(itemStack.getMaxStackSize(), amount));
                plugin.getSystemManager().spawnItemWithAmount(location, cloned, amount);
            } else {
                for (int i = 0; i < amount / 64; i++) {
                    ItemStack cloned = itemStack.clone();
                    cloned.setAmount(64);
                    plugin.getSystemManager().spawnItemWithAmount(location, cloned, 64);
                }

                if (amount % 64 > 0) {
                    ItemStack cloned = itemStack.clone();
                    cloned.setAmount(amount % 64);
                    plugin.getSystemManager().spawnItemWithAmount(location, cloned);
                }
            }
        } catch (Exception ex) {
            WildStackerPlugin.log("Error while dropping " + itemStack + ":");
            ex.printStackTrace();
        }
    }

    public static ItemStack setSpawnerItemAmount(ItemStack itemStack, int amount) {
        return plugin.getNMSAdapter().setTag(itemStack, "spawners-amount", amount);
    }

    public static ItemStack setSpawnerUpgrade(ItemStack itemStack, int upgradeId) {
        return plugin.getNMSAdapter().setTag(itemStack, "spawners-upgrade", upgradeId);
    }

    public static int getSpawnerItemAmount(ItemStack itemStack) {
        return getSpawnerItemAmountOptional(itemStack).orElse(1);
    }

    public static OptionalInt getSpawnerItemAmountOptional(ItemStack itemStack) {
        Integer spawnersAmount = plugin.getNMSAdapter().getTag(itemStack, "spawners-amount", Integer.class, null);
        if (spawnersAmount == null)
            return OptionalInt.empty();
        return OptionalInt.of(Math.max(1, spawnersAmount));
    }

    public static int getSpawnerUpgrade(ItemStack itemStack) {
        int spawnerUpgrade = plugin.getNMSAdapter().getTag(itemStack, "spawners-upgrade", Integer.class, -1);
        return Math.max(-1, spawnerUpgrade);
    }

    public static ItemStack getSpawnerItem(EntityType entityType, int amount, SpawnerUpgrade spawnerUpgrade) {
        return plugin.getProviders().getSpawnersProvider().getSpawnerItem(entityType, amount, spawnerUpgrade);
    }

    public static EntityTypes getEntityType(ItemStack itemStack) {
        if (!Materials.isSpawnEgg(itemStack))
            throw new IllegalArgumentException("Only spawn-eggs can be used in ItemUtil#getEntityType");

        return Materials.getEntityType(itemStack.getType());
    }

    public static ItemStack getItemNMSEntityType(EntityType entityType) {
        ItemStack itemStack = new ItemStack(Materials.getSpawnEgg(EntityType.GHAST));
        return plugin.getNMSAdapter().setTag(itemStack, "entity-type", entityType.name());
    }

    public static EntityType getNMSEntityType(ItemStack itemStack) {
        String entityType = plugin.getNMSAdapter().getTag(itemStack, "entity-type", String.class, "");
        return entityType.isEmpty() ? null : EntityType.valueOf(entityType);
    }

    public static String getFormattedType(ItemStack itemStack) {
        String typeName = itemStack.getType().name();

        String customName = plugin.getSettings().customNames.get(typeName);
        if (customName != null)
            return customName;

        customName = plugin.getSettings().customNames.get(typeName + ":" + itemStack.getDurability());
        if (customName != null)
            return customName;

        return EntityUtils.getFormattedType(typeName);
    }

    public static ItemStack getFromBlock(Block block) {
        return new ItemStack(block.getType());
    }

    public static EquipmentSlot getHand(Event event) {
        if (event instanceof PlayerInteractEvent)
            return ((PlayerInteractEvent) event).getHand();
        else if (event instanceof PlayerInteractEntityEvent)
            return ((PlayerInteractEntityEvent) event).getHand();
        else if (event instanceof BlockPlaceEvent)
            return ((BlockPlaceEvent) event).getHand();
        else if (event instanceof PlayerBucketEvent)
            return ((PlayerBucketEvent) event).getHand();

        throw new IllegalArgumentException("Cannot get used hand for event: " + event.getClass());
    }

    public static void removeItemFromHand(Player player, int amount, EquipmentSlot equipmentSlot) {
        ItemStack handItem = getItemFromHand(player.getInventory(), equipmentSlot);
        if (handItem != null) {
            handItem.setAmount(handItem.getAmount() - amount);
            setItemInHand(player.getInventory(), equipmentSlot, handItem);
        }
    }

    @Nullable
    public static ItemStack getItemInOffhand(PlayerInventory inventory) {
        return inventory.getItemInOffHand();
    }

    public static int countItem(Inventory inventory, ItemStack itemStack) {
        int counter = 0;

        for (ItemStack _itemStack : inventory.getContents()) {
            if (_itemStack != null && _itemStack.isSimilar(itemStack))
                counter += _itemStack.getAmount();
        }

        return counter;
    }

    public static void removeItemFromHand(Inventory inventory, ItemStack itemStack, int amount) {
        int amountRemoved = 0;

        for (int i = 0; i < inventory.getSize() && amountRemoved < amount; i++) {
            ItemStack _itemStack = inventory.getItem(i);
            if (_itemStack != null && _itemStack.isSimilar(itemStack)) {
                if (amountRemoved + _itemStack.getAmount() <= amount) {
                    amountRemoved += _itemStack.getAmount();
                    inventory.setItem(i, new ItemStack(Material.AIR));
                } else {
                    _itemStack.setAmount(_itemStack.getAmount() - amount + amountRemoved);
                    amountRemoved = amount;
                }
            }
        }
    }

    @Nullable
    public static ItemStack getItemFromHand(PlayerInventory inventory, EquipmentSlot equipmentSlot) {
        if (equipmentSlot == EquipmentSlot.HAND) {
            return inventory.getItemInMainHand();
        } else if (equipmentSlot == EquipmentSlot.OFF_HAND) {
            return inventory.getItemInOffHand();
        }

        return null;
    }

    public static void setItemInHand(PlayerInventory inventory, EquipmentSlot equipmentSlot, ItemStack itemStack) {
        if (equipmentSlot == EquipmentSlot.HAND) {
            inventory.setItemInMainHand(itemStack);
        } else if (equipmentSlot == EquipmentSlot.OFF_HAND) {
            inventory.setItemInOffHand(itemStack);
        }
    }

    public static boolean canPickup(Item item) {
        return item.getPickupDelay() < MAX_PICKUP_DELAY && !item.hasMetadata("ChestShop_Display") && !item.hasMetadata("no_pickup");
    }

    public static boolean isOffHand(Event event) {
        return getHand(event) == EquipmentSlot.OFF_HAND;
    }

    public static boolean isPickaxeAndHasSilkTouch(@Nullable ItemStack itemStack) {
        if (!Materials.isPickaxe(itemStack))
            return false;

        assert itemStack != null;

        return itemStack.getEnchantmentLevel(Enchantment.SILK_TOUCH) >= plugin.getSettings().silkTouchMinimumLevel;
    }

    public static Location getSafeDropLocation(Location origin) {
        Location location;

        if ((location = origin.clone().add(0, 0.5, 0)).getBlock().getType() == Material.AIR)
            return location;
        else if ((location = origin.clone().subtract(0, 0.5, 0)).getBlock().getType() == Material.AIR)
            return location;

        return origin;
    }

    public static boolean isStackable(Entity entity) {
        return entity.isValid() && !entity.isDead() && entity instanceof Item &&
                plugin.getNMSEntities().isDroppedItem((Item) entity);
    }

    public static boolean canBeStacked(ItemStack itemStack, World world) {
        if (!plugin.getSettings().itemsStackingEnabled)
            return false;

        Material itemType = itemStack.getType();
        return !plugin.getSettings().blacklistedItems.contains(itemType) &&
                (plugin.getSettings().whitelistedItems.size() == 0 || plugin.getSettings().whitelistedItems.contains(itemType)) &&
                !plugin.getSettings().itemsDisabledWorlds.contains(world.getName());
    }

}
