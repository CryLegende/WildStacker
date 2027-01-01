package com.bgsoftware.wildstacker.nms;

import com.bgsoftware.common.reflection.ReflectField;
import com.bgsoftware.common.reflection.ReflectMethod;
import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.api.enums.SpawnCause;
import com.bgsoftware.wildstacker.api.enums.StackCheckResult;
import com.bgsoftware.wildstacker.api.objects.StackedItem;
import com.bgsoftware.wildstacker.listeners.PickupItemListener;
import com.bgsoftware.wildstacker.nms.entity.IEntityWrapper;
import com.bgsoftware.wildstacker.nms.hologram.PacketItemDisplay;
import com.bgsoftware.wildstacker.objects.WStackedEntity;
import com.bgsoftware.wildstacker.objects.WStackedItem;
import com.bgsoftware.wildstacker.utils.entity.EntityUtils;
import com.bgsoftware.wildstacker.utils.entity.StackCheck;
import com.bgsoftware.wildstacker.nms.hologram.PacketHologram;
import com.bgsoftware.wildstacker.utils.holograms.Hologram;
import com.bgsoftware.wildstacker.utils.holograms.HologramStyle;
import com.bgsoftware.wildstacker.utils.holograms.PacketDisplay;
import com.bgsoftware.wildstacker.utils.legacy.EntityTypes;
import com.bgsoftware.wildstacker.utils.pair.Pair;
import com.bgsoftware.wildstacker.utils.threads.Executor;
import com.mojang.logging.LogUtils;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import java.util.function.Predicate;
import javax.annotation.Nullable;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NumericTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.contents.PlainTextContents;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.protocol.game.ClientboundTakeItemEntityPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerChunkCache;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.stats.Stats;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityReference;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.entity.projectile.hurtingprojectile.Fireball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantedItemInUse;
import net.minecraft.world.item.enchantment.EnchantmentEffectComponents;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueOutput;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.data.BlockData;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftAnimals;
import org.bukkit.craftbukkit.entity.CraftChicken;
import org.bukkit.craftbukkit.entity.CraftCow;
import org.bukkit.craftbukkit.entity.CraftEntity;
import org.bukkit.craftbukkit.entity.CraftExperienceOrb;
import org.bukkit.craftbukkit.entity.CraftHappyGhast;
import org.bukkit.craftbukkit.entity.CraftItem;
import org.bukkit.craftbukkit.entity.CraftLivingEntity;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.craftbukkit.entity.CraftSulfurCube;
import org.bukkit.craftbukkit.entity.CraftVillager;
import org.bukkit.craftbukkit.event.CraftEventFactory;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Animals;
import org.bukkit.entity.Enderman;
import org.bukkit.entity.Frog;
import org.bukkit.entity.Item;
import org.bukkit.entity.MushroomCow;
import org.bukkit.entity.Pig;
import org.bukkit.entity.Salmon;
import org.bukkit.entity.Vehicle;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.entity.ZombieNautilus;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityBreedEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityPotionEffectEvent;
import org.bukkit.event.entity.EntityResurrectEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.player.PlayerExpChangeEvent;
import org.bukkit.event.player.PlayerItemMendEvent;
import org.bukkit.inventory.EntityEquipment;
import org.slf4j.Logger;

public final class NMSEntities {

    private static final WildStackerPlugin plugin = WildStackerPlugin.getPlugin();

    private static final ReflectField<Integer> ENTITY_EXP = new ReflectField<>(Mob.class, int.class, Modifier.PROTECTED, 1);
    private static final ReflectField<Entity.RemovalReason> ENTITY_REMOVE_REASON = new ReflectField<>(Entity.class, Entity.RemovalReason.class, Modifier.PRIVATE, 1);
    private static final ReflectField<Boolean> LIVING_ENTITY_DEAD = new ReflectField<>(LivingEntity.class, boolean.class, "dead");
    private static final ReflectField<Boolean> LIVING_ENTITY_SKIP_DROP_EXPERIENCE = new ReflectField<>(LivingEntity.class, boolean.class, "skipDropExperience");
    private static final ReflectMethod<Void> MOB_PICK_UP_ITEM = new ReflectMethod<>(Mob.class, "pickUpItem", ServerLevel.class, ItemEntity.class);
    private static final ReflectMethod<SynchedEntityData.DataItem<?>> SYNCHED_ENTITY_DATA_GET_ITEM = new ReflectMethod<>(SynchedEntityData.class, "getItem", EntityDataAccessor.class);

    public <T extends org.bukkit.entity.Entity> T createEntity(Location location, Class<T> type,
                                                               SpawnCause spawnCause,
                                                               Predicate<org.bukkit.entity.Entity> beforeSpawnConsumer,
                                                               Consumer<org.bukkit.entity.Entity> afterSpawnConsumer) {
        CraftWorld world = (CraftWorld) location.getWorld();

        assert world != null;

        Entity nmsEntity = ((CraftEntity) world.createEntity(location, type)).getHandle();
        T bukkitEntity = (T) nmsEntity.getBukkitEntity();

        if (beforeSpawnConsumer != null && !beforeSpawnConsumer.test(bukkitEntity)) {
            return null;
        }

        world.addEntity(nmsEntity, spawnCause.toSpawnReason());

        if (EntityUtils.isStackable(bukkitEntity))
            WStackedEntity.of(bukkitEntity).setSpawnCause(spawnCause);

        if (afterSpawnConsumer != null) {
            afterSpawnConsumer.accept(bukkitEntity);
        }

        return type.cast(bukkitEntity);
    }

    public StackedItem createItem(Location location, org.bukkit.inventory.ItemStack itemStack, SpawnCause spawnCause, Consumer<StackedItem> itemConsumer) {
        CraftWorld craftWorld = (CraftWorld) location.getWorld();

        ItemEntity entityItem = new ItemEntity(craftWorld.getHandle(),
                location.getX(), location.getY(), location.getZ(),
                CraftItemStack.asNMSCopy(itemStack));

        entityItem.pickupDelay = 10;

        entityItem.canMobPickup = false;
        Executor.sync(() -> entityItem.canMobPickup = true, 20L);

        StackedItem stackedItem = WStackedItem.ofBypass((Item) entityItem.getBukkitEntity());

        itemConsumer.accept(stackedItem);

        craftWorld.addEntity(entityItem, spawnCause.toSpawnReason());

        return stackedItem;
    }

    public org.bukkit.entity.ExperienceOrb spawnExpOrb(Location location, SpawnCause spawnCause, int value) {
        return createEntity(location, org.bukkit.entity.ExperienceOrb.class, spawnCause, bukkitOrb -> {
            ExperienceOrb orb = ((CraftExperienceOrb) bukkitOrb).getHandle();
            orb.setValue(value);
            orb.spawnReason = org.bukkit.entity.ExperienceOrb.SpawnReason.ENTITY_DEATH;
            return true;
        }, null);
    }

    public Zombie spawnZombieVillager(org.bukkit.entity.Villager bukkitVillager) {
        ServerLevel serverLevel = ((CraftWorld) bukkitVillager.getWorld()).getHandle();

        Villager villager = ((CraftVillager) bukkitVillager).getHandle();
        ZombieVillager zombieVillager = net.minecraft.world.entity.EntityTypes.ZOMBIE_VILLAGER.create(
                serverLevel, EntitySpawnReason.CONVERSION);

        if (zombieVillager == null)
            return null;

        zombieVillager.copyPosition(villager);
        zombieVillager.setVillagerData(villager.getVillagerData());
        zombieVillager.setGossips(villager.getGossips());
        zombieVillager.setTradeOffers(villager.getOffers());
        zombieVillager.setVillagerXp(villager.getVillagerXp());
        zombieVillager.setBaby(villager.isBaby());
        zombieVillager.setNoAi(villager.isNoAi());

        if (villager.hasCustomName()) {
            zombieVillager.setCustomName(villager.getCustomName());
            zombieVillager.setCustomNameVisible(villager.isCustomNameVisible());
        }

        EntityTransformEvent entityTransformEvent = new EntityTransformEvent(bukkitVillager,
                Collections.singletonList(zombieVillager.getBukkitEntity()),
                EntityTransformEvent.TransformReason.INFECTION);
        Bukkit.getPluginManager().callEvent(entityTransformEvent);

        if (entityTransformEvent.isCancelled())
            return null;

        serverLevel.addFreshEntity(zombieVillager, CreatureSpawnEvent.SpawnReason.INFECTION);
        BlockPos blockPos = new BlockPos(villager.getBlockX(), villager.getBlockY(), villager.getBlockZ());
        serverLevel.levelEvent(null, 1026, blockPos, 0);

        return (Zombie) zombieVillager.getBukkitEntity();
    }

    public void setInLove(Animals bukkitAnimal, org.bukkit.entity.Player breeder, boolean inLove) {
        Animal animal = ((CraftAnimals) bukkitAnimal).getHandle();
        if (inLove) {
            ServerPlayer serverPlayer = ((CraftPlayer) breeder).getHandle();
            animal.setInLove(serverPlayer);
        } else {
            animal.resetLove();
        }
    }

    public boolean isInLove(Animals bukkitAnimal) {
        return ((CraftAnimals) bukkitAnimal).getHandle().isInLove();
    }

    public boolean isAnimalFood(Animals bukkitAnimal, org.bukkit.inventory.ItemStack itemStack) {
        return itemStack != null && ((CraftAnimals) bukkitAnimal).getHandle().isFood(CraftItemStack.asNMSCopy(itemStack));
    }

    public int getEntityExp(org.bukkit.entity.LivingEntity bukkitLivingEntity) {
        if (!Bukkit.isPrimaryThread())
            return -1;

        LivingEntity livingEntity = ((CraftLivingEntity) bukkitLivingEntity).getHandle();

        if (!(livingEntity instanceof Mob mob))
            return 0;

        int defaultEntityExp = ENTITY_EXP.get(mob);
        int exp = mob.getExpReward((ServerLevel) mob.level(), null);
        ENTITY_EXP.set(mob, defaultEntityExp);

        return exp;
    }

    public boolean canDropExp(org.bukkit.entity.LivingEntity bukkitLivingEntity) {
        LivingEntity livingEntity = ((CraftLivingEntity) bukkitLivingEntity).getHandle();
        ServerLevel serverLevel = (ServerLevel) ((CraftWorld) bukkitLivingEntity.getWorld()).getHandle();

        return livingEntity.lastHurtByPlayerMemoryTime > 0 && livingEntity.shouldDropExperience() &&
                serverLevel.getGameRules().get(GameRules.MOB_DROPS);
    }

    public void updateLastDamageTime(org.bukkit.entity.LivingEntity bukkitLivingEntity) {
        ((CraftLivingEntity) bukkitLivingEntity).getHandle().lastHurtByPlayerMemoryTime = 100;
    }

    public void setHealthDirectly(org.bukkit.entity.LivingEntity bukkitLivingEntity, double health, boolean preventUpdate) {
        LivingEntity livingEntity = ((CraftLivingEntity) bukkitLivingEntity).getHandle();
        SynchedEntityData entityData = livingEntity.getEntityData();
        livingEntity.setHealth((float) health);
        if (preventUpdate) {
            SynchedEntityData.DataItem<?> dataItem = SYNCHED_ENTITY_DATA_GET_ITEM.invoke(entityData, LivingEntity.DATA_HEALTH_ID);
            if (dataItem != null)
                dataItem.setDirty(false);
        } else {
            // We make sure health is marked dirty
            entityData.markDirty(LivingEntity.DATA_HEALTH_ID);
        }
    }

    public int getEggLayTime(org.bukkit.entity.Chicken bukkitChicken) {
        return ((CraftChicken) bukkitChicken).getHandle().eggTime;
    }

    public void setNerfedEntity(org.bukkit.entity.LivingEntity bukkitLivingEntity, boolean nerfed) {
        LivingEntity livingEntity = ((CraftLivingEntity) bukkitLivingEntity).getHandle();

        if (!(livingEntity instanceof Mob mob))
            return;

        mob.aware = !nerfed;
        mob.spawnedViaMobSpawner = nerfed;
    }

    public String getEndermanCarried(Enderman enderman) {
        BlockData carriedData = enderman.getCarriedBlock();
        return carriedData == null ? "AIR" : carriedData.getMaterial() + "";
    }

    public byte getMooshroomType(MushroomCow mushroomCow) {
        return (byte) mushroomCow.getVariant().ordinal();
    }

    public boolean doesStriderHaveSaddle(org.bukkit.entity.Entity bukkitStrider) {
        return ((org.bukkit.entity.Strider) bukkitStrider).hasSaddle();
    }

    public void removeStriderSaddle(org.bukkit.entity.Entity bukkitStrider) {
        ((org.bukkit.entity.Strider) bukkitStrider).setSaddle(false);
    }

    public void setTurtleEgg(org.bukkit.entity.Entity bukkitTurtle) {
        ((org.bukkit.entity.Turtle) bukkitTurtle).setHasEgg(true);
    }

    public Location getTurtleHome(org.bukkit.entity.Entity bukkitTurtle) {
        return ((org.bukkit.entity.Turtle) bukkitTurtle).getHome();
    }

    public boolean handleTotemOfUndying(org.bukkit.entity.LivingEntity bukkitLivingEntity) {
        LivingEntity livingEntity = ((CraftLivingEntity) bukkitLivingEntity).getHandle();

        ItemStack totemOfUndying = ItemStack.EMPTY;
        org.bukkit.inventory.EquipmentSlot equipmentSlot = org.bukkit.inventory.EquipmentSlot.HAND;

        for (InteractionHand interactionHand : InteractionHand.values()) {
            ItemStack handItem = livingEntity.getItemInHand(interactionHand);
            if (handItem.getItem() == Items.TOTEM_OF_UNDYING) {
                totemOfUndying = handItem;
                equipmentSlot = interactionHand == InteractionHand.MAIN_HAND ?
                        org.bukkit.inventory.EquipmentSlot.HAND : org.bukkit.inventory.EquipmentSlot.OFF_HAND;
                break;
            }
        }

        EntityResurrectEvent event = new EntityResurrectEvent(bukkitLivingEntity, equipmentSlot);
        event.setCancelled(totemOfUndying.isEmpty());
        Bukkit.getPluginManager().callEvent(event);

        if (event.isCancelled())
            return false;

        if (!totemOfUndying.isEmpty()) {
            totemOfUndying.shrink(1);

            if (livingEntity instanceof ServerPlayer serverPlayer) {
                serverPlayer.awardStat(Stats.ITEM_USED.get(Items.TOTEM_OF_UNDYING));
                CriteriaTriggers.USED_TOTEM.trigger(serverPlayer, totemOfUndying);
            }

            livingEntity.setHealth(1.0F);
            livingEntity.removeAllEffects(EntityPotionEffectEvent.Cause.TOTEM);
            livingEntity.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 900, 1), EntityPotionEffectEvent.Cause.TOTEM);
            livingEntity.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100, 1), EntityPotionEffectEvent.Cause.TOTEM);
            livingEntity.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 800, 0), EntityPotionEffectEvent.Cause.TOTEM);

            ServerLevel serverLevel = (ServerLevel) ((CraftWorld) bukkitLivingEntity.getWorld()).getHandle();

            serverLevel.broadcastEntityEvent(livingEntity, (byte) 35);
        }

        return true;
    }

    public void sendEntityDieEvent(org.bukkit.entity.LivingEntity bukkitLivingEntity, int unstackAmount) {
        LivingEntity livingEntity = ((CraftLivingEntity) bukkitLivingEntity).getHandle();

        if (unstackAmount > 1 && livingEntity instanceof Mob mob) {
            int defaultEntityExp = ENTITY_EXP.get(mob);
            try {
                ENTITY_EXP.set(mob, defaultEntityExp * unstackAmount);
                livingEntity.gameEvent(GameEvent.ENTITY_DIE);
            } finally {
                ENTITY_EXP.set(mob, defaultEntityExp);
            }
        } else {
            livingEntity.gameEvent(GameEvent.ENTITY_DIE);
        }

        // If the catalyst consumed the experience, don't also drop XP orbs for it.
        if (LIVING_ENTITY_SKIP_DROP_EXPERIENCE.isValid() && LIVING_ENTITY_SKIP_DROP_EXPERIENCE.get(livingEntity)) {
            LIVING_ENTITY_SKIP_DROP_EXPERIENCE.set(livingEntity, false);
        }
    }

    public boolean callEntityBreedEvent(org.bukkit.entity.LivingEntity child,
                                        org.bukkit.entity.LivingEntity mother,
                                        org.bukkit.entity.LivingEntity father,
                                        @Nullable org.bukkit.entity.LivingEntity breeder,
                                        @Nullable org.bukkit.inventory.ItemStack bredWith,
                                        int experience) {
        EntityBreedEvent entityBreedEvent = new EntityBreedEvent(child, mother, father, breeder, bredWith, experience);
        Bukkit.getPluginManager().callEvent(entityBreedEvent);
        return !entityBreedEvent.isCancelled();
    }

    public boolean checkEntityAttributes(org.bukkit.entity.Entity bukkitEntity, Map<String, Object> attributes) {
        Entity entity = ((CraftEntity) bukkitEntity).getHandle();

        CompoundTag entityCompound = getEntityCompoundTag(entity);

        for (Map.Entry<String, Object> attribute : attributes.entrySet()) {
            Tag tag = entityCompound.get(attribute.getKey());
            if (tag instanceof NumericTag numericTag) {
                if (!Objects.equals(attribute.getValue(), numericTag.box()))
                    return false;
            } else if (tag instanceof StringTag stringTag) {
                if (!Objects.equals(attribute.getValue(), stringTag.value()))
                    return false;
            } else {
                return false;
            }
        }

        return true;
    }

    public void awardKillScore(org.bukkit.entity.Player playerKiller,
                               org.bukkit.entity.Entity bukkitDamaged,
                               org.bukkit.entity.Entity directDamager) {
        ServerPlayer serverPlayer = ((CraftPlayer) playerKiller).getHandle();
        Entity damaged = ((CraftEntity) bukkitDamaged).getHandle();
        Entity damager = ((CraftEntity) directDamager).getHandle();

        awardKillScore(serverPlayer, damaged, damager);
    }

    public void awardCrossbowShot(org.bukkit.entity.Player player, org.bukkit.entity.LivingEntity unused,
                                  org.bukkit.inventory.ItemStack crossBowItem) {
        ServerPlayer serverPlayer = ((CraftPlayer) player).getHandle();
        ItemStack nmsCrossBowItem = CraftItemStack.asNMSCopy(crossBowItem);
        CriteriaTriggers.SHOT_CROSSBOW.trigger(serverPlayer, nmsCrossBowItem);
    }

    public void playDeathSound(org.bukkit.entity.LivingEntity bukkitLivingEntity) {
        LivingEntity livingEntity = ((CraftLivingEntity) bukkitLivingEntity).getHandle();
        SoundEvent deathSound = livingEntity.getDeathSound();
        if (deathSound != null)
            livingEntity.playSound(deathSound, livingEntity.getSoundVolume(), livingEntity.getVoicePitch());
    }

    public void playSpawnEffect(org.bukkit.entity.LivingEntity bukkitLivingEntity) {
        LivingEntity livingEntity = ((CraftLivingEntity) bukkitLivingEntity).getHandle();
        if (livingEntity instanceof Mob mob)
            mob.spawnAnim();
    }

    // Per thread: items are picked up on several region threads at once
    private static final ThreadLocal<boolean[]> PICKUP_RETRY = ThreadLocal.withInitial(() -> new boolean[1]);

    public boolean handleItemPickup(org.bukkit.entity.LivingEntity bukkitLivingEntity, StackedItem stackedItem, int remaining) {
        LivingEntity livingEntity = ((CraftLivingEntity) bukkitLivingEntity).getHandle();
        boolean isPlayerPickup = livingEntity instanceof Player;

        if (!isPlayerPickup && !(livingEntity instanceof Mob))
            return false;

        ItemEntity itemEntity = (ItemEntity) ((CraftItem) stackedItem.getItem()).getHandle();
        ServerLevel serverLevel = (ServerLevel) ((CraftWorld) bukkitLivingEntity.getWorld()).getHandle();

        int stackAmount = stackedItem.getStackAmount();
        int maxStackSize = itemEntity.getItem().getMaxStackSize();
        boolean retryPickup = false;

        ItemEntity pickupItem;
        if (stackAmount <= maxStackSize) {
            // If the stack size is not larger than vanilla, we can safely pickup the original item.
            pickupItem = itemEntity;
        } else {
            // In case the stack size is larger than vanilla's max stack size, we want to simulate pickup
            // of a max stack size item instead. In case it's a player picking up the item, we want the item to have
            // the real count.
            ItemStack itemStack = itemEntity.getItem().copy();

            if (isPlayerPickup || livingEntity instanceof Fox) {
                if (plugin.getSettings().itemsFixStackEnabled) {
                    itemStack.setCount(maxStackSize);
                    retryPickup = true;
                } else {
                    itemStack.setCount(stackAmount);
                }
            } else {
                itemStack.setCount(maxStackSize);
            }

            pickupItem = new ItemEntity(serverLevel, itemEntity.getX(), itemEntity.getY(), itemEntity.getZ(), itemStack);
        }

        int originalItemCount = pickupItem.getItem().getCount();
        int originalPickupDelay = itemEntity.pickupDelay;
        boolean isDifferentPickupItem = pickupItem != itemEntity;
        boolean actualItemDupe = originalItemCount != stackAmount;

        AtomicBoolean isEventCancelled = new AtomicBoolean(false);
        try {
            if (isDifferentPickupItem) itemEntity.setNeverPickUp();
            PickupItemListener.forEachHandlerList(handlerListWrapper -> {
                handlerListWrapper.setOriginal();
                handlerListWrapper.startTrackEvents();
            });
            if (isPlayerPickup) {
                pickupItem.playerTouch((Player) livingEntity);
            } else {
                MOB_PICK_UP_ITEM.invoke(livingEntity, serverLevel, pickupItem);
            }
        } finally {
            if (isDifferentPickupItem) itemEntity.pickupDelay = originalPickupDelay;
            PickupItemListener.forEachHandlerList(handlerListWrapper -> {
                handlerListWrapper.setNew();
                for (Event event : handlerListWrapper.endTrackEvents()) {
                    if (event instanceof Cancellable && ((Cancellable) event).isCancelled()) {
                        isEventCancelled.set(true);
                        break;
                    }
                }
            });
        }

        if (isEventCancelled.get()) {
            if (!pickupItem.isAlive()) {
                itemEntity.discard();
            }
            return true;
        }

        int pickupCount = originalItemCount - (pickupItem.isAlive() ? pickupItem.getItem().getCount() : 0);

        if (pickupCount > 0) {
            // A large stack is picked up one regular stack at a time: its name is only built once all of them are taken
            stackedItem.decreaseStackAmount(pickupCount, !retryPickup);
            if (retryPickup) {
                boolean firstPickup = !PICKUP_RETRY.get()[0];
                try {
                    PICKUP_RETRY.get()[0] = true;
                    handleItemPickup(bukkitLivingEntity, stackedItem, 0);
                } finally {
                    if (firstPickup)
                        PICKUP_RETRY.get()[0] = false;
                }
                if (firstPickup && itemEntity.isAlive() && stackedItem.getStackAmount() > 0)
                    stackedItem.updateName();
            } else {
                itemEntity.setDefaultPickUpDelay();
            }
        } else {
            return true;
        }

        if (!actualItemDupe && isDifferentPickupItem) {
            livingEntity.onItemPickup(itemEntity);

            int simulatedItemPickupCount = Math.min(pickupCount, maxStackSize);

            if (pickupCount < originalItemCount) {
                simulatePickupItemAnimation(livingEntity, pickupItem, simulatedItemPickupCount);
            } else {
                livingEntity.take(itemEntity, simulatedItemPickupCount);
            }

            if (!pickupItem.isAlive()) {
                itemEntity.discard();
            }
        }

        return true;
    }

    public void handleSweepingEdge(org.bukkit.entity.Player attacker, org.bukkit.inventory.ItemStack usedItem,
                                   org.bukkit.entity.LivingEntity bukkitLivingEntity, double damage) {
        LivingEntity livingEntity = ((CraftLivingEntity) bukkitLivingEntity).getHandle();
        ServerPlayer serverPlayer = ((CraftPlayer) attacker).getHandle();
        ServerLevel serverLevel = (ServerLevel) ((CraftWorld) attacker.getWorld()).getHandle();
        ItemStack itemStack = CraftItemStack.asNMSCopy(usedItem);

        // Making sure the player used a sword.
        if (!itemStack.is(ItemTags.SWORDS))
            return;

        List<LivingEntity> nearbyEntities = serverLevel.getEntitiesOfClass(LivingEntity.class,
                livingEntity.getBoundingBox().inflate(1.0D, 0.25D, 1.0D));

        float attackStrengthScale = serverPlayer.getAttackStrengthScale(0.5F);
        float baseSweepDamage = 1.0F +
                (float) serverPlayer.getAttributeValue(Attributes.SWEEPING_DAMAGE_RATIO) * (float) damage;

        for (LivingEntity nearby : nearbyEntities) {
            if (nearby != livingEntity && nearby != serverPlayer && !serverPlayer.skipAttackInteraction(nearby) &&
                    (!(nearby instanceof ArmorStand armorStand) || armorStand.isMarker()) &&
                    serverPlayer.distanceToSqr(nearby) < 9.0D) {
                DamageSource damageSource = nearby.damageSources().playerAttack(serverPlayer);
                float finalSweepDamage = EnchantmentHelper.modifyDamage(serverLevel, itemStack, nearby, damageSource, baseSweepDamage)
                        * attackStrengthScale;
                onSweepingEdgeDamage(nearby, damageSource, finalSweepDamage);
            }
        }
    }

    public void giveExp(org.bukkit.entity.Player bukkitPlayer, int amount) {
        ServerPlayer serverPlayer = ((CraftPlayer) bukkitPlayer).getHandle();
        ServerLevel serverLevel = (ServerLevel) ((CraftWorld) bukkitPlayer.getWorld()).getHandle();

        Pair<EquipmentSlot, ItemStack> mendingItemAndEquipmentSlot = getMendingItem(serverPlayer);

        EquipmentSlot equipmentSlot = mendingItemAndEquipmentSlot.getKey();
        ItemStack mendingItem = mendingItemAndEquipmentSlot.getValue();

        if (!mendingItem.isEmpty()) {
            ExperienceOrb experienceOrb = net.minecraft.world.entity.EntityTypes.EXPERIENCE_ORB.create(
                    serverLevel, EntitySpawnReason.COMMAND);
            experienceOrb.setValue(amount);

            experienceOrb.spawnReason = org.bukkit.entity.ExperienceOrb.SpawnReason.ENTITY_DEATH;

            experienceOrb.setPosRaw(serverPlayer.getX(), serverPlayer.getY(), serverPlayer.getZ());

            int possibleDurabilityFromXp = EnchantmentHelper.modifyDurabilityToRepairFromXp(serverLevel, mendingItem, amount);
            int repairAmount = Math.min(possibleDurabilityFromXp, mendingItem.getDamageValue());
            int consumedExperience = repairAmount > 0 ? repairAmount * amount / possibleDurabilityFromXp : possibleDurabilityFromXp;

            PlayerItemMendEvent event = CraftEventFactory.callPlayerItemMendEvent(serverPlayer, experienceOrb,
                    mendingItem, equipmentSlot, repairAmount, consumedExperience);
            repairAmount = event.getRepairAmount();

            experienceOrb.discard();

            if (!event.isCancelled()) {
                amount -= (repairAmount / 2);
                mendingItem.setDamageValue(mendingItem.getDamageValue() - repairAmount);
            }
        }

        if (amount > 0) {
            PlayerExpChangeEvent playerExpChangeEvent = new PlayerExpChangeEvent(bukkitPlayer, amount);
            Bukkit.getPluginManager().callEvent(playerExpChangeEvent);
            if (playerExpChangeEvent.getAmount() > 0)
                bukkitPlayer.giveExp(playerExpChangeEvent.getAmount());
        }
    }

    public void enterVehicle(org.bukkit.entity.Entity vehicle, org.bukkit.entity.Entity entity) {
        vehicle.addPassenger(entity);
    }

    public int getPassengersCount(Vehicle vehicle) {
        return (int) vehicle.getPassengers().stream().filter(entity -> !(entity instanceof Player)).count();
    }

    public String getCustomName(org.bukkit.entity.Entity bukkitEntity) {
        Entity entity = ((CraftEntity) bukkitEntity).getHandle();
        // Much more optimized way than Bukkit's method.
        Component component = entity.getCustomName();
        return component == null ? "" : component.getString();
    }

    // Stack names are rebuilt on every stacking pass. Bukkit's setCustomName parses the legacy text again each time and
    // the synched data then compares two equal component trees; one parsed component per text (shared, like vanilla
    // shares them) makes the unchanged name an identity check.
    private static final int NAME_COMPONENTS_MAX = 4096;
    private static final Map<String, Component> NAME_COMPONENTS = new java.util.concurrent.ConcurrentHashMap<>();

    private static Component parseText(String name) {
        return org.bukkit.craftbukkit.util.CraftChatMessage.fromStringOrNull(name);
    }

    public void setCustomName(org.bukkit.entity.Entity entity, String name) {
        if (name == null || name.isEmpty() || name.length() > 256 || !(entity instanceof CraftEntity)) {
            entity.setCustomName(name);
            return;
        }

        Component component = NAME_COMPONENTS.get(name);
        if (component == null) {
            component = parseName(name);
            if (component == null) {
                entity.setCustomName(name);
                return;
            }
            if (NAME_COMPONENTS.size() >= NAME_COMPONENTS_MAX)
                NAME_COMPONENTS.clear();
            NAME_COMPONENTS.put(name, component);
        }

        Entity handle = ((CraftEntity) entity).getHandle();
        if (handle.getCustomName() != component)
            handle.setCustomName(component);
    }

    public boolean isCustomNameVisible(org.bukkit.entity.Entity entity) {
        return entity.isCustomNameVisible();
    }

    public void setCustomNameVisible(org.bukkit.entity.Entity entity, boolean visible) {
        entity.setCustomNameVisible(visible);
    }

    public boolean isDroppedItem(Item item) {
        return ((CraftItem) item).getHandle() instanceof ItemEntity;
    }

    public IEntityWrapper wrapEntity(org.bukkit.entity.LivingEntity bukkitLivingEntity) {
        return new IEntityWrapper() {
            @Override
            public void setHealth(float health, boolean preventUpdate) {
                NMSEntities.this.setHealthDirectly(bukkitLivingEntity, health, preventUpdate);
            }

            @Override
            public void setRemoved(boolean removed) {
                LivingEntity livingEntity = ((CraftLivingEntity) bukkitLivingEntity).getHandle();
                ENTITY_REMOVE_REASON.set(livingEntity, removed ? Entity.RemovalReason.DISCARDED : null);
            }

            @Override
            public void setDead(boolean dead) {
                LivingEntity entity = ((CraftLivingEntity) bukkitLivingEntity).getHandle();
                LIVING_ENTITY_DEAD.set(entity, dead);
                entity.deathTime = 0;
            }
        };
    }

    public SpawnCause getEntitySpawnCause(org.bukkit.entity.LivingEntity livingEntity) {
        try {
            return SpawnCause.valueOf(livingEntity.getEntitySpawnReason());
        } catch (Throwable error) {
            return null;
        }
    }

    private static final ReflectMethod<Void> ENTITY_ADD_ADDITIONAL_SAVE_DATA = new ReflectMethod<>(
            Entity.class, "addAdditionalSaveData", ValueOutput.class);

    private static final Logger LOGGER = LogUtils.getLogger();

    public PacketDisplay createBarrelDisplay(Location blockLocation, org.bukkit.inventory.ItemStack barrelItem, int viewDistance) {
        return new PacketItemDisplay(blockLocation, barrelItem, viewDistance);
    }

    public org.bukkit.block.Block getAimedBlock(org.bukkit.entity.Player player, Location location, int distance) {
        Location eye = location.clone().add(0, player.getEyeHeight(), 0);
        org.bukkit.util.RayTraceResult hit = location.getWorld().rayTraceBlocks(eye, eye.getDirection(), distance,
                org.bukkit.FluidCollisionMode.NEVER, true);
        return hit == null ? null : hit.getHitBlock();
    }

    public Hologram createPacketHologram(Location location,
                                                                                   HologramStyle style,
                                                                                   float maxWidth) {
        return new PacketHologram(location, style, maxWidth, null);
    }

    public Hologram createPlayerHologram(Location location,
                                                                                   HologramStyle style,
                                                                                   org.bukkit.entity.Player owner) {
        return new PacketHologram(location, style, 0F, owner);
    }

    public void setKiller(org.bukkit.entity.LivingEntity bukkitLivingEntity, org.bukkit.entity.Player killer) {
        LivingEntity livingEntity = ((CraftLivingEntity) bukkitLivingEntity).getHandle();
        livingEntity.lastHurtByPlayer = killer == null ? null : EntityReference.of(((CraftPlayer) killer).getHandle());
    }

    public StackCheckResult areSimilar(EntityTypes entityType, org.bukkit.entity.LivingEntity en1, org.bukkit.entity.LivingEntity en2) {
        if (StackCheck.CHICKEN_TYPE.isEnabled() && StackCheck.CHICKEN_TYPE.isTypeAllowed(entityType)) {
            if (((org.bukkit.entity.Chicken) en1).getVariant() != ((org.bukkit.entity.Chicken) en2).getVariant())
                return StackCheckResult.CHICKEN_TYPE;
        }

        if (StackCheck.COW_TYPE.isEnabled() && StackCheck.COW_TYPE.isTypeAllowed(entityType)) {
            if (((CraftCow) en1).getVariant() != ((CraftCow) en2).getVariant())
                return StackCheckResult.COW_TYPE;
        }

        if (StackCheck.FROG_TOUNGE_TARGET.isEnabled() && StackCheck.FROG_TOUNGE_TARGET.isTypeAllowed(entityType)) {
            if (!Objects.equals(((Frog) en1).getTongueTarget(), ((Frog) en2).getTongueTarget()))
                return StackCheckResult.FROG_TOUNGE_TARGET;
        }

        if (StackCheck.FROG_TYPE.isEnabled() && StackCheck.FROG_TYPE.isTypeAllowed(entityType)) {
            if (((Frog) en1).getVariant() != ((Frog) en2).getVariant())
                return StackCheckResult.FROG_TYPE;
        }

        if (StackCheck.HAPPY_GHAST_SADDLE.isEnabled() && StackCheck.HAPPY_GHAST_SADDLE.isTypeAllowed(entityType)) {
            if (((CraftHappyGhast) en1).getHandle().isWearingBodyArmor() != ((CraftHappyGhast) en2).getHandle().isWearingBodyArmor())
                return StackCheckResult.HAPPY_GHAST_SADDLE;
        }

        if (StackCheck.PIG_TYPE.isEnabled() && StackCheck.PIG_TYPE.isTypeAllowed(entityType)) {
            if (((Pig) en1).getVariant() != ((Pig) en2).getVariant())
                return StackCheckResult.PIG_TYPE;
        }

        if (StackCheck.SALMON_SIZE.isEnabled() && StackCheck.SALMON_SIZE.isTypeAllowed(entityType)) {
            if (((Salmon) en1).getVariant() != ((Salmon) en2).getVariant())
                return StackCheckResult.SALMON_SIZE;
        }

        if (StackCheck.WOLF_TYPE.isEnabled() && StackCheck.WOLF_TYPE.isTypeAllowed(entityType)) {
            if (((Wolf) en1).getVariant() != ((Wolf) en2).getVariant())
                return StackCheckResult.WOLF_TYPE;
        }

        if (StackCheck.ZOMBIE_NAUTILUS_TYPE.isEnabled() && StackCheck.ZOMBIE_NAUTILUS_TYPE.isTypeAllowed(entityType)) {
            if (((ZombieNautilus) en1).getVariant() != ((ZombieNautilus) en2).getVariant())
                return StackCheckResult.ZOMBIE_NAUTILUS_TYPE;
        }

        if (StackCheck.SULFUR_CUBE_BLOCK.isEnabled() && StackCheck.SULFUR_CUBE_BLOCK.isTypeAllowed(entityType)) {
            ItemStack firstBodyItem = ((CraftSulfurCube) en1).getHandle().getBodyArmorItem();
            ItemStack secondBodyItem = ((CraftSulfurCube) en2).getHandle().getBodyArmorItem();
            if (!ItemStack.isSameItemSameComponents(firstBodyItem, secondBodyItem))
                return StackCheckResult.SULFUR_CUBE_BLOCK;
        }

        return StackCheckResult.SUCCESS;
    }

    private CompoundTag getEntityCompoundTag(Entity entity) {
        try (ProblemReporter.ScopedCollector scopedCollector = new ProblemReporter.ScopedCollector(entity.problemPath(), LOGGER)) {
            TagValueOutput tagValueOutput = TagValueOutput.createWithContext(scopedCollector, entity.registryAccess());
            ENTITY_ADD_ADDITIONAL_SAVE_DATA.invoke(entity, tagValueOutput);
            return tagValueOutput.buildResult();
        }
    }

    private void awardKillScore(ServerPlayer serverPlayer, Entity damaged, Entity damager) {
        DamageSource damageSource;

        if (damager instanceof Player player) {
            damageSource = damaged.damageSources().playerAttack(player);
        } else if (damager instanceof ThrownTrident thrownTrident) {
            damageSource = damaged.damageSources().trident(damager, thrownTrident.getOwner());
        } else if (damager instanceof AbstractArrow abstractArrow) {
            damageSource = damaged.damageSources().arrow(abstractArrow, abstractArrow.getOwner());
        } else if (damager instanceof Fireball fireball) {
            damageSource = damaged.damageSources().fireball(fireball, fireball.getOwner());
        } else if (damager instanceof LivingEntity livingEntity) {
            damageSource = damaged.damageSources().mobAttack(livingEntity);
        } else {
            return;
        }

        serverPlayer.awardKillScore(damaged, damageSource);
    }

    private void simulatePickupItemAnimation(LivingEntity livingEntity, ItemEntity itemEntity, int simulatedItemPickupCount) {
        ItemEntity simulatedEntityItemPickup = new ItemEntity(itemEntity.level(),
                itemEntity.getX(), itemEntity.getY(), itemEntity.getZ(),
                itemEntity.getItem().copyWithCount(simulatedItemPickupCount));

        List<SynchedEntityData.DataValue<?>> entityData = simulatedEntityItemPickup.getEntityData().packDirty();

        ServerChunkCache serverChunkCache = ((ServerLevel) simulatedEntityItemPickup.level()).getChunkSource();
        serverChunkCache.sendToTrackingPlayersAndSelf(livingEntity, getAddEntityPacketForEntity(simulatedEntityItemPickup));
        if (entityData != null) {
            serverChunkCache.sendToTrackingPlayersAndSelf(livingEntity, new ClientboundSetEntityDataPacket(
                    simulatedEntityItemPickup.getId(), entityData));
        }
        serverChunkCache.sendToTrackingPlayersAndSelf(livingEntity, new ClientboundTakeItemEntityPacket(
                simulatedEntityItemPickup.getId(), livingEntity.getId(), simulatedItemPickupCount));
        serverChunkCache.sendToTrackingPlayersAndSelf(livingEntity, new ClientboundRemoveEntitiesPacket(
                simulatedEntityItemPickup.getId()));
    }

    private void onSweepingEdgeDamage(LivingEntity entity, DamageSource damageSource, float sweepDamage) {
        entity.lastDamageCancelled = false;
        damageSource = damageSource.knownCause(EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK);
        entity.hurtServer((ServerLevel) entity.level(), damageSource, sweepDamage);
    }

    private Pair<EquipmentSlot, ItemStack> getMendingItem(ServerPlayer serverPlayer) {
        EnchantedItemInUse enchantedItemInUse = EnchantmentHelper.getRandomItemWith(
                        EnchantmentEffectComponents.REPAIR_WITH_XP, serverPlayer, ItemStack::isDamaged)
                .orElse(null);

        ItemStack mendingItem = enchantedItemInUse == null ? ItemStack.EMPTY : enchantedItemInUse.itemStack();
        EquipmentSlot equipmentSlot = enchantedItemInUse == null ? EquipmentSlot.MAINHAND : enchantedItemInUse.inSlot();
        return new Pair<>(equipmentSlot, mendingItem);
    }

    public EntityDeathEvent createDeathEvent(org.bukkit.entity.LivingEntity livingEntity,
                                             List<org.bukkit.inventory.ItemStack> drops, int droppedExp,
                                             EntityDamageEvent lastDamage) {
        return new EntityDeathEvent(livingEntity, lastDamage.getDamageSource(), drops, droppedExp);
    }

    public Optional<org.bukkit.inventory.ItemStack> getBodyItem(org.bukkit.entity.Entity entity) {
        EntityEquipment entityEquipment = ((org.bukkit.entity.LivingEntity) entity).getEquipment();
        org.bukkit.inventory.ItemStack bodyItem = entityEquipment == null ? null :
                entityEquipment.getItem(org.bukkit.inventory.EquipmentSlot.BODY);
        return bodyItem == null || bodyItem.getType().isAir() ? Optional.empty() : Optional.of(bodyItem);
    }

    public void setBodyItem(org.bukkit.entity.Entity entity, @Nullable org.bukkit.inventory.ItemStack itemStack) {
        EntityEquipment entityEquipment = ((org.bukkit.entity.LivingEntity) entity).getEquipment();
        if (entityEquipment != null)
            entityEquipment.setItem(org.bukkit.inventory.EquipmentSlot.BODY, itemStack);
    }

    private static ClientboundAddEntityPacket getAddEntityPacketForEntity(Entity entity) {
        BlockPos blockPos = new BlockPos(entity.getBlockX(), entity.getBlockY(), entity.getBlockZ());
        return new ClientboundAddEntityPacket(entity, 0, blockPos);
    }


    // Stack names only differ by their amount, and each new amount was a new text to parse. The text is parsed once with
    // a mark in place of its first number, then each name puts its number back.
    private static final char NUMBER_MARK = '\uE000';
    private static final int NAME_SHAPES_MAX = 4096;
    private static final Map<String, Component> NAME_SHAPES = new ConcurrentHashMap<>();

    private Component parseName(String name) {
        int start = -1, end = -1;
        for (int i = 0; i < name.length(); i++) {
            char c = name.charAt(i);
            if (c == '\u00A7' && i + 1 < name.length() && name.charAt(i + 1) != c) {
                i++; // the character after it is a color
            } else if (c >= '0' && c <= '9') {
                start = i;
                for (end = i + 1; end < name.length() && name.charAt(end) >= '0' && name.charAt(end) <= '9'; )
                    end++;
                break;
            }
        }

        // With a dot or a slash, the number may be a part of a link
        if (start < 0 || name.indexOf('.') >= 0 || name.indexOf('/') >= 0 || name.indexOf(NUMBER_MARK) >= 0)
            return parseText(name);

        String shape = name.substring(0, start) + NUMBER_MARK + name.substring(end);
        Component parsedShape = NAME_SHAPES.get(shape);
        if (parsedShape == null) {
            parsedShape = parseText(shape);
            if (parsedShape == null)
                return null;
            if (NAME_SHAPES.size() >= NAME_SHAPES_MAX)
                NAME_SHAPES.clear();
            NAME_SHAPES.put(shape, parsedShape);
        }

        MutableComponent component = Component.empty().setStyle(parsedShape.getStyle());
        for (Component part : parsedShape.getSiblings()) {
            if (part.getContents() instanceof PlainTextContents contents && contents.text().indexOf(NUMBER_MARK) >= 0) {
                component.append(Component.literal(contents.text().replace(String.valueOf(NUMBER_MARK),
                        name.substring(start, end))).setStyle(part.getStyle()));
            } else {
                component.append(part);
            }
        }
        return component;
    }

}
