package com.bgsoftware.wildstacker.utils.entity;

import com.bgsoftware.wildstacker.api.enums.EntityFlag;
import org.bukkit.entity.Entity;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReferenceArray;

@SuppressWarnings("unchecked")
public final class EntityStorage {

    private static final Map<UUID, FlagsMap> entityStorage = new ConcurrentHashMap<>();

    public static void setMetadata(Entity entity, EntityFlag entityFlag, Object value) {
        setMetadata(entity.getUniqueId(), entityFlag, value);
    }

    public static void setMetadata(UUID entityUUID, EntityFlag entityFlag, Object value) {
        entityStorage.computeIfAbsent(entityUUID, s -> new FlagsMap()).put(entityFlag, value);
    }

    public static boolean hasMetadata(Entity entity, EntityFlag entityFlag) {
        return hasMetadata(entity.getUniqueId(), entityFlag);
    }

    public static boolean hasMetadata(UUID entityUUID, EntityFlag entityFlag) {
        FlagsMap flagsMap = entityStorage.get(entityUUID);
        return flagsMap != null && flagsMap.containsKey(entityFlag);
    }

    public static <T> T getMetadata(Entity entity, EntityFlag entityFlag) {
        return getMetadata(entity.getUniqueId(), entityFlag);
    }

    public static <T> T getMetadata(UUID entityUUID, EntityFlag entityFlag) {
        return getMetadata(entityUUID, entityFlag, null);
    }

    public static <T> T getMetadata(Entity entity, EntityFlag entityFlag, T def) {
        return getMetadata(entity.getUniqueId(), entityFlag, def);
    }

    public static <T> T getMetadata(UUID entityUUID, EntityFlag entityFlag, T def) {
        FlagsMap flagsMap = entityStorage.get(entityUUID);
        return flagsMap == null ? null : (T) entityFlag.getValueClass().cast(flagsMap.getOrDefault(entityFlag, def));
    }

    public static <T> T removeMetadata(Entity entity, EntityFlag entityFlag) {
        return removeMetadata(entity.getUniqueId(), entityFlag);
    }

    public static <T> T removeMetadata(UUID entityUUID, EntityFlag entityFlag) {
        return removeMetadata(entityUUID, entityFlag, null);
    }

    public static <T> T removeMetadata(Entity entity, EntityFlag entityFlag, T def) {
        return removeMetadata(entity.getUniqueId(), entityFlag, def);
    }

    public static <T> T removeMetadata(UUID entityUUID, EntityFlag entityFlag, T def) {
        FlagsMap flagsMap = entityStorage.get(entityUUID);

        if (flagsMap != null) {
            Object retVal = flagsMap.remove(entityFlag);
            if(retVal != null)
                return (T) entityFlag.getValueClass().cast(retVal);
        }

        return def;
    }

    public static void clearMetadata(Entity entity) {
        clearMetadata(entity.getUniqueId());
    }

    public static void clearMetadata(UUID entityUUID) {
        entityStorage.remove(entityUUID);
    }

    public static void clearCache() {
        entityStorage.clear();
    }

    private static class FlagsMap {

        // One slot per flag: each read or write is a single volatile access, no lock per entity.
        private final AtomicReferenceArray<Object> values = new AtomicReferenceArray<>(EntityFlag.values().length);

        public Object getOrDefault(EntityFlag entityFlag, Object defaultValue) {
            Object value = values.get(entityFlag.ordinal());
            return value == null ? defaultValue : value;
        }

        public boolean containsKey(EntityFlag entityFlag) {
            return values.get(entityFlag.ordinal()) != null;
        }

        public void put(EntityFlag entityFlag, Object value) {
            values.set(entityFlag.ordinal(), value);
        }

        public Object remove(EntityFlag entityFlag) {
            return values.get(entityFlag.ordinal()) == null ? null : values.getAndSet(entityFlag.ordinal(), null);
        }

    }

}
