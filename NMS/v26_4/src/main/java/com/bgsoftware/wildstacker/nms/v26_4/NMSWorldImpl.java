package com.bgsoftware.wildstacker.nms.v26_4;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.craftbukkit.CraftParticle;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.block.CraftBlock;
import org.bukkit.craftbukkit.entity.CraftItem;
import org.bukkit.craftbukkit.entity.CraftLivingEntity;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.IntPredicate;
import java.util.function.Predicate;

public class NMSWorldImpl extends com.bgsoftware.wildstacker.nms.v26_4.AbstractNMSWorld {

    @Override
    protected boolean checkSpawnPlacementsRules(EntityType entityType, ServerLevel serverLevel, BlockPos blockPos) {
        return SpawnPlacements.checkSpawnRules(entityType, serverLevel, EntitySpawnReason.SPAWNER, blockPos, serverLevel.getRandom());
    }

    @Override
    protected BlockData getBlockData(BlockState blockState) {
        return blockState.asBlockData();
    }

    @Override
    protected BlockState getBlockState(Block block) {
        return ((CraftBlock) block).getBlockState();
    }

    @Override
    public Iterable<LivingEntity> getLivingEntities(World world, IntPredicate skip) {
        List<LivingEntity> livingEntities = new ArrayList<>();
        for (Entity entity : ((CraftWorld) world).getHandle().moonrise$getEntityLookup().getAllCopy()) {
            if (entity instanceof net.minecraft.world.entity.LivingEntity && !(entity instanceof Player) &&
                    !skip.test(entity.getId()) && entity.isAlive() && entity.valid)
                livingEntities.add((LivingEntity) entity.getBukkitEntity());
        }
        return livingEntities;
    }

    @Override
    public Iterable<Item> getItems(World world) {
        List<Item> items = new ArrayList<>();
        for (Entity entity : ((CraftWorld) world).getHandle().moonrise$getEntityLookup().getAllCopy()) {
            if (entity instanceof ItemEntity && entity.isAlive() && entity.valid)
                items.add((Item) entity.getBukkitEntity());
        }
        return items;
    }

    // Both lookups read the list the chunk keeps for this entity type alone, and stop at the first match.

    @Override
    public Optional<Item> findNearbyItem(Item item, int range, Predicate<Item> filter) {
        ItemEntity itemEntity = (ItemEntity) ((CraftItem) item).getHandle();
        ItemStack itemStack = itemEntity.getItem();
        List<ItemEntity> found = new ArrayList<>(1);
        itemEntity.level().getEntities(EntityTypes.ITEM, getSearchArea(itemEntity, range), nearby -> nearby != itemEntity &&
                ItemStack.isSameItem(itemStack, nearby.getItem()) && filter.test((Item) nearby.getBukkitEntity()), found, 1);
        return found.isEmpty() ? Optional.empty() : Optional.of((Item) found.get(0).getBukkitEntity());
    }

    @Override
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

    @Override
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
