package com.bgsoftware.wildstacker.nms.spawner;

import com.bgsoftware.common.reflection.ReflectField;
import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.api.enums.EntityFlag;
import com.bgsoftware.wildstacker.api.enums.SpawnCause;
import com.bgsoftware.wildstacker.api.enums.StackCheckResult;
import com.bgsoftware.wildstacker.api.objects.StackedEntity;
import com.bgsoftware.wildstacker.api.objects.StackedSpawner;
import com.bgsoftware.wildstacker.api.spawning.SpawnCondition;
import com.bgsoftware.wildstacker.objects.WStackedEntity;
import com.bgsoftware.wildstacker.objects.WStackedSpawner;
import com.bgsoftware.wildstacker.utils.Debug;
import com.bgsoftware.wildstacker.utils.GeneralUtils;
import com.bgsoftware.wildstacker.utils.Random;
import com.bgsoftware.wildstacker.utils.entity.EntityStorage;
import com.bgsoftware.wildstacker.utils.entity.EntityUtils;
import com.bgsoftware.wildstacker.utils.events.EventsCaller;
import com.bgsoftware.wildstacker.utils.pair.Pair;
import com.destroystokyo.paper.event.entity.PreSpawnerSpawnEvent;
import com.mojang.logging.LogUtils;
import java.lang.ref.WeakReference;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.ProblemReporter;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BaseSpawner;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.SpawnData;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SpawnerBlockEntity;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Location;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.craftbukkit.entity.CraftEntityType;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.slf4j.Logger;

public final class StackedBaseSpawner extends BaseSpawner {

    private static final ReflectField<BaseSpawner> BASE_SPAWNER = new ReflectField<BaseSpawner>(SpawnerBlockEntity.class,
            BaseSpawner.class, Modifier.PRIVATE | Modifier.FINAL, 1).removeFinal();

    private static final WildStackerPlugin plugin = WildStackerPlugin.getPlugin();

    private final WeakReference<WStackedSpawner> stackedSpawner;
    private final BaseSpawner originalBaseSpawner;
    public String failureReason = "";

    private int spawnedEntities = 0;
    private int tickDelay = 0;
    private WStackedEntity demoEntity = null;

    public StackedBaseSpawner(SpawnerBlockEntity spawnerBlockEntity, StackedSpawner stackedSpawner) {
        boolean isDebug = ((WStackedSpawner) stackedSpawner).isDebug();

        if (isDebug)
            Debug.debug("StackedBaseSpawner", "init", "Creating new spawner");

        this.stackedSpawner = new WeakReference<>((WStackedSpawner) stackedSpawner);

        BaseSpawner originalSpawner = spawnerBlockEntity.getSpawner();

        if (isDebug)
            Debug.debug("StackedBaseSpawner", "init", "originalSpawner=" + originalSpawner);

        this.originalBaseSpawner = originalSpawner;
        BASE_SPAWNER.set(spawnerBlockEntity, this);

        if (isDebug)
            Debug.debug("StackedBaseSpawner", "init", "After set: " + spawnerBlockEntity.getSpawner());

        this.nextSpawnData = originalSpawner.nextSpawnData;
        this.minSpawnDelay = originalSpawner.minSpawnDelay;
        this.maxSpawnDelay = originalSpawner.maxSpawnDelay;
        this.spawnCount = originalSpawner.spawnCount;
        this.maxNearbyEntities = originalSpawner.maxNearbyEntities;
        this.requiredPlayerRange = originalSpawner.requiredPlayerRange;
        this.spawnRange = originalSpawner.spawnRange;
        this.spawnDelay = originalBaseSpawner.spawnDelay;

        updateDemoEntity((ServerLevel) spawnerBlockEntity.getLevel(), spawnerBlockEntity.getBlockPos());
    }

    @Override
    public void serverTick(ServerLevel serverLevel, BlockPos blockPos) {
        if (spawnDelay > 0 && --tickDelay > 0)
            return;

        tickDelay = serverLevel.paperConfig().tickRates.mobSpawner;

        if (tickDelay == -1)
            return;

        WStackedSpawner stackedSpawner = this.stackedSpawner.get();

        if (stackedSpawner == null) {
            // We want to remove this StackedBaseSpawner, so a new one will regenerate.
            BASE_SPAWNER.set(serverLevel.getBlockEntity(blockPos), this.originalBaseSpawner);
            super.serverTick(serverLevel, blockPos);
            return;
        }

        // Comme BaseSpawner.isNearPlayer : un joueur qui ne compte pas pour les apparitions (Player#setAffectsSpawning, ex. un joueur AFK) n'active pas le spawner
        if (!hasNearbyPlayer(serverLevel, blockPos.getX() + 0.5D, blockPos.getY() + 0.5D, blockPos.getZ() + 0.5D, this.requiredPlayerRange)) {
            failureReason = "There are no nearby players.";
            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "serverTick", "No nearby players in range (" + this.requiredPlayerRange + ")");
            return;
        }

        if (this.spawnDelay <= -tickDelay)
            resetSpawnDelay(serverLevel, blockPos);

        if (this.spawnDelay > 0) {
            this.spawnDelay -= tickDelay;
            return;
        }

        if (this.demoEntity == null) {
            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "serverTick", "Demo entity is null, trying to update it.");
            updateDemoEntity(serverLevel, blockPos);
            if (this.demoEntity == null) {
                if (stackedSpawner.isDebug())
                    Debug.debug("StackedBaseSpawner", "serverTick", "Demo entity is null again, aborting.");
                super.serverTick(serverLevel, blockPos);
                failureReason = "";
                return;
            }
        }

        Pair<Optional<EntityType<?>>, CompoundTag> nextSpawnEntityData = getEntityDataFromSpawnData(serverLevel, this.nextSpawnData);

        if (!nextSpawnEntityData.getKey().isPresent()) {
            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "serverTick", "No valid entity to spawn");
            resetSpawnDelay(serverLevel, blockPos);
            failureReason = "";
            return;
        }

        EntityType<?> entityToSpawnType = nextSpawnEntityData.getKey().get();

        Entity demoEntity = ((CraftEntity) this.demoEntity.getLivingEntity()).getHandle();

        if (demoEntity.getType() != entityToSpawnType) {
            updateDemoEntity(serverLevel, blockPos);

            if (this.demoEntity == null) {
                if (stackedSpawner.isDebug())
                    Debug.debug("StackedBaseSpawner", "serverTick", "Demo entity is null after trying to update it");
                super.serverTick(serverLevel, blockPos);
                failureReason = "";
                return;
            }

            demoEntity = ((CraftEntity) this.demoEntity.getLivingEntity()).getHandle();
        }

        int stackAmount = stackedSpawner.getStackAmount();

        if (stackedSpawner.isDebug())
            Debug.debug("StackedBaseSpawner", "serverTick", "stackAmount=" + stackAmount);

        // Update the upgrade id of the demo entity
        updateUpgrade(stackedSpawner.getUpgradeId());

        List<? extends Entity> nearbyEntities = serverLevel.getEntitiesOfClass(
                demoEntity.getClass(), new AABB(blockPos.getX(), blockPos.getY(), blockPos.getZ(),
                        blockPos.getX() + 1, blockPos.getY() + 1, blockPos.getZ() + 1).inflate(this.spawnRange));

        long nearbyAndStackableCount = 0;
        List<StackedEntity> nearbyAndStackableEntities = new ArrayList<>(nearbyEntities.size());

        for (Entity entity : nearbyEntities) {
            CraftEntity craftEntity = entity.getBukkitEntity();
            if (EntityUtils.isStackable(craftEntity)) {
                StackedEntity stackedEntity = WStackedEntity.of(craftEntity);
                if (this.demoEntity.runStackCheck(stackedEntity) == StackCheckResult.SUCCESS) {
                    nearbyAndStackableCount += stackedEntity.getStackAmount();
                    nearbyAndStackableEntities.add(stackedEntity);
                }
            }
        }

        StackedEntity targetEntity = getTargetEntity(stackedSpawner, this.demoEntity, nearbyAndStackableEntities);

        // The target is counted apart. A linked entity out of the spawner's range was not counted at all.
        if (targetEntity != null && nearbyAndStackableEntities.contains(targetEntity))
            nearbyAndStackableCount -= targetEntity.getStackAmount();

        int targetEntityCount = targetEntity == null ? 0 : targetEntity.getStackAmount();

        if (stackedSpawner.isDebug())
            Debug.debug("StackedBaseSpawner", "serverTick", "targetEntity=" + targetEntity);

        if (targetEntity == null && nearbyEntities.size() >= this.maxNearbyEntities) {
            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "serverTick", "There are too many nearby entities (" + nearbyEntities.size() + ">" + this.maxNearbyEntities + ")");
            failureReason = "There are too many nearby entities.";
            return;
        }

        int minimumEntityRequirement = GeneralUtils.get(plugin.getSettings().minimumRequiredEntities, this.demoEntity, 1);

        int stackedEntityCount = Random.nextInt(1, this.spawnCount, stackAmount, 1.5);

        boolean canStackToTarget = nearbyAndStackableCount + targetEntityCount + stackedEntityCount >= minimumEntityRequirement;

        boolean spawnStacked = plugin.getSettings().entitiesStackingEnabled && canStackToTarget &&
                EventsCaller.callSpawnerStackedEntitySpawnEvent(stackedSpawner.getSpawner());
        failureReason = "";

        if (stackedSpawner.isDebug())
            Debug.debug("StackedBaseSpawner", "serverTick", "spawnStacked=" + spawnStacked);

        int spawnCount = !spawnStacked || !this.demoEntity.isCached() ? Random.nextInt(1, this.spawnCount, stackAmount) :
                stackedEntityCount;

        if (stackedSpawner.isDebug())
            Debug.debug("StackedBaseSpawner", "serverTick", "spawnCount=" + spawnCount);

        int amountPerEntity = 1;
        int mobsToSpawn;

        short particlesAmount = 0;

        // Try stacking into the target entity first
        if (targetEntity != null && canStackToTarget && EventsCaller.callEntityStackEvent(targetEntity, this.demoEntity)) {
            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "serverTick", "Stacking into the target entity");

            int targetEntityStackLimit = targetEntity.getStackLimit();
            int currentStackAmount = targetEntity.getStackAmount();
            int increaseStackAmount = Math.min(spawnCount, targetEntityStackLimit - currentStackAmount);

            if (increaseStackAmount != spawnCount) {
                mobsToSpawn = spawnCount - increaseStackAmount;
            } else {
                mobsToSpawn = 0;
            }

            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "serverTick", "increaseStackAmount=" + increaseStackAmount);

            if (increaseStackAmount > 0) {
                spawnedEntities += increaseStackAmount;

                if (minimumEntityRequirement > 1) {
                    // We want to stack all nearby entities into target as well.
                    increaseStackAmount += (int) nearbyAndStackableCount;
                    for (StackedEntity nearbyEntity : nearbyAndStackableEntities) {
                        if (nearbyEntity != targetEntity) {
                            nearbyEntity.remove();
                            nearbyEntity.spawnStackParticle(true);
                        }
                    }
                }

                targetEntity.increaseStackAmount(increaseStackAmount, true);
                this.demoEntity.spawnStackParticle(true);

                if (plugin.getSettings().linkedEntitiesEnabled && targetEntity.getLivingEntity() != stackedSpawner.getLinkedEntity())
                    stackedSpawner.setLinkedEntity(targetEntity.getLivingEntity());

                serverLevel.levelEvent(2004, blockPos, 0);
                particlesAmount++;
            }
        } else {
            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "serverTick", "Stacking naturally");
            mobsToSpawn = spawnCount;
        }

        if (mobsToSpawn > 0 && this.demoEntity.isCached() && spawnStacked) {
            amountPerEntity = Math.min(mobsToSpawn, this.demoEntity.getStackLimit());
            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "serverTick", "amountPerEntity=" + amountPerEntity);
            mobsToSpawn = mobsToSpawn / amountPerEntity;
        }

        if (stackedSpawner.isDebug())
            Debug.debug("StackedBaseSpawner", "serverTick", "mobsToSpawn=" + mobsToSpawn);

        CompoundTag entityToSpawn = nextSpawnEntityData.getValue();

        MobSpawnResult spawnResult = MobSpawnResult.SUCCESS;
        try {
            stackedSpawner.setSpawnerOverridenTick(true);
            while (spawnResult == MobSpawnResult.SUCCESS && spawnedEntities < stackAmount) {
                spawnResult = attemptMobSpawning(serverLevel, blockPos, entityToSpawn, entityToSpawnType,
                        mobsToSpawn, amountPerEntity, spawnCount, particlesAmount, stackedSpawner);
                if (stackedSpawner.isDebug()) {
                    Debug.debug("StackedBaseSpawner", "serverTick", "spawnResult=" + spawnResult);
                    Debug.debug("StackedBaseSpawner", "serverTick", "spawnedEntities=" + spawnedEntities);
                }
            }
        } finally {
            stackedSpawner.setSpawnerOverridenTick(false);
        }

        if (spawnResult == MobSpawnResult.SUCCESS || spawnResult == MobSpawnResult.ABORT_AND_RESET_DELAY)
            resetSpawnDelay(serverLevel, blockPos);
    }

    @Override
    public void broadcastEvent(Level level, BlockPos blockPos, int i) {
        level.blockEvent(blockPos, Blocks.SPAWNER, i, 0);
    }

    public void updateUpgrade(int upgradeId) {
        if (demoEntity != null)
            demoEntity.setUpgradeId(upgradeId);
    }

    private MobSpawnResult attemptMobSpawning(ServerLevel serverLevel, BlockPos blockPos, CompoundTag entityToSpawn,
                                              EntityType<?> entityToSpawnType, int mobsToSpawn, int amountPerEntity,
                                              int spawnCount, short particlesAmount, WStackedSpawner stackedSpawner) {
        if (stackedSpawner.isDebug())
            Debug.debug("StackedBaseSpawner", "attemptMobSpawning", "Attempting to spawn mob");

        boolean hasSpawnedEntity = false;

        Location location = new Location(serverLevel.getWorld(), 0, 0, 0);

        for (int i = 0; i < mobsToSpawn; i++) {
            readLocationFromCompoundTag(entityToSpawn, serverLevel, blockPos, location);

            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "attemptMobSpawning", "location=" + location);

            if (!serverLevel.noCollision(entityToSpawnType.getSpawnAABB(location.getX(), location.getY(), location.getZ()))) {
                if (stackedSpawner.isDebug())
                    Debug.debug("StackedBaseSpawner", "attemptMobSpawning", "Not enough space to spawn the entity.");
                if (failureReason.isEmpty())
                    failureReason = "Not enough space to spawn the entity.";
                continue;
            }

            if (handleCustomSpawnRules(serverLevel, blockPos, entityToSpawnType, stackedSpawner))
                continue;

            SpawnCondition failedCondition = plugin.getSystemManager().getFailedSpawnCondition(
                    demoEntity.getLivingEntity().getType(), location);

            if (failedCondition != null) {
                if (stackedSpawner.isDebug())
                    Debug.debug("StackedBaseSpawner", "attemptMobSpawning", "Cannot spawn due to " + failedCondition.getName());
                failureReason = "Cannot spawn entities due to " + failedCondition.getName() + " restriction.";
                continue;
            }

            PreSpawnerSpawnEvent event = new PreSpawnerSpawnEvent(location, CraftEntityType.minecraftToBukkit(entityToSpawnType),
                    new Location(serverLevel.getWorld(), blockPos.getX(), blockPos.getY(), blockPos.getZ()));
            if (!event.callEvent()) {
                if (stackedSpawner.isDebug())
                    Debug.debug("StackedBaseSpawner", "attemptMobSpawning", "PreSpawnerSpawnEvent was cancelled");
                if (event.shouldAbortSpawn())
                    return MobSpawnResult.ABORT_AND_RESET_DELAY;

                continue;
            }

            Entity bukkitEntity = generateEntity(serverLevel, location.getX(), location.getY(), location.getZ(), true);

            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "attemptMobSpawning", "bukkitEntity=" + bukkitEntity);

            if (bukkitEntity == null)
                return MobSpawnResult.ABORT_AND_RESET_DELAY;

            int amountToSpawn = spawnedEntities + amountPerEntity > spawnCount ? spawnCount - spawnedEntities : amountPerEntity;

            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "attemptMobSpawning", "amountToSpawn=" + amountToSpawn);

            if (handleEntitySpawn(serverLevel, blockPos, bukkitEntity, entityToSpawn, stackedSpawner,
                    amountToSpawn, particlesAmount <= this.spawnCount)) {
                spawnedEntities += amountPerEntity;
                particlesAmount++;
                hasSpawnedEntity = true;
            }
        }

        return hasSpawnedEntity ? MobSpawnResult.SUCCESS : MobSpawnResult.ABORT;
    }

    private void resetSpawnDelay(ServerLevel serverLevel, BlockPos blockPos) {
        if (this.maxSpawnDelay <= this.minSpawnDelay) {
            this.spawnDelay = this.minSpawnDelay;
        } else {
            this.spawnDelay = this.minSpawnDelay + serverLevel.getRandom().nextInt(this.maxSpawnDelay - this.minSpawnDelay);
        }

        // Set mob spawn data
        this.spawnPotentials.getRandom(serverLevel.getRandom()).ifPresent(weightedEntry ->
                this.setNextSpawnData(serverLevel, blockPos, weightedEntry));

        spawnedEntities = 0;
        failureReason = "";

        broadcastEvent(serverLevel, blockPos, 1);
    }

    private boolean handleEntitySpawn(ServerLevel serverLevel, BlockPos blockPos, Entity entity,
                                      CompoundTag entityToSpawn, WStackedSpawner stackedSpawner,
                                      int amountPerEntity, boolean spawnParticles) {
        if (stackedSpawner.isDebug())
            Debug.debug("StackedBaseSpawner", "handleEntitySpawn", "Trying to spawn entity" +
                    " (amountPerEntity=" + amountPerEntity + " spawnParticles=" + spawnParticles + ")");

        StackedEntity stackedEntity = null;

        org.bukkit.entity.Entity bukkitEntity = entity.getBukkitEntity();

        EntityStorage.setMetadata(bukkitEntity, EntityFlag.SPAWN_CAUSE, SpawnCause.SPAWNER);

        if (amountPerEntity > 1 || !stackedSpawner.isDefaultUpgrade()) {
            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "handleEntitySpawn", "Setting upgrade id for the entity to " + stackedSpawner.getUpgradeId());
            stackedEntity = WStackedEntity.of(bukkitEntity);
            ((WStackedEntity) stackedEntity).setUpgradeId(stackedSpawner.getUpgradeId());
            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "handleEntitySpawn", "Setting stack amount for the entity to " + amountPerEntity);
            stackedEntity.setStackAmount(amountPerEntity, true);
        }

        if (entity instanceof Mob mob) {
            if (entityToSpawn.size() == 1 && entityToSpawn.getString("id").isPresent()) {
                mob.finalizeSpawn(serverLevel, serverLevel.getCurrentDifficultyAt(mob.blockPosition()),
                        EntitySpawnReason.SPAWNER, null);
            }

            if (serverLevel.paperConfig().entities.spawning.spawnerMobs.nerf) {
                mob.aware = false;
            }

            entity.spawnedViaMobSpawner = true;
            entity.spawnReason = CreatureSpawnEvent.SpawnReason.SPAWNER;
        }

        if (CraftEventFactory.callSpawnerSpawnEvent(entity, blockPos).isCancelled()) {
            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "handleEntitySpawn", "SpawnerStackEvent was cancelled");

            Entity vehicle = entity.getVehicle();
            if (vehicle != null)
                vehicle.discard();

            for (Entity passenger : entity.getIndirectPassengers())
                passenger.discard();
        } else if (addEntity(serverLevel, entity)) {
            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "handleEntitySpawn", "Successfully added entity to the world");

            if (spawnParticles)
                serverLevel.levelEvent(2004, blockPos, 0);

            if (entity instanceof Mob mob)
                mob.spawnAnim();

            return true;
        }

        if (stackedSpawner.isDebug())
            Debug.debug("StackedBaseSpawner", "handleEntitySpawn", "Failed to add the entity to the world");

        if (stackedEntity != null)
            plugin.getSystemManager().removeStackObject(stackedEntity);

        EntityStorage.clearMetadata(bukkitEntity);

        return false;
    }

    private boolean addEntity(ServerLevel serverLevel, Entity entity) {
        entity.valid = false;

        if (serverLevel.tryAddFreshEntityWithPassengers(entity, CreatureSpawnEvent.SpawnReason.SPAWNER)) {
            entity.getPassengers().forEach(passenger -> addEntity(serverLevel, passenger));
            return true;
        }

        return false;
    }

    @Nullable
    private StackedEntity getTargetEntity(StackedSpawner stackedSpawner, StackedEntity demoEntity,
                                          List<StackedEntity> nearbyEntities) {
        if (!plugin.getSettings().entitiesStackingEnabled)
            return null;

        LivingEntity linkedEntity = stackedSpawner.getLinkedEntity();

        if (linkedEntity != null && linkedEntity.getType() == demoEntity.getType())
            return WStackedEntity.of(linkedEntity);

        return GeneralUtils.getClosest(stackedSpawner.getLocation(), nearbyEntities.stream()).orElse(null);
    }

    private void updateDemoEntity(ServerLevel serverLevel, BlockPos blockPos) {
        Entity demoEntity = generateEntity(serverLevel, blockPos.getX(), blockPos.getY(), blockPos.getZ(), false);

        if (demoEntity == null)
            return;

        demoEntity.remove(Entity.RemovalReason.DISCARDED);
        demoEntity.unsetRemoved();

        if (!EntityUtils.isStackable(demoEntity.getBukkitEntity())) {
            this.demoEntity = null;
            return;
        }

        this.demoEntity = (WStackedEntity) WStackedEntity.of(demoEntity.getBukkitEntity());
        this.demoEntity.setSpawnCause(SpawnCause.SPAWNER);
        this.demoEntity.setDemoEntity();
    }

    enum MobSpawnResult {

        SUCCESS,

        ABORT,

        ABORT_AND_RESET_DELAY

    }

    private static final Logger LOGGER = LogUtils.getLogger();

    // Same answer as Level#hasNearbyAlivePlayerThatAffectsSpawning, with the distance first: it rules out nearly every
    // player, and each spawner asks for all of them.
    private boolean hasNearbyPlayer(ServerLevel serverLevel, double x, double y, double z, double range) {
        double maxDistance = range < 0 ? Double.MAX_VALUE : range * range;
        for (Player player : serverLevel.players()) {
            if (player.distanceToSqr(x, y, z) < maxDistance && EntitySelector.PLAYER_AFFECTS_SPAWNING.test(player))
                return true;
        }
        return false;
    }

    private Pair<Optional<EntityType<?>>, CompoundTag> getEntityDataFromSpawnData(ServerLevel serverLevel, SpawnData spawnData) {
        CompoundTag compoundTag = spawnData.getEntityToSpawn();
        Optional<EntityType<?>> entityType;
        try (ProblemReporter.ScopedCollector scopedCollector = new ProblemReporter.ScopedCollector(this::toString, LOGGER)) {
            ValueInput valueInput = TagValueInput.create(scopedCollector, serverLevel.registryAccess(), compoundTag);
            entityType = EntityType.by(valueInput);
        }
        return new Pair<>(entityType, compoundTag);
    }

    private void readLocationFromCompoundTag(CompoundTag compoundTag, ServerLevel serverLevel, BlockPos blockPos, Location location) {
        RandomSource random = serverLevel.getRandom();

        Vec3 position = compoundTag.read("Pos", Vec3.CODEC).orElseGet(() -> new Vec3(
                blockPos.getX() + (random.nextDouble() - random.nextDouble()) * this.spawnRange + 0.5D,
                blockPos.getY() + random.nextInt(3) - 1,
                blockPos.getZ() + (random.nextDouble() - random.nextDouble()) * this.spawnRange + 0.5D
        ));

        location.setX(position.x);
        location.setY(position.y);
        location.setZ(position.z);
    }

    private boolean handleCustomSpawnRules(ServerLevel serverLevel, BlockPos blockPos, EntityType<?> entityType,
                                             WStackedSpawner stackedSpawner) {
        if (this.nextSpawnData.getCustomSpawnRules().isEmpty())
            return false;

        if (!entityType.getCategory().isFriendly() && serverLevel.getDifficulty() == Difficulty.PEACEFUL) {
            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "attemptMobSpawning", "Cannot spawn as PEACEFUL");
            this.failureReason = "Cannot spawn entities due to PEACEFUL_WORLD restriction.";
            return true;
        }

        SpawnData.CustomSpawnRules customSpawnRules = this.nextSpawnData.getCustomSpawnRules().get();
        if (!customSpawnRules.blockLightLimit().isValueInRange(serverLevel.getBrightness(LightLayer.BLOCK, blockPos)) ||
                !customSpawnRules.skyLightLimit().isValueInRange(serverLevel.getBrightness(LightLayer.SKY, blockPos))) {
            if (stackedSpawner.isDebug())
                Debug.debug("StackedBaseSpawner", "attemptMobSpawning", "Cannot spawn due to a custom spawn rule");
            this.failureReason = "Cannot spawn entities due to CustomSpawnRules restriction.";
            return true;
        }

        return false;
    }

    private Entity generateEntity(ServerLevel serverLevel, double x, double y, double z, boolean rotation) {
        CompoundTag entityCompound = getOrCreateNextSpawnData(serverLevel.getRandom()).getEntityToSpawn();
        try (ProblemReporter.ScopedCollector reporter = new ProblemReporter.ScopedCollector(this::toString, LOGGER)) {
            ValueInput input = TagValueInput.create(reporter, serverLevel.registryAccess(), entityCompound);
            return EntityType.loadEntityRecursive(input, serverLevel, EntitySpawnReason.SPAWNER, entity -> {
                entity.snapTo(x, y, z, rotation ? serverLevel.getRandom().nextFloat() * 360.0F : 0f, 0f);
                entity.valid = true;
                return entity;
            });
        }
    }

    private SpawnData getOrCreateNextSpawnData(RandomSource random) {
        if (this.nextSpawnData == null)
            this.nextSpawnData = this.spawnPotentials.getRandom(random).orElseGet(SpawnData::new);

        return this.nextSpawnData;
    }

}
