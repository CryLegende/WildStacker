package com.bgsoftware.wildstacker.nms;

import net.minecraft.world.level.chunk.ChunkAccess;
import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.function.IntPredicate;
import java.util.function.Predicate;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.type.TurtleEgg;
import org.bukkit.craftbukkit.CraftParticle;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.craftbukkit.entity.CraftItem;
import org.bukkit.craftbukkit.entity.CraftLivingEntity;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.entity.CraftRaider;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;

public final class NMSWorld {


    public boolean canSpawnOn(org.bukkit.entity.Entity bukkitEntity, Location location) {
        if (location.getWorld() == null)
            return false;

        ServerLevel serverLevel = ((CraftWorld) location.getWorld()).getHandle();
        Entity entity = ((CraftEntity) bukkitEntity).getHandle();
        BlockPos blockPos = new BlockPos(location.getBlockX(), location.getBlockY(), location.getBlockZ());

        return SpawnPlacements.checkSpawnRules(entity.getType(), serverLevel, EntitySpawnReason.SPAWNER,
                blockPos, serverLevel.getRandom());
    }

    public List<org.bukkit.entity.Entity> getNearbyEntities(Location location, int range, Predicate<org.bukkit.entity.Entity> filter) {
        if (location.getWorld() == null)
            return Collections.emptyList();

        ServerLevel serverLevel = ((CraftWorld) location.getWorld()).getHandle();
        List<org.bukkit.entity.Entity> entities = new ArrayList<>();

        AABB searchArea = new AABB(
                location.getBlockX() - range,
                location.getBlockY() - range,
                location.getBlockZ() - range,
                location.getBlockX() + range,
                location.getBlockY() + range,
                location.getBlockZ() + range
        );

        serverLevel.getEntities().get(searchArea, entity -> {
            if (filter.test(entity.getBukkitEntity()))
                entities.add(entity.getBukkitEntity());
        });

        return entities;
    }

    public void attemptJoinRaid(org.bukkit.entity.Player player, org.bukkit.entity.Entity bukkitRaider) {
        Raider raider = ((CraftRaider) bukkitRaider).getHandle();
        if (raider.hasActiveRaid())
            raider.getCurrentRaid().addHeroOfTheVillage(((CraftPlayer) player).getHandle());
    }

    /**
     * The block of a loaded chunk, null when it is not loaded. Never loads it: safe from any thread.
     */
    @Nullable
    public Material getTypeIfLoaded(Location location) {
        World world = location.getWorld();
        ChunkAccess chunk = world == null ? null : ((CraftWorld) world).getHandle()
                .getChunkIfLoadedImmediately(location.getBlockX() >> 4, location.getBlockZ() >> 4);
        return chunk == null ? null : chunk.getBlockState(
                location.getBlockX(), location.getBlockY(), location.getBlockZ()).getBukkitMaterial();
    }

    public void setTurtleEggsAmount(Block turtleEggBlock, int amount) {
        TurtleEgg turtleEgg = (TurtleEgg) turtleEggBlock.getBlockData();
        turtleEgg.setEggs(amount);
        turtleEggBlock.setBlockData(turtleEgg, true);
    }

    public Iterable<LivingEntity> getLivingEntities(World world, IntPredicate skip) {
        List<LivingEntity> livingEntities = new ArrayList<>();
        for (Entity entity : ((CraftWorld) world).getHandle().moonrise$getEntityLookup().getAllCopy()) {
            if (entity instanceof net.minecraft.world.entity.LivingEntity && !(entity instanceof Player) &&
                    !skip.test(entity.getId()) && entity.isAlive() && entity.valid)
                livingEntities.add((LivingEntity) entity.getBukkitEntity());
        }
        return livingEntities;
    }

    public Iterable<Item> getItems(World world) {
        List<Item> items = new ArrayList<>();
        for (Entity entity : ((CraftWorld) world).getHandle().moonrise$getEntityLookup().getAllCopy()) {
            if (entity instanceof ItemEntity && entity.isAlive() && entity.valid)
                items.add((Item) entity.getBukkitEntity());
        }
        return items;
    }

    // Both lookups read the list the chunk keeps for this entity type alone, and stop at the first match.

    public Optional<Item> findNearbyItem(Item item, int range, Predicate<Item> filter) {
        ItemEntity itemEntity = (ItemEntity) ((CraftItem) item).getHandle();
        ItemStack itemStack = itemEntity.getItem();
        List<ItemEntity> found = new ArrayList<>(1);
        itemEntity.level().getEntities(EntityTypes.ITEM, getSearchArea(itemEntity, range), nearby -> nearby != itemEntity &&
                ItemStack.isSameItem(itemStack, nearby.getItem()) && filter.test((Item) nearby.getBukkitEntity()), found, 1);
        return found.isEmpty() ? Optional.empty() : Optional.of((Item) found.get(0).getBukkitEntity());
    }

    @SuppressWarnings("unchecked")
    public Optional<LivingEntity> findNearbyEntity(LivingEntity livingEntity, int range, Predicate<LivingEntity> filter) {
        Entity entity = ((CraftLivingEntity) livingEntity).getHandle();
        List<Entity> found = new ArrayList<>(1);
        entity.level().getEntities((EntityType<Entity>) entity.getType(), getSearchArea(entity, range), nearby ->
                nearby != entity && filter.test((LivingEntity) nearby.getBukkitEntity()), found, 1);
        return found.isEmpty() ? Optional.empty() : Optional.of((LivingEntity) found.get(0).getBukkitEntity());
    }

    // Same area as getNearbyEntities.
    private static AABB getSearchArea(Entity entity, int range) {
        int x = entity.getBlockX(), y = entity.getBlockY(), z = entity.getBlockZ();
        return new AABB(x - range, y - range, z - range, x + range, y + range, z + range);
    }

    public void playParticle(String particle, Location location, int count, int offsetX, int offsetY, int offsetZ, double extra) {
        World world = location.getWorld();
        if (world != null) {
            ServerLevel serverLevel = ((CraftWorld) world).getHandle();
            serverLevel.sendParticles(CraftParticle.createParticleParam(Particle.valueOf(particle), null),
                    false, false, location.getBlockX(), location.getBlockY(), location.getBlockZ(),
                    count, offsetX, offsetY, offsetZ, extra);
        }
    }

}
