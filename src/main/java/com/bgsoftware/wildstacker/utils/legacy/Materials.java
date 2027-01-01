package com.bgsoftware.wildstacker.utils.legacy;

import org.bukkit.DyeColor;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;
import org.bukkit.inventory.ItemStack;

import javax.annotation.Nullable;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.function.Predicate;

/**
 * Groups of materials, read from their names so new ones are found by themselves.
 */
public final class Materials {

    private static final EnumSet<Material> SPAWN_EGGS = select(name -> name.endsWith("_SPAWN_EGG"));
    private static final EnumSet<Material> WOOLS = select(name -> name.endsWith("_WOOL"));
    private static final EnumSet<Material> SHULKER_BOXES = select(name -> name.endsWith("SHULKER_BOX"));
    private static final EnumSet<Material> PICKAXES = select(name -> name.endsWith("_PICKAXE"));
    private static final EnumSet<Material> SWORDS = select(name -> name.endsWith("_SWORD"));
    private static final EnumSet<Material> TOOLS = select(name -> name.endsWith("_SHOVEL") ||
            name.endsWith("_PICKAXE") || name.endsWith("_AXE"));
    private static final EnumSet<Material> FISH_BUCKETS = EnumSet.of(Material.COD_BUCKET, Material.PUFFERFISH_BUCKET,
            Material.SALMON_BUCKET, Material.TROPICAL_FISH_BUCKET);
    private static final EnumSet<Material> CHICKEN_EGGS = EnumSet.of(Material.EGG, Material.BLUE_EGG, Material.BROWN_EGG);

    private static final EnumMap<DyeColor, Material> WOOL_BY_COLOR = new EnumMap<>(DyeColor.class);
    private static final EnumMap<EntityType, Material> SPAWN_EGG_BY_ENTITY = new EnumMap<>(EntityType.class);
    private static final EnumMap<Material, EntityTypes> ENTITY_BY_SPAWN_EGG = new EnumMap<>(Material.class);

    static {
        for (DyeColor dyeColor : DyeColor.values())
            WOOL_BY_COLOR.put(dyeColor, Material.valueOf(dyeColor.name() + "_WOOL"));

        for (EntityType entityType : EntityType.values()) {
            Material spawnEgg = Material.getMaterial(entityType.name() + "_SPAWN_EGG");
            if (spawnEgg != null)
                SPAWN_EGG_BY_ENTITY.put(entityType, spawnEgg);
        }

        for (Material spawnEgg : SPAWN_EGGS) {
            try {
                ENTITY_BY_SPAWN_EGG.put(spawnEgg, EntityTypes.fromName(spawnEgg.name().replace("_SPAWN_EGG", "")));
            } catch (IllegalArgumentException ignored) {
            }
        }
    }

    private Materials() {
    }

    private static EnumSet<Material> select(Predicate<String> name) {
        EnumSet<Material> materials = EnumSet.noneOf(Material.class);
        for (Material material : Material.values()) {
            if (!material.name().startsWith("LEGACY_") && name.test(material.name()))
                materials.add(material);
        }
        return materials;
    }

    public static boolean isSpawnEgg(@Nullable ItemStack itemStack) {
        return itemStack != null && SPAWN_EGGS.contains(itemStack.getType());
    }

    public static boolean isWool(@Nullable ItemStack itemStack) {
        return itemStack != null && WOOLS.contains(itemStack.getType());
    }

    public static boolean isShulkerBox(@Nullable ItemStack itemStack) {
        return itemStack != null && SHULKER_BOXES.contains(itemStack.getType());
    }

    public static boolean isPickaxe(@Nullable ItemStack itemStack) {
        return itemStack != null && PICKAXES.contains(itemStack.getType());
    }

    public static boolean isChickenEgg(@Nullable ItemStack itemStack) {
        return itemStack != null && CHICKEN_EGGS.contains(itemStack.getType());
    }

    public static boolean isFishBucket(Material material) {
        return FISH_BUCKETS.contains(material);
    }

    public static boolean isSword(Material material) {
        return SWORDS.contains(material);
    }

    public static boolean isTool(Material material) {
        return TOOLS.contains(material);
    }

    @Nullable
    public static Material getSpawnEgg(EntityType entityType) {
        return SPAWN_EGG_BY_ENTITY.get(entityType);
    }

    @Nullable
    public static EntityTypes getEntityType(Material spawnEgg) {
        return ENTITY_BY_SPAWN_EGG.get(spawnEgg);
    }

    public static ItemStack getWool(DyeColor dyeColor) {
        return new ItemStack(WOOL_BY_COLOR.get(dyeColor));
    }

}
