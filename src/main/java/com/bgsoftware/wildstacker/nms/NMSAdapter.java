package com.bgsoftware.wildstacker.nms;

import com.bgsoftware.wildstacker.api.objects.StackedEntity;
import com.bgsoftware.wildstacker.api.objects.StackedItem;
import com.bgsoftware.wildstacker.nms.entity.INMSEntityEquipment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

public interface NMSAdapter {

    default void loadLegacy() {

    }

    INMSEntityEquipment createEntityEquipmentWrapper(EntityEquipment bukkitEntityEquipment);

    boolean shouldArmorBeDamaged(ItemStack itemStack);

    boolean isUnbreakable(ItemStack itemStack);

    void makeItemGlow(ItemMeta itemMeta);

    ItemStack getPlayerSkull(ItemStack bukkitItem, String texture);

    void updateEntity(LivingEntity source, LivingEntity target);

    String serialize(ItemStack itemStack);

    ItemStack deserialize(String serialized);

    ItemStack setTag(ItemStack itemStack, String key, Object value);

    <T> T getTag(ItemStack itemStack, String key, Class<T> valueType, Object def);

    default void setOminousBottleAmplifier(ItemMeta itemMeta, int amplifier) {
        // Not implemented
    }

    default ItemStack createSulfurCubeBucketItem(Entity sulfurCube) {
        throw new UnsupportedOperationException("Not supported in this version");
    }

    /**
     * Remplace en continu les anciens spawners des joueurs (avec la position du bloc dans leurs données) par
     * le spawner actuel. Seulement sur les versions où la conversion existe.
     */
    default void startSpawnerItemConversion(Plugin plugin) {
        // Pas de conversion sur cette version
    }

    default void stopSpawnerItemConversion() {
        // Pas de conversion sur cette version
    }

    default boolean isSoftExplosion(EntityExplodeEvent event) {
        return false;
    }

    Object getChatMessage(String message);

    void runAtEndOfTick(Runnable code);

    void saveEntity(StackedEntity stackedEntity);

    void loadEntity(StackedEntity stackedEntity);

    void saveItem(StackedItem stackedItem);

    void loadItem(StackedItem stackedItem);

}
