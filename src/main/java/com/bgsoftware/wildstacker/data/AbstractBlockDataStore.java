package com.bgsoftware.wildstacker.data;

import com.bgsoftware.wildstacker.api.objects.StackedObject;
import com.bgsoftware.wildstacker.utils.chunks.ChunkPosition;
import com.bgsoftware.wildstacker.utils.data.structures.Chunk2ObjectMap;
import com.bgsoftware.wildstacker.utils.data.structures.Location2ObjectMap;
import org.bukkit.Location;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.function.Consumer;

public abstract class AbstractBlockDataStore<T extends StackedObject<?>, U extends Location2ObjectMap.ILocationEntity> {

    private final Location2ObjectMap<T> store = new Location2ObjectMap<>();
    private final ReadWriteLock storeLock = new ReentrantReadWriteLock();

    // Read for every chunk sent to or dropped by every player, and nearly always empty there: reads take no lock.
    // The lists are never modified, a change puts a new list in their place.
    private final Map<String, Map<Long, List<T>>> storeByChunks = new ConcurrentHashMap<>();

    private final Chunk2ObjectMap<Set<U>> unloadedStore = new Chunk2ObjectMap<>();
    private final ReadWriteLock unloadedStoreLock = new ReentrantReadWriteLock();
    // chunks of several worlds unload on their own world threads at once: the map and its size change under the lock
    private final AtomicInteger unloadedStoreSize = new AtomicInteger();

    public int size() {
        return this.store.size();
    }

    public int sizeUnloaded() {
        return this.unloadedStoreSize.get();
    }

    @Nullable
    public T get(Location location) {
        if (this.store.isEmpty())
            return null;

        try {
            this.storeLock.readLock().lock();
            return this.store.get(location);
        } finally {
            this.storeLock.readLock().unlock();
        }
    }

    public void store(Location location, T object) {
        try {
            this.storeLock.writeLock().lock();
            this.store.put(location, object);
            storeChunkInternal(location, object);
        } finally {
            this.storeLock.writeLock().unlock();
        }
    }

    private void storeChunkInternal(Location location, T object) {
        String worldName = location.getWorld().getName();
        long packedPos = ChunkPosition.getPackedPos(location.getBlockX() >> 4, location.getBlockZ() >> 4);
        this.storeByChunks.computeIfAbsent(worldName, n -> new ConcurrentHashMap<>()).compute(packedPos, (pos, current) -> {
            List<T> objects = current == null ? new ArrayList<>(1) : new ArrayList<>(current);
            objects.remove(object);
            objects.add(object);
            return objects;
        });
    }

    @Nullable
    public T remove(Location location) {
        if (this.store.isEmpty())
            return null;

        try {
            this.storeLock.writeLock().lock();
            T removed = this.store.remove(location);
            if (removed != null)
                removeChunkInternal(location, removed);
            return removed;
        } finally {
            this.storeLock.writeLock().unlock();
        }
    }

    /**
     * Removes this very object: another one may have taken its place (chunk unloaded and loaded again).
     */
    public boolean remove(Location location, T object) {
        try {
            this.storeLock.writeLock().lock();
            if (this.store.get(location) != object)
                return false;
            this.store.remove(location);
            removeChunkInternal(location, object);
            return true;
        } finally {
            this.storeLock.writeLock().unlock();
        }
    }

    private void removeChunkInternal(Location location, T object) {
        String worldName = location.getWorld().getName();
        long packedPos = ChunkPosition.getPackedPos(location.getBlockX() >> 4, location.getBlockZ() >> 4);
        Map<Long, List<T>> worldChunks = this.storeByChunks.get(worldName);
        if (worldChunks == null)
            return;
        worldChunks.computeIfPresent(packedPos, (pos, current) -> {
            List<T> objects = new ArrayList<>(current);
            objects.remove(object);
            return objects.isEmpty() ? null : objects;
        });
    }

    public void storeUnloaded(U unloaded) {
        String worldName = unloaded.getWorldName();
        long packedPos = ChunkPosition.getPackedPos(unloaded.getX() >> 4, unloaded.getZ() >> 4);
        try {
            this.unloadedStoreLock.writeLock().lock();
            if (this.unloadedStore.computeIfAbsent(worldName, packedPos, LinkedHashSet::new).add(unloaded))
                this.unloadedStoreSize.incrementAndGet();
        } finally {
            this.unloadedStoreLock.writeLock().unlock();
        }
    }


    public void loadUnloaded(String worldName, int chunkX, int chunkZ, Consumer<U> unloadedConsumer) {
        long packedPos = ChunkPosition.getPackedPos(chunkX, chunkZ);

        Set<U> unloadedData;
        try {
            this.unloadedStoreLock.writeLock().lock();
            if (this.unloadedStore.isEmpty())
                return;
            unloadedData = this.unloadedStore.remove(worldName, packedPos);
        } finally {
            this.unloadedStoreLock.writeLock().unlock();
        }

        if (unloadedData != null && !unloadedData.isEmpty()) {
            unloadedData.forEach(unloadedConsumer);
            this.unloadedStoreSize.addAndGet(-unloadedData.size());
        }
    }

    public void iterateUnloaded(Consumer<U> unloadedConsumer) {
        try {
            this.unloadedStoreLock.readLock().lock();
            if (this.unloadedStore.isEmpty())
                return;
            this.unloadedStore.values().forEach(chunkObjects -> chunkObjects.forEach(unloadedConsumer));
        } finally {
            this.unloadedStoreLock.readLock().unlock();
        }
    }

    public void removeUnloaded(U object) {
        String worldName = object.getWorldName();
        long packedPos = ChunkPosition.getPackedPos(object.getX() >> 4, object.getZ() >> 4);

        try {
            this.unloadedStoreLock.writeLock().lock();
            if (this.unloadedStore.isEmpty())
                return;
            Set<U> unloadedData = this.unloadedStore.get(worldName, packedPos);
            if (unloadedData != null && unloadedData.remove(object)) {
                this.unloadedStoreSize.decrementAndGet();
                if (unloadedData.isEmpty())
                    this.unloadedStore.remove(worldName, packedPos);
            }
        } finally {
            this.unloadedStoreLock.writeLock().unlock();
        }

    }

    public List<T> getAll() {
        if (this.store.isEmpty())
            return Collections.emptyList();

        List<T> all = new ArrayList<>();
        collect(all);
        return all;
    }

    public List<T> getAllFromChunk(String worldName, int x, int z) {
        List<T> chunkObjects = getChunkObjects(worldName, x, z);
        return chunkObjects == null ? Collections.emptyList() : new ArrayList<>(chunkObjects);
    }

    /**
     * Returns cached objects in the same world within the inclusive XYZ block bounds.
     */
    public List<T> collectInRange(Location location, int range) {
        if (this.store.isEmpty() || range < 0)
            return Collections.emptyList();

        String worldName = location.getWorld().getName();
        long minX = (long) location.getBlockX() - range, minY = (long) location.getBlockY() - range, minZ = (long) location.getBlockZ() - range;
        long maxX = (long) location.getBlockX() + range, maxY = (long) location.getBlockY() + range, maxZ = (long) location.getBlockZ() + range;

        int minChunkX = (int) (minX >> 4), maxChunkX = (int) (maxX >> 4);
        int minChunkZ = (int) (minZ >> 4), maxChunkZ = (int) (maxZ >> 4);
        long chunksInRange = ((long) maxChunkX - minChunkX + 1) * ((long) maxChunkZ - minChunkZ + 1);

        List<T> nearby = new ArrayList<>();
        // Use the chunk index while there are fewer chunk lookups (including empty chunks)
        // than cached objects to check. This avoids excessive lookups for large radii.
        if (chunksInRange < size()) {
            for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
                for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                    collectFromChunk(worldName, chunkX, chunkZ, nearby);
                }
            }
        } else {
            collect(nearby);
        }

        nearby.removeIf(object -> {
            Location loc = object.getLocation();
            return !worldName.equals(loc.getWorld().getName()) ||
                    loc.getBlockX() < minX || loc.getBlockX() > maxX ||
                    loc.getBlockY() < minY || loc.getBlockY() > maxY ||
                    loc.getBlockZ() < minZ || loc.getBlockZ() > maxZ;
        });
        return nearby;
    }

    public void collect(List<? super T> list) {
        if (this.store.isEmpty())
            return;

        try {
            this.storeLock.readLock().lock();
            list.addAll(this.store.values());
        } finally {
            this.storeLock.readLock().unlock();
        }
    }

    public void collectFromChunk(String worldName, int x, int z, List<? super T> list) {
        List<T> chunkObjects = getChunkObjects(worldName, x, z);
        if (chunkObjects != null)
            list.addAll(chunkObjects);
    }

    @Nullable
    private List<T> getChunkObjects(String worldName, int x, int z) {
        Map<Long, List<T>> worldChunks = this.storeByChunks.get(worldName);
        return worldChunks == null ? null : worldChunks.get(ChunkPosition.getPackedPos(x, z));
    }

}
