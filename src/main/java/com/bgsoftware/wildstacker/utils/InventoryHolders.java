package com.bgsoftware.wildstacker.utils;

import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/**
 * Holder of an inventory without a block snapshot. Plain getHolder() of a chest, barrel or hopper copies the block
 * and every item in it; listeners that only check the holder's type do not need that copy.
 */
public final class InventoryHolders {

    private static final MethodHandle NO_SNAPSHOT = find();

    private InventoryHolders() {
    }

    private static MethodHandle find() {
        try {
            return MethodHandles.publicLookup().findVirtual(Inventory.class, "getHolder",
                    MethodType.methodType(InventoryHolder.class, boolean.class));
        } catch (ReflectiveOperationException | RuntimeException error) {
            return null;
        }
    }

    public static InventoryHolder of(Inventory inventory) {
        if (NO_SNAPSHOT != null) {
            try {
                return (InventoryHolder) NO_SNAPSHOT.invokeExact(inventory, false);
            } catch (Throwable ignored) {
                // fall back to the snapshot holder
            }
        }
        return inventory.getHolder();
    }

}
