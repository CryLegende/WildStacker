package com.bgsoftware.wildstacker.utils.legacy;

import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;

public enum EntityTypes {

    ARMADILLO,
    ALLAY,
    AXOLOTL,
    BAT,
    BEE,
    BLAZE,
    BOGGED,
    BREEZE,
    CAMEL,
    CAMEL_HUSK,
    CAT,
    CAVE_SPIDER,
    CREAKING,
    CHICKEN,
    COD,
    COPPER_GOLEM,
    COW,
    CREEPER,
    DOLPHIN,
    DONKEY,
    DROWNED,
    ELDER_GUARDIAN,
    ENDER_DRAGON,
    ENDERMAN,
    ENDERMITE,
    EVOKER,
    FOX,
    FROG,
    FROSTBITE,
    GHAST,
    GIANT,
    GLOW_SQUID,
    GOAT,
    GUARDIAN,
    HAPPY_GHAST,
    HOGLIN,
    HORSE,
    HUSK,
    ILLUSIONER,
    IRON_GOLEM,
    LLAMA,
    MAGMA_CUBE,
    MULE,
    MOOSHROOM,
    NAUTILUS,
    OCELOT,
    PANDA,
    PARCHED,
    PARROT,
    PHANTOM,
    PIG,
    PIGLIN,
    PIGLIN_BRUTE,
    POLAR_BEAR,
    PILLAGER,
    PUFFERFISH,
    RABBIT,
    RAVAGER,
    SALMON,
    SHEEP,
    SHULKER,
    SILVERFISH,
    SKELETON,
    SKELETON_HORSE,
    SLIME,
    SNIFFER,
    SNOW_GOLEM,
    SPIDER,
    SQUID,
    STRAY,
    STRIDER,
    SULFUR_CUBE,
    TADPOLE,
    TRADER_LLAMA,
    TROPICAL_FISH,
    TURTLE,
    UNKNOWN,
    VEX,
    VILLAGER,
    VINDICATOR,
    WANDERING_TRADER,
    WARDEN,
    WITCH,
    WITHER,
    WITHER_SKELETON,
    WOLF,
    ZOGLIN,
    ZOMBIE,
    ZOMBIE_HORSE,
    ZOMBIE_PIGMAN,
    ZOMBIE_VILLAGER,
    ZOMBIE_NAUTILUS;

    private static final EntityTypes[] bukkitTypeConverter = new EntityTypes[EntityType.values().length];

    static {
        for (EntityType entityType : EntityType.values()) {
            try {
                bukkitTypeConverter[entityType.ordinal()] = EntityTypes.fromName(entityType.name());
            } catch (IllegalArgumentException ignored) {
            }
        }

        bukkitTypeConverter[EntityType.MOOSHROOM.ordinal()] = EntityTypes.MOOSHROOM;
        bukkitTypeConverter[EntityType.ZOMBIFIED_PIGLIN.ordinal()] = EntityTypes.ZOMBIE_PIGMAN;
        bukkitTypeConverter[EntityType.SNOW_GOLEM.ordinal()] = EntityTypes.SNOW_GOLEM;
    }

    public static EntityTypes fromName(String name) {
        try {
            return EntityTypes.valueOf(name);
        } catch (IllegalArgumentException ignored) {
        }

        switch (name) {
            case "MUSHROOM_COW":
                return MOOSHROOM;
            case "ZOMBIFIED_PIGLIN":
            case "PIG_ZOMBIE":
                return ZOMBIE_PIGMAN;
            case "SNOWMAN":
                return SNOW_GOLEM;
        }

        throw new IllegalArgumentException("Couldn't cast " + name + " into a EntityTypes enum. Contact Ome_R!");
    }

    public static EntityTypes fromEntity(LivingEntity livingEntity) {
        EntityTypes convertedType = bukkitTypeConverter[livingEntity.getType().ordinal()];

        if (convertedType == null)
            throw new IllegalArgumentException("No enum constant EntityTypes." + livingEntity.getType().name());

        return convertedType;
    }

    public boolean isSlime() {
        return this == SLIME || this == MAGMA_CUBE;
    }

    public boolean isRaider() {
        return this == EVOKER || this == PILLAGER || this == VINDICATOR;
    }

    public static boolean isRaider(EntityType entityType) {
        EntityTypes convertedType = bukkitTypeConverter[entityType.ordinal()];
        return convertedType != null && convertedType.isRaider();
    }

}
