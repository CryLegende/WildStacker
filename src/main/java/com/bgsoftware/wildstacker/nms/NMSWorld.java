package com.bgsoftware.wildstacker.nms;

import com.bgsoftware.wildstacker.utils.chunks.ChunkPosition;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Optional;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

public interface NMSWorld {

    boolean canSpawnOn(Entity entity, Location location);

    Collection<Entity> getEntitiesAtChunk(ChunkPosition chunkPosition);

    @Nullable
    Collection<Entity> getNearbyEntities(Location location, int range, Predicate<Entity> filter);

    /**
     * The living entities of a world for the stacking pass, without the ones {@param skip} knows by their id.
     */
    default Iterable<LivingEntity> getLivingEntities(World world, IntPredicate skip) {
        return world.getLivingEntities();
    }

    /**
     * The items on the ground of a world.
     */
    default Iterable<Item> getItems(World world) {
        return world.getEntitiesByClass(Item.class);
    }

    /**
     * The first item near {@param item} of the same material which passes {@param filter}.
     * Null when this version has no such lookup: use {@link #getNearbyEntities(Location, int, Predicate)}.
     */
    @Nullable
    default Optional<Item> findNearbyItem(Item item, int range, Predicate<Item> filter) {
        return null;
    }

    /**
     * The first entity near {@param entity} of the same type which passes {@param filter}.
     * Null when this version has no such lookup: use {@link #getNearbyEntities(Location, int, Predicate)}.
     */
    @Nullable
    default Optional<LivingEntity> findNearbyEntity(LivingEntity entity, int range, Predicate<LivingEntity> filter) {
        return null;
    }

    void playParticle(String particle, Location location, int count, int offsetX, int offsetY, int offsetZ, double extra);

    void attemptJoinRaid(Player player, Entity raider);

    void startEntityListen(World world);

    Object getBlockData(Material type, short data);

    boolean isRotatable(Block block);

    void setTurtleEggsAmount(Block turtleEggBlock, int amount);

}
