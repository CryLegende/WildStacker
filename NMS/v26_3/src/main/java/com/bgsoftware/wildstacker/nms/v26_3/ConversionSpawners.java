package com.bgsoftware.wildstacker.nms.v26_3;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.util.List;

/**
 * Les spawners donnés avant la 1.20.5 portent la position du bloc (x, y, z à 0) dans leurs données de bloc : Spigot
 * écrivait la fiche complète du bloc dans l'objet, Paper n'y met plus que les données propres au spawner. Les deux
 * formats ne s'empilent pas ensemble. Ici, le vieil objet devient l'objet actuel : on retire seulement x, y et z,
 * le type de créature, le nom, la quantité empilée et le reste ne bougent pas.
 * <p>
 * Un spawner n'est converti que si, une fois x, y et z retirés, il est exactement ce que Paper fabrique pour un
 * spawner ordinaire (même objet après un tour par l'état du bloc). Sinon on n'y touche pas.
 */
final class ConversionSpawners {

    private ConversionSpawners() {
    }

    /** Branche la conversion sur les spawners des joueurs : à garder pour l'arrêter dans onDisable. */
    static ConversionObjets demarrer(Plugin plugin) {
        return new ConversionObjets(plugin, List.of(Material.SPAWNER), ConversionSpawners::convertir);
    }

    /** Le même spawner sans x, y, z, ou null s'il n'a pas ce défaut (ou si le reste n'est pas un spawner ordinaire). */
    static ItemStack convertir(ItemStack objet, Player porteur) {
        if (objet.getType() != Material.SPAWNER) return null;

        net.minecraft.world.item.ItemStack nms = CraftItemStack.asNMSCopy(objet);
        TypedEntityData<BlockEntityType<?>> donnees = nms.get(DataComponents.BLOCK_ENTITY_DATA);
        if (donnees == null || donnees.type() != BlockEntityTypes.MOB_SPAWNER) return null;

        CompoundTag fiche = donnees.copyTagWithoutId();
        if (!fiche.contains("x") || !fiche.contains("y") || !fiche.contains("z")) return null;
        fiche.remove("x");
        fiche.remove("y");
        fiche.remove("z");
        nms.set(DataComponents.BLOCK_ENTITY_DATA, TypedEntityData.of(donnees.type(), fiche));

        ItemStack converti = CraftItemStack.asBukkitCopy(nms);
        ItemStack ordinaire = ordinaire(converti);
        return ordinaire != null && ordinaire.isSimilar(converti) ? converti : null;
    }

    /** Ce que Paper fait d'un spawner ordinaire : l'objet repasse par l'état de son bloc, comme à sa fabrication. */
    private static ItemStack ordinaire(ItemStack objet) {
        ItemStack copie = objet.clone();
        ItemMeta meta = copie.getItemMeta();
        if (!(meta instanceof BlockStateMeta blocMeta)) return null;
        BlockState etat = blocMeta.getBlockState();
        if (!(etat instanceof CreatureSpawner)) return null;
        blocMeta.setBlockState(etat);
        copie.setItemMeta(blocMeta);
        return copie;
    }
}
