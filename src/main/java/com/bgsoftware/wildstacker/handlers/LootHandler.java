package com.bgsoftware.wildstacker.handlers;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.loot.LootTable;
import com.bgsoftware.wildstacker.loot.parser.LootParser;
import com.bgsoftware.wildstacker.utils.files.FileUtils;
import com.bgsoftware.wildstacker.utils.legacy.EntityTypes;
import org.bukkit.entity.Ageable;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Zombie;
import org.json.simple.JSONObject;
import org.json.simple.parser.JSONParser;

import java.io.File;
import java.io.FileReader;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

public final class LootHandler {

    private static final String[] DEFAULT_LOOT_TABLES = {
            "allay", "axolotl", "axolotl_baby", "bat", "bee", "bee_baby", "blaze", "bogged", "breeze", "camel",
            "camel_baby", "camel_husk", "cat", "cat_baby", "cave_spider", "chicken", "chicken_baby", "cod",
            "copper_golem", "cow", "cow_baby", "creeper", "dolphin", "dolphin_baby", "donkey", "donkey_baby",
            "drowned", "drowned_baby", "elder_guardian", "ender_dragon", "enderman", "endermite", "evoker", "fox",
            "fox_baby", "frog", "frostbite", "frostbite_baby", "ghast", "giant", "glow_squid", "glow_squid_baby",
            "goat", "goat_baby", "guardian", "happy_ghast", "happy_ghast_baby", "hoglin", "hoglin_baby", "horse",
            "horse_baby", "husk", "husk_baby", "illusioner", "iron_golem", "llama", "magma_cube", "mooshroom",
            "mooshroom_baby", "mule", "mule_baby", "nautilus", "nautilus_baby", "ocelot", "ocelot_baby", "panda",
            "panda_baby", "parched", "parrot", "phantom", "pig", "pig_baby", "piglin", "piglin_baby", "piglin_brute",
            "pillager", "polar_bear", "polar_bear_baby", "pufferfish", "rabbit", "rabbit_baby", "ravager", "salmon",
            "sheep", "sheep_baby", "shulker", "silverfish", "skeleton", "skeleton_horse", "slime", "sniffer",
            "sniffer_baby", "snowman", "spider", "squid", "squid_baby", "stray", "strider", "strider_baby",
            "sulfur_cube", "sulfur_cube_baby", "tadpole", "trader_llama", "tropical_fish", "turtle", "turtle_baby",
            "vex", "villager", "villager_baby", "vindicator", "wandering_trader", "warden", "witch", "wither",
            "wither_skeleton", "wolf", "wolf_baby", "zoglin", "zoglin_baby", "zombie", "zombie_baby", "zombie_horse",
            "zombie_nautilus", "zombie_pigman", "zombie_pigman_baby", "zombie_villager", "zombie_villager_baby"
    };

    private final Map<String, LootTable> lootTables = new HashMap<>();

    public LootHandler(WildStackerPlugin plugin) {
        WildStackerPlugin.log("Loading loot-tables started...");
        long startTime = System.currentTimeMillis();

        File folderFile = new File(plugin.getDataFolder(), "loottables");

        if (!folderFile.exists())
            folderFile.mkdirs();

        initAllLootTables();

        lootTables.put("EMPTY", new LootTable(Collections.emptyList(), -1, -1, -1, -1,
                true, false));

        JSONParser jsonParser = new JSONParser();

        for (File file : folderFile.listFiles()) {
            if (file.getName().equals(".DS_Store"))
                continue;

            try {
                JSONObject jsonObject;
                try (FileReader reader = new FileReader(file)) {
                    jsonObject = (JSONObject) jsonParser.parse(reader);
                }
                String key = file.getName().replace(".json", "").toUpperCase();

                if (!isValidEntityType(key.replace("_BABY", ""))) {
                    WildStackerPlugin.log("&cWarning: The file " + file.getName() + " doesn't seem like a valid loot table name.");
                    WildStackerPlugin.log("&cDetected entity of this file is " + key);
                }

                lootTables.put(key, LootParser.parseLootTable(jsonObject, file.getName()));
            } catch (Exception ex) {
                ex.printStackTrace();
                WildStackerPlugin.log("[" + file.getName() + "] Couldn't load loot table:");
                WildStackerPlugin.log("    " + ex.getMessage());
            }
        }

        WildStackerPlugin.log("Loading loot-tables done (Took " + (System.currentTimeMillis() - startTime) + "ms)");
    }

    private static boolean isValidEntityType(String entityType) {
        try {
            EntityTypes.fromName(entityType.replace("_baby", ""));
            return true;
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    public static void reload() {
        WildStackerPlugin plugin = WildStackerPlugin.getPlugin();
        plugin.setLootHandler(new LootHandler(plugin));
    }

    private static void initAllLootTables() {
        for (String lootTable : DEFAULT_LOOT_TABLES)
            FileUtils.saveResource("loottables/" + lootTable + ".json");
    }

    public LootTable getLootTable(LivingEntity livingEntity) {
        EntityTypes entityType = EntityTypes.fromEntity(livingEntity);
        String entityTypeName = entityType.name();

        if ((livingEntity instanceof Ageable && !((Ageable) livingEntity).isAdult()) ||
                ((livingEntity instanceof Zombie) && ((Zombie) livingEntity).isBaby()))
            entityTypeName += "_BABY";

        return lootTables.getOrDefault(entityTypeName, lootTables.get("EMPTY"));
    }

}
