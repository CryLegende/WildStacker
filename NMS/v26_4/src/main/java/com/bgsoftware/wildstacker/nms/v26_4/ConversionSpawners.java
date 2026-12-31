package com.bgsoftware.wildstacker.nms.v26_4;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.api.upgrades.SpawnerUpgrade;
import com.bgsoftware.wildstacker.handlers.SettingsHandler;
import com.bgsoftware.wildstacker.utils.entity.EntityUtils;
import com.bgsoftware.wildstacker.utils.items.ItemUtils;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import net.minecraft.core.component.DataComponentPatch;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.component.TypedEntityData;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.block.CreatureSpawner;
import org.bukkit.craftbukkit.inventory.CraftItemStack;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.Plugin;

import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Remet les spawners des joueurs dans le format que WildStacker donne aujourd'hui, pour qu'ils s'empilent avec les
 * nouveaux. Deux défauts d'avant : la position du bloc (x, y, z à 0) dans les données de bloc, que Spigot écrivait avant
 * la 1.20.5, et un ancien nom de créature (« Polar Bear » devenu « Ours blanc »).
 * <p>
 * Pour un spawner dont la créature est lisible dans ses données de bloc, on fabrique l'objet que WildStacker donne
 * maintenant pour cette créature (même code que /ws give et la casse en silk touch, même quantité empilée si l'objet en
 * porte une) et on le rend s'il n'est pas le même objet. Avant de le rendre, on vérifie que l'ancien objet, sans x, y, z
 * et avec le nom actuel, est exactement celui-là : une donnée en plus que WildStacker ne recrée pas (Foo, quantité
 * empilée alors que les objets ne l'empilent plus, amélioration inconnue...) laisse l'objet tel quel.
 * <p>
 * Pas touchés : un spawner dont la créature ou la quantité n'est pas lisible (spawner vanilla sans données de bloc), un
 * spawner sans le nom de WildStacker (renommé à l'enclume, sans nom, nom d'un autre plugin), un nom qui ne correspond pas
 * à la créature du spawner.
 */
final class ConversionSpawners {

    private static final Pattern PLACE = Pattern.compile("\\{([012])}");

    // Les spawners déjà vus où il n'y a rien à changer. Le tour des joueurs relit les mêmes toutes les 30 s, et lire la
    // créature d'un spawner reconstruit tout son bloc.
    private static final int INCHANGES_MAX = 512;
    private static final Set<DataComponentPatch> INCHANGES = ConcurrentHashMap.newKeySet();
    private static volatile SettingsHandler reglagesDesInchanges;

    private ConversionSpawners() {
    }

    /** Branche la conversion sur les spawners des joueurs : à garder pour l'arrêter dans onDisable. */
    static ConversionObjets demarrer(Plugin plugin) {
        return new ConversionObjets(plugin, List.of(Material.SPAWNER), ConversionSpawners::convertir);
    }

    /** Le spawner que WildStacker donnerait aujourd'hui à la place de celui-ci, ou null s'il n'y a rien à changer. */
    static ItemStack convertir(ItemStack objet, Player porteur) {
        if (objet.getType() != Material.SPAWNER) return null;

        SettingsHandler enService = WildStackerPlugin.getPlugin().getSettings();
        if (reglagesDesInchanges != enService || INCHANGES.size() >= INCHANGES_MAX) {
            INCHANGES.clear();
            reglagesDesInchanges = enService;
        }
        DataComponentPatch donnees = CraftItemStack.asNMSCopy(objet).getComponentsPatch();
        if (INCHANGES.contains(donnees)) return null;

        ItemStack nouveau = calculer(objet);
        if (nouveau == null && !ameliorationInconnue(objet)) INCHANGES.add(donnees);
        return nouveau;
    }

    /** Un autre plugin peut créer cette amélioration plus tard : le spawner est relu au tour suivant. */
    private static boolean ameliorationInconnue(ItemStack objet) {
        int id = ItemUtils.getSpawnerUpgrade(objet);
        return id != -1 && WildStackerPlugin.getPlugin().getUpgradesManager().getUpgrade(id) == null;
    }

    private static ItemStack calculer(ItemStack objet) {

        EntityType creature = creatureLisible(objet);
        if (creature == null) return null;

        WildStackerPlugin plugin = WildStackerPlugin.getPlugin();
        SettingsHandler reglages = plugin.getSettings();

        // La quantité de spawners que porte l'objet : seulement si WildStacker les empile encore dans l'objet
        OptionalInt empilee = ItemUtils.getSpawnerItemAmountOptional(objet);
        if (empilee.isPresent() && !reglages.getStackedItem) return null;
        int quantite = reglages.getStackedItem ? empilee.orElse(1) : 1;

        SpawnerUpgrade amelioration = null;
        int idAmelioration = ItemUtils.getSpawnerUpgrade(objet);
        if (idAmelioration != -1) {
            amelioration = plugin.getUpgradesManager().getUpgrade(idAmelioration);
            if (amelioration == null) return null;
        }

        ItemStack actuel = plugin.getProviders().getSpawnersProvider().getSpawnerItem(creature, quantite, amelioration);
        if (actuel == null || actuel.getType() != Material.SPAWNER) return null;
        if (objet.isSimilar(actuel)) return null;

        if (!nomReconnu(objet, creature, reglages)) return null;

        // L'ancien objet, sans x, y, z et avec le nom actuel, doit être exactement l'objet actuel
        net.minecraft.world.item.ItemStack ancien = CraftItemStack.asNMSCopy(objet);
        retirerPosition(ancien);
        ancien.set(DataComponents.CUSTOM_NAME, CraftItemStack.asNMSCopy(actuel).get(DataComponents.CUSTOM_NAME));
        if (!CraftItemStack.asBukkitCopy(ancien).isSimilar(actuel)) return null;

        return actuel;
    }

    /** La créature écrite dans les données de bloc du spawner, null si elle n'y est pas. */
    private static EntityType creatureLisible(ItemStack objet) {
        try {
            ItemMeta meta = objet.getItemMeta();
            if (!(meta instanceof BlockStateMeta blocMeta) || !blocMeta.hasBlockState()) return null;
            return blocMeta.getBlockState() instanceof CreatureSpawner spawner ? spawner.getSpawnedType() : null;
        } catch (RuntimeException illisible) {
            return null;
        }
    }

    /** Retire x, y et z des données de bloc quand les trois y sont. */
    private static void retirerPosition(net.minecraft.world.item.ItemStack objet) {
        TypedEntityData<BlockEntityType<?>> donnees = objet.get(DataComponents.BLOCK_ENTITY_DATA);
        if (donnees == null || donnees.type() != BlockEntityTypes.MOB_SPAWNER) return;
        CompoundTag fiche = donnees.copyTagWithoutId();
        if (!fiche.contains("x") || !fiche.contains("y") || !fiche.contains("z")) return;
        fiche.remove("x");
        fiche.remove("y");
        fiche.remove("z");
        objet.set(DataComponents.BLOCK_ENTITY_DATA, TypedEntityData.of(donnees.type(), fiche));
    }

    /**
     * Le nom de l'objet est un nom de spawner de WildStacker (le modèle de spawner-item.name, sans les couleurs) pour la
     * créature du spawner : écrite comme aujourd'hui, ou en anglais d'avant (Polar Bear pour POLAR_BEAR).
     */
    private static boolean nomReconnu(ItemStack objet, EntityType creature, SettingsHandler reglages) {
        ItemMeta meta = objet.getItemMeta();
        if (meta == null || !meta.hasDisplayName() || meta.displayName() == null) return false;

        String modele = ChatColor.stripColor(reglages.spawnerItemName);
        if (modele == null || !modele.contains("{1}")) return false;

        StringBuilder regex = new StringBuilder();
        Matcher place = PLACE.matcher(modele);
        int fin = 0;
        int groupes = 0;
        int groupeCreature = -1;
        while (place.find()) {
            regex.append(Pattern.quote(modele.substring(fin, place.start()))).append("(.*?)");
            groupes++;
            if (place.group(1).equals("1")) groupeCreature = groupes;
            fin = place.end();
        }
        regex.append(Pattern.quote(modele.substring(fin)));

        String nom = PlainTextComponentSerializer.plainText().serialize(meta.displayName());
        Matcher nomLu = Pattern.compile(regex.toString()).matcher(nom);
        if (groupeCreature < 0 || !nomLu.matches()) return false;

        String ecrite = nomLu.group(groupeCreature);
        if (ecrite.equals(ChatColor.stripColor(EntityUtils.getFormattedType(creature.name())))) return true;
        try {
            return EntityType.valueOf(ecrite.toUpperCase(Locale.ROOT).replace(' ', '_')) == creature;
        } catch (IllegalArgumentException autreNom) {
            return false;
        }
    }
}
