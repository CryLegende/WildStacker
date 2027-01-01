package com.bgsoftware.wildstacker.utils;

import com.bgsoftware.wildstacker.api.enums.SpawnCause;
import com.bgsoftware.wildstacker.api.objects.StackedEntity;
import com.bgsoftware.wildstacker.api.objects.StackedObject;
import com.bgsoftware.wildstacker.utils.data.structures.Fast2EnumsArray;
import com.bgsoftware.wildstacker.utils.data.structures.Fast2EnumsMap;
import com.bgsoftware.wildstacker.utils.data.structures.Fast3EnumsArray;
import com.bgsoftware.wildstacker.utils.data.structures.FastEnumArray;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.event.entity.EntityDamageEvent;

import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.NumberFormat;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public final class GeneralUtils {

    // One per thread: a number format is not made for several threads at once, and names are built on all of them.
    private static final ThreadLocal<NumberFormat> numberFormatter = ThreadLocal.withInitial(() -> {
        NumberFormat numberFormat = DecimalFormat.getNumberInstance();
        numberFormat.setGroupingUsed(true);
        numberFormat.setMinimumFractionDigits(2);
        numberFormat.setMaximumFractionDigits(2);
        numberFormat.setRoundingMode(RoundingMode.FLOOR);
        return numberFormat;
    });

    public static boolean contains(Fast2EnumsArray<EntityType, SpawnCause> fast2EnumsArray, StackedEntity stackedEntity) {
        return fast2EnumsArray.contains(stackedEntity.getType(), stackedEntity.getSpawnCause());
    }

    public static boolean contains(Fast3EnumsArray<EntityType, SpawnCause, EntityDamageEvent.DamageCause> fast3EnumsArray,
                                   StackedEntity stackedEntity, EntityDamageEvent.DamageCause damageCause) {
        return fast3EnumsArray.containsFirst(stackedEntity.getType(), stackedEntity.getSpawnCause()) ||
                fast3EnumsArray.containsSecond(stackedEntity.getType(), damageCause);
    }

    public static boolean containsOrEmpty(Fast2EnumsArray<EntityType, SpawnCause> fast2EnumsArray, StackedEntity stackedEntity) {
        return fast2EnumsArray.size() == 0 || contains(fast2EnumsArray, stackedEntity);
    }

    public static boolean containsOrEmpty(FastEnumArray<Material> fastEnumArray, Material itemType) {
        return fastEnumArray.size() == 0 || fastEnumArray.contains(itemType);
    }

    public static boolean containsOrEmpty(List<String> list, String element) {
        return list.isEmpty() || element.isEmpty() || list.contains(element);
    }

    public static int get(Fast2EnumsMap<EntityType, SpawnCause, Integer> fast2EnumsMap, StackedEntity stackedEntity, int def) {
        return fast2EnumsMap.getOrDefault(stackedEntity.getType(), stackedEntity.getSpawnCause(), def);
    }

    public static boolean isSameChunk(Location location, Chunk chunk) {
        return chunk.getX() == location.getBlockX() >> 4 && chunk.getZ() == location.getBlockZ() >> 4;
    }

    public static boolean isChunkLoaded(Location location) {
        return location.getWorld().isChunkLoaded(location.getBlockX() >> 4, location.getBlockZ() >> 4);
    }

    public static <T extends StackedObject> Optional<T> getClosest(Location origin, Stream<T> objects) {
        T closest = null;
        double closestDistance = 0;

        for (Iterator<T> iterator = objects.iterator(); iterator.hasNext(); ) {
            T object = iterator.next();
            double distance = distance(object.getLocation(), origin);
            if (closest == null || distance < closestDistance) {
                closest = object;
                closestDistance = distance;
            }
        }

        return Optional.ofNullable(closest);
    }

    public static String format(double number) {
        return numberFormatter.get().format(number);
    }

    private static double distance(Location loc1, Location loc2) {
        return loc1.getWorld() != loc2.getWorld() ? Double.POSITIVE_INFINITY : loc1.distanceSquared(loc2);
    }

}
