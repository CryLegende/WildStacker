package com.bgsoftware.wildstacker.data;

import com.bgsoftware.wildstacker.api.objects.StackedObject;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import javax.annotation.Nullable;

public abstract class AbstractEntityDataStore<T extends StackedObject<?>> {

    // Read on every spawn, pickup, damage and stacking pass, from several region threads: reads take no lock.
    private final Map<Integer, T> store = new ConcurrentHashMap<>();
    private final Map<UUID, Unloaded<T>> unloadedStore = new ConcurrentHashMap<>();

    @Nullable
    public T get(int id) {
        return this.store.get(id);
    }

    public void store(int id, T object) {
        this.store.put(id, object);
    }

    @Nullable
    public T remove(int id) {
        return this.store.remove(id);
    }

    public void loadUnloaded(UUID uuid, T object) {
        loadUnloadedInternal(uuid, object);
    }

    protected boolean loadUnloadedInternal(UUID uuid, T object) {
        Unloaded<T> unloadedData = this.unloadedStore.remove(uuid);
        if (unloadedData != null) {
            unloadedData.load(object);
            return true;
        }
        return false;
    }

    public void storeUnloaded(UUID uuid, Unloaded<T> unloaded) {
        this.unloadedStore.put(uuid, unloaded);
    }

    public List<T> getAll() {
        if(this.store.isEmpty())
            return Collections.emptyList();

        return new ArrayList<>(this.store.values());
    }

    /**
     * The live objects, safe to walk while others come and go.
     */
    public Collection<T> values() {
        return this.store.values();
    }

    public int size() {
        return this.store.size();
    }

    public int sizeUnloaded() {
        return this.unloadedStore.size();
    }



    public interface Unloaded<T> {

        void load(T object);

    }

}
