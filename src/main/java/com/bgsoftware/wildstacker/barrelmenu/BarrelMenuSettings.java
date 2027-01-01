package com.bgsoftware.wildstacker.barrelmenu;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * Values of barrel-menu.yml, read once per load. A sound or a filler of null means none.
 */
record BarrelMenuSettings(String requiredPermission,
                          double maxDistanceSquared,
                          int importantWithdrawal,
                          Sound withdrawSound,
                          Sound refusalSound,
                          boolean debug,
                          String alertsPermission,
                          boolean alertWithdrawals,
                          int size,
                          int infoSlot,
                          Material filler,
                          Map<Integer, Button> buttons) {

    enum Withdraw {
        /** A number of stacks. */
        STACKS,
        /** Everything that fits in the inventory, telling the player when some is left. */
        ALL,
        /** Everything that fits in the inventory, without a message. */
        INVENTORY
    }

    /** A material of null is the block of the barrel. */
    record Button(String id, Material material, int amount, Withdraw withdraw, int stacks) {
    }

    static BarrelMenuSettings load(ConfigurationSection config) {
        int size = Math.clamp(config.getInt("menu.rows", 4), 1, 6) * 9;
        double maxDistance = Math.max(1, config.getDouble("max-distance", 8));
        return new BarrelMenuSettings(
                config.getString("required-permission", "").trim(),
                maxDistance * maxDistance,
                Math.max(1, config.getInt("important-withdrawal", 576)),
                sound(config, "withdraw-sound"),
                sound(config, "refus-sound"),
                config.getBoolean("debug", false),
                config.getString("alerts.permission", "shwildstackerbarrel.alerts"),
                config.getBoolean("alerts.withdrawals", true),
                size,
                config.getInt("menu.info-slot", 4),
                filler(config.getString("menu.filler", "")),
                buttons(config.getConfigurationSection("menu.buttons"), size));
    }

    private static Map<Integer, Button> buttons(ConfigurationSection section, int size) {
        if (section == null) {
            warn("menu.buttons : section absente, le menu n'aura aucun bouton.");
            return Map.of();
        }

        Map<Integer, Button> buttons = new HashMap<>();

        for (String id : section.getKeys(false)) {
            ConfigurationSection button = section.getConfigurationSection(id);
            if (button == null)
                continue;

            String path = "menu.buttons." + id;
            int slot = button.getInt("slot", -1);
            if (slot < 0 || slot >= size) {
                warn(path + ".slot : case " + slot + " hors du menu (0 à " + (size - 1) + "), bouton ignoré.");
                continue;
            }
            if (buttons.containsKey(slot)) {
                warn(path + ".slot : case " + slot + " déjà prise par un autre bouton, bouton ignoré.");
                continue;
            }

            String materialName = button.getString("material", "barrel");
            Material material = null;
            if (!materialName.equalsIgnoreCase("barrel")) {
                material = item(materialName);
                if (material == null) {
                    warn(path + ".material : matériau invalide « " + materialName + " », bouton ignoré.");
                    continue;
                }
            }

            String withdrawText = button.getString("withdraw", "").trim().toLowerCase(Locale.ROOT);
            Withdraw withdraw = switch (withdrawText) {
                case "all" -> Withdraw.ALL;
                case "inventory" -> Withdraw.INVENTORY;
                default -> Withdraw.STACKS;
            };
            int stacks = withdraw == Withdraw.STACKS ? number(withdrawText) : 0;
            if (withdraw == Withdraw.STACKS && stacks < 1) {
                warn(path + ".withdraw : « " + withdrawText + " » n'est ni un nombre de piles, ni all, ni inventory, bouton ignoré.");
                continue;
            }

            buttons.put(slot, new Button(id, material, Math.clamp(button.getInt("amount", 1), 1, 99), withdraw, stacks));
        }

        return Map.copyOf(buttons);
    }

    private static int number(String text) {
        try {
            return Integer.parseInt(text);
        } catch (NumberFormatException error) {
            return 0;
        }
    }

    private static Material filler(String name) {
        if (name.isBlank())
            return null;

        Material material = item(name);
        if (material == null)
            warn("menu.filler : matériau invalide « " + name + " », cases laissées vides.");
        return material;
    }

    private static Material item(String name) {
        Material material = Material.matchMaterial(name);
        return material == null || !material.isItem() || material.isAir() ? null : material;
    }

    private static Sound sound(ConfigurationSection config, String option) {
        String name = config.getString(option, "").trim().toLowerCase(Locale.ROOT);
        if (name.isEmpty() || name.equals("none"))
            return null;

        if (!Key.parseable(name)) {
            warn(option + " : identifiant invalide « " + name + " », aucun son.");
            return null;
        }

        return Sound.sound(Key.key(name), Sound.Source.MASTER,
                (float) Math.clamp(config.getDouble(option + "-volume", 1), 0, 4),
                (float) Math.clamp(config.getDouble(option + "-pitch", 1), 0.5, 2));
    }

    private static void warn(String message) {
        WildStackerPlugin.getPlugin().getLogger().warning(BarrelMenuManager.SETTINGS_FILE + " : " + message);
    }

}
