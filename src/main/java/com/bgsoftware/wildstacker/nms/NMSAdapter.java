package com.bgsoftware.wildstacker.nms;

import com.bgsoftware.common.reflection.ReflectMethod;
import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.api.enums.SpawnCause;
import com.bgsoftware.wildstacker.api.objects.StackedEntity;
import com.bgsoftware.wildstacker.api.objects.StackedItem;
import com.bgsoftware.wildstacker.objects.WStackedEntity;
import com.google.common.collect.HashMultimap;
import com.google.common.collect.Multimap;
import com.mojang.authlib.properties.Property;
import com.mojang.authlib.properties.PropertyMap;
import com.mojang.datafixers.util.Either;
import com.mojang.logging.LogUtils;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutput;
import java.io.DataOutputStream;
import java.math.BigInteger;
import java.util.Optional;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.RegistryOps;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.cubemob.SulfurCube;
import net.minecraft.world.entity.player.PlayerSkin;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.level.storage.TagValueOutput;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import org.bukkit.ExplosionResult;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.craftbukkit.entity.CraftLivingEntity;
import org.bukkit.craftbukkit.entity.CraftSulfurCube;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.craftbukkit.legacy.CraftLegacy;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.OminousBottleMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.slf4j.Logger;

public final class NMSAdapter {

    private static final String[] ENTITY_NBT_TAGS_TO_REMOVE = new String[]{
            "SaddleItem", "Saddle", "ArmorItem", "ArmorItems", "HandItems",
            "Items", "ChestedHorse", "DecorItem", "Leash", "leash", "equipment"
    };

    private static final WildStackerPlugin plugin = WildStackerPlugin.getPlugin();

    private static final NamespacedKey STACK_AMOUNT = new NamespacedKey(plugin, "stackAmount");
    private static final NamespacedKey SPAWN_CAUSE = new NamespacedKey(plugin, "spawnCause");
    private static final NamespacedKey NAME_TAG = new NamespacedKey(plugin, "nameTag");
    private static final NamespacedKey UPGRADE = new NamespacedKey(plugin, "upgrade");

    public void loadLegacy() {
        // Load legacy by accessing the CraftLegacy class.
        CraftLegacy.fromLegacy(Material.ACACIA_BOAT);
    }

    public boolean shouldArmorBeDamaged(org.bukkit.inventory.ItemStack bukkitItem) {
        return bukkitItem != null && CraftItemStack.unwrap(bukkitItem).isDamageableItem();
    }

    public boolean isUnbreakable(org.bukkit.inventory.ItemStack itemStack) {
        return CraftItemStack.unwrap(itemStack).has(DataComponents.UNBREAKABLE);
    }

    public org.bukkit.inventory.ItemStack getPlayerSkull(org.bukkit.inventory.ItemStack bukkitItem, String texture) {
        ItemStack itemStack = CraftItemStack.asNMSCopy(bukkitItem);
        setTextureForItem(itemStack, texture);
        return CraftItemStack.asBukkitMirror(itemStack);
    }

    public void updateEntity(org.bukkit.entity.LivingEntity sourceBukkit, org.bukkit.entity.LivingEntity targetBukkit) {
        LivingEntity source = ((CraftLivingEntity) sourceBukkit).getHandle();
        LivingEntity target = ((CraftLivingEntity) targetBukkit).getHandle();

        CompoundTag compoundTag = addAdditionalSaveData(source);

        compoundTag.putFloat("Health", source.getMaxHealth());

        if (targetBukkit instanceof Zombie) {
            //noinspection deprecation
            ((Zombie) targetBukkit).setBaby(compoundTag.getBooleanOr("IsBaby", false));
        }

        for (String key : ENTITY_NBT_TAGS_TO_REMOVE)
            compoundTag.remove(key);

        readAdditionalSaveData(target, compoundTag);
    }


    public String serialize(org.bukkit.inventory.ItemStack bukkitItem) {
        ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
        DataOutput dataOutput = new DataOutputStream(outputStream);

        ItemStack itemStack = CraftItemStack.asNMSCopy(bukkitItem);
        CompoundTag compoundTag = saveItemStack(itemStack);

        try {
            NbtIo.write(compoundTag, dataOutput);
        } catch (Exception ex) {
            return null;
        }

        return new BigInteger(1, outputStream.toByteArray()).toString(32);
    }

    public org.bukkit.inventory.ItemStack deserialize(String serialized) {
        ByteArrayInputStream inputStream = new ByteArrayInputStream(new BigInteger(serialized, 32).toByteArray());

        try {
            CompoundTag compoundTag = NbtIo.read(new DataInputStream(inputStream));
            ItemStack itemStack = parseItemStack(compoundTag);
            return CraftItemStack.asBukkitMirror(itemStack);
        } catch (Exception ex) {
            return null;
        }
    }

    public org.bukkit.inventory.ItemStack setTag(org.bukkit.inventory.ItemStack bukkitItem, String key, Object value) {
        ItemStack itemStack = CraftItemStack.asNMSCopy(bukkitItem);
        setTagInternal(itemStack, key, value);
        return CraftItemStack.asBukkitMirror(itemStack);
    }

    public <T> T getTag(org.bukkit.inventory.ItemStack bukkitItem, String key, Class<T> valueType, Object def) {
        // Only read: the item itself, not a copy of it
        ItemStack itemStack = CraftItemStack.unwrap(bukkitItem);

        if (itemStack.isEmpty())
            return valueType.cast(def);

        return getTagInternal(itemStack, key, valueType, def);
    }

    public void saveEntity(StackedEntity stackedEntity) {
        org.bukkit.entity.LivingEntity livingEntity = stackedEntity.getLivingEntity();
        PersistentDataContainer dataContainer = livingEntity.getPersistentDataContainer();

        dataContainer.set(STACK_AMOUNT, PersistentDataType.INTEGER, stackedEntity.getStackAmount());
        dataContainer.set(SPAWN_CAUSE, PersistentDataType.STRING, stackedEntity.getSpawnCause().name());

        if (stackedEntity.hasNameTag())
            dataContainer.set(NAME_TAG, PersistentDataType.BYTE, (byte) 1);

        int upgradeId = ((WStackedEntity) stackedEntity).getUpgradeId();
        if (upgradeId != 0)
            dataContainer.set(UPGRADE, PersistentDataType.INTEGER, upgradeId);
    }

    public void loadEntity(StackedEntity stackedEntity) {
        org.bukkit.entity.LivingEntity livingEntity = stackedEntity.getLivingEntity();
        PersistentDataContainer dataContainer = livingEntity.getPersistentDataContainer();

        if (dataContainer.has(STACK_AMOUNT, PersistentDataType.INTEGER)) {
            try {
                Integer stackAmount = dataContainer.get(STACK_AMOUNT, PersistentDataType.INTEGER);
                stackedEntity.setStackAmount(stackAmount, false);

                String spawnCause = dataContainer.get(SPAWN_CAUSE, PersistentDataType.STRING);
                if (spawnCause != null)
                    stackedEntity.setSpawnCause(SpawnCause.valueOf(spawnCause));

                if (dataContainer.has(NAME_TAG, PersistentDataType.BYTE))
                    ((WStackedEntity) stackedEntity).setNameTag();

                Integer upgradeId = dataContainer.get(UPGRADE, PersistentDataType.INTEGER);
                if (upgradeId != null && upgradeId > 0)
                    ((WStackedEntity) stackedEntity).setUpgradeId(upgradeId);
            } catch (Exception ignored) {
            }
        }
    }

    public void saveItem(StackedItem stackedItem) {
        org.bukkit.entity.Item item = stackedItem.getItem();
        PersistentDataContainer dataContainer = item.getPersistentDataContainer();
        dataContainer.set(STACK_AMOUNT, PersistentDataType.INTEGER, stackedItem.getStackAmount());
    }

    public void loadItem(StackedItem stackedItem) {
        org.bukkit.entity.Item item = stackedItem.getItem();
        PersistentDataContainer dataContainer = item.getPersistentDataContainer();
        if (dataContainer.has(STACK_AMOUNT, PersistentDataType.INTEGER)) {
            Integer stackAmount = dataContainer.get(STACK_AMOUNT, PersistentDataType.INTEGER);
            stackedItem.setStackAmount(stackAmount, false);
        }
    }

    private static final ReflectMethod<Void> ENTITY_ADD_ADDITIONAL_SAVE_DATA = new ReflectMethod<>(
            Entity.class, "addAdditionalSaveData", ValueOutput.class);
    private static final ReflectMethod<Void> ENTITY_READ_ADDITIONAL_SAVE_DATA = new ReflectMethod<>(
            Entity.class, "readAdditionalSaveData", ValueInput.class);

    private static final Logger LOGGER = LogUtils.getLogger();

    private ConversionObjets conversionSpawners;

    private void setTextureForItem(ItemStack itemStack, String texture) {
        Multimap<String, Property> properties = HashMultimap.create();
        properties.put("textures", new Property("textures", texture));

        ResolvableProfile.Partial partialProfile = new ResolvableProfile.Partial(
                Optional.empty(), Optional.empty(), new PropertyMap(properties));
        ResolvableProfile resolvableProfile = new ResolvableProfile.Static(Either.right(partialProfile), PlayerSkin.Patch.EMPTY);

        itemStack.set(DataComponents.PROFILE, resolvableProfile);
    }

    private CompoundTag addAdditionalSaveData(LivingEntity livingEntity) {
        try (ProblemReporter.ScopedCollector scopedCollector = new ProblemReporter.ScopedCollector(livingEntity.problemPath(), LOGGER)) {
            TagValueOutput tagValueOutput = TagValueOutput.createWithContext(scopedCollector, livingEntity.registryAccess());
            ENTITY_ADD_ADDITIONAL_SAVE_DATA.invoke(livingEntity, tagValueOutput);
            return tagValueOutput.buildResult();
        }
    }

    private void readAdditionalSaveData(LivingEntity livingEntity, CompoundTag compoundTag) {
        try (ProblemReporter.ScopedCollector scopedCollector = new ProblemReporter.ScopedCollector(livingEntity.problemPath(), LOGGER)) {
            ValueInput valueInput = TagValueInput.create(scopedCollector, livingEntity.registryAccess(), compoundTag);
            ENTITY_READ_ADDITIONAL_SAVE_DATA.invoke(livingEntity, valueInput);
        }
    }

    private CompoundTag saveItemStack(ItemStack itemStack) {
        RegistryOps<Tag> context = MinecraftServer.getServer().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        return (CompoundTag) ItemStack.CODEC.encodeStart(context, itemStack).getOrThrow();
    }

    private ItemStack parseItemStack(CompoundTag compoundTag) {
        RegistryOps<Tag> context = MinecraftServer.getServer().registryAccess().createSerializationContext(NbtOps.INSTANCE);
        return ItemStack.CODEC.parse(context, compoundTag)
                .resultOrPartial((itemId) -> LOGGER.error("Tried to load invalid item: '{}'", itemId))
                .orElseThrow();
    }

    private void setTagInternal(ItemStack itemStack, String key, Object value) {
        CustomData customData = itemStack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
        customData = customData.update(compoundTag -> {
            if (value instanceof Boolean)
                compoundTag.putBoolean(key, (boolean) value);
            else if (value instanceof Integer)
                compoundTag.putInt(key, (int) value);
            else if (value instanceof String)
                compoundTag.putString(key, (String) value);
            else if (value instanceof Double)
                compoundTag.putDouble(key, (double) value);
            else if (value instanceof Short)
                compoundTag.putShort(key, (short) value);
            else if (value instanceof Byte)
                compoundTag.putByte(key, (byte) value);
            else if (value instanceof Float)
                compoundTag.putFloat(key, (float) value);
            else if (value instanceof Long)
                compoundTag.putLong(key, (long) value);
        });

        itemStack.set(DataComponents.CUSTOM_DATA, customData);
    }

    private <T> T getTagInternal(ItemStack itemStack, String key, Class<T> valueType, Object def) {
        CustomData customData = itemStack.get(DataComponents.CUSTOM_DATA);
        CompoundTag compoundTag = customData == null ? null : customData.getUnsafe();

        if (compoundTag == null || !compoundTag.contains(key))
            return valueType.cast(def);
        else if (valueType.equals(Boolean.class))
            return valueType.cast(compoundTag.getBooleanOr(key, false));
        else if (valueType.equals(Integer.class))
            return valueType.cast(compoundTag.getIntOr(key, 0));
        else if (valueType.equals(String.class))
            return valueType.cast(compoundTag.getStringOr(key, ""));
        else if (valueType.equals(Double.class))
            return valueType.cast(compoundTag.getDoubleOr(key, 0D));
        else if (valueType.equals(Short.class))
            return valueType.cast(compoundTag.getShortOr(key, (short) 0));
        else if (valueType.equals(Byte.class))
            return valueType.cast(compoundTag.getByteOr(key, (byte) 0));
        else if (valueType.equals(Float.class))
            return valueType.cast(compoundTag.getFloatOr(key, 0f));
        else if (valueType.equals(Long.class))
            return valueType.cast(compoundTag.getLongOr(key, 0L));

        throw new IllegalArgumentException("Cannot find nbt class type: " + valueType);
    }

    public void makeItemGlow(ItemMeta itemMeta) {
        itemMeta.setEnchantmentGlintOverride(true);
    }

    public void setOminousBottleAmplifier(ItemMeta itemMeta, int amplifier) {
        if (!(itemMeta instanceof OminousBottleMeta ominousBottleMeta))
            return;

        ominousBottleMeta.setAmplifier(amplifier);
    }

    public org.bukkit.inventory.ItemStack createSulfurCubeBucketItem(org.bukkit.entity.Entity bukkitSulfurCube) {
        SulfurCube sulfurCube = ((CraftSulfurCube) bukkitSulfurCube).getHandle();
        ItemStack bucketItem = sulfurCube.getBucketItemStack();
        sulfurCube.saveToBucketTag(bucketItem);
        return CraftItemStack.asBukkitMirror(bucketItem);
    }

    public void startSpawnerItemConversion(org.bukkit.plugin.Plugin plugin) {
        if (conversionSpawners == null)
            conversionSpawners = ConversionSpawners.demarrer(plugin);
    }

    public void stopSpawnerItemConversion() {
        if (conversionSpawners != null) {
            conversionSpawners.arreter();
            conversionSpawners = null;
        }
    }

    public boolean isSoftExplosion(EntityExplodeEvent event) {
        return event.getExplosionResult() == ExplosionResult.TRIGGER_BLOCK;
    }

}
