package com.bgsoftware.wildstacker.utils.files;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.menu.WildMenu;
import com.bgsoftware.wildstacker.utils.items.ItemBuilder;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemFlag;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.MarkedYAMLException;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class FileUtils {

    private static final WildStackerPlugin plugin = WildStackerPlugin.getPlugin();

    private FileUtils() {

    }


    public static void saveResource(String resourcePath) {
        if (!new File(plugin.getDataFolder(), resourcePath).exists())
            plugin.saveResource(resourcePath, true);
    }

    public static InputStream getResource(String resourcePath) {
        return plugin.getResource(resourcePath);
    }

    public static YamlConfiguration loadJarYaml(String resourcePath) {
        return YamlConfiguration.loadConfiguration(new InputStreamReader(getResource(resourcePath), StandardCharsets.UTF_8));
    }

    /**
     * Reads a file, or fails with its name, the line and the problem. The line itself is not given: it can hold a password.
     * An option left empty ("filler:") is an empty text, Bukkit would take it for an absent one.
     */
    public static YamlConfiguration loadYaml(File file) throws InvalidConfigurationException {
        YamlConfiguration config = new YamlConfiguration();
        try {
            String text = Files.readString(file.toPath(), StandardCharsets.UTF_8);
            config.loadFromString(text);
            keepEmpty(new Yaml(new SafeConstructor(new LoaderOptions())).load(text), config);
        } catch (IOException | InvalidConfigurationException | RuntimeException error) {
            Throwable cause = error instanceof InvalidConfigurationException && error.getCause() != null ? error.getCause() : error;
            String problem = cause instanceof MarkedYAMLException marked && marked.getProblemMark() != null ?
                    ", line " + (marked.getProblemMark().getLine() + 1) + ": " + marked.getProblem() :
                    ": " + cause.getClass().getSimpleName();
            throw new InvalidConfigurationException(file.getName() + problem);
        }
        return config;
    }

    private static void keepEmpty(Object values, ConfigurationSection section) {
        if (!(values instanceof Map<?, ?> map))
            return;

        map.forEach((key, value) -> {
            if (value == null)
                section.set(key.toString(), "");
            else if (value instanceof Map<?, ?>)
                keepEmpty(value, section.getConfigurationSection(key.toString()));
        });
    }

    public static ItemBuilder getItemStack(String fileName, ConfigurationSection section) {
        if (section == null || !section.isString("type"))
            return null;

        String materialName = section.getString("type");
        Material type;
        short data;

        try {
            type = Material.valueOf(materialName);
            data = (short) section.getInt("data");
        } catch (IllegalArgumentException e) {
            WildStackerPlugin.log("&c[" + fileName + "] Couldn't convert '" + materialName +
                    "' into an material in '" + section.getCurrentPath() + ".type', skipping...");
            return null;
        }

        ItemBuilder itemBuilder = new ItemBuilder(type, data);

        if (section.isInt("amount"))
            itemBuilder.withAmount(section.getInt("amount"));

        if (section.isString("name"))
            itemBuilder.withName(section.getString("name"));

        if (section.isList("lore"))
            itemBuilder.withLore(section.getStringList("lore"));

        if (section.isConfigurationSection("enchants")) {
            for (String enchantName : section.getConfigurationSection("enchants").getKeys(false)) {
                Enchantment enchantment;

                try {
                    enchantment = Enchantment.getByName(enchantName);
                } catch (IllegalArgumentException e) {
                    WildStackerPlugin.log("&c[" + fileName + "] Couldn't convert '" + enchantName +
                            "' into an enchantment in '" + section.getCurrentPath() + ".enchants', skipping...");
                    continue;
                }

                itemBuilder.withEnchant(enchantment, section.getInt("enchants." + enchantName));
            }
        }

        if (section.isList("flags")) {
            for (String flagName : section.getStringList("flags")) {
                try {
                    itemBuilder.withFlags(ItemFlag.valueOf(flagName));
                } catch (IllegalArgumentException e) {
                    WildStackerPlugin.log("&c[" + fileName + "] Couldn't convert '" + flagName +
                            "' into an item flag in '" + section.getCurrentPath() + ".flags', skipping...");
                }
            }
        }

        if (section.isString("skull"))
            itemBuilder.asSkullOf(section.getString("skull"));

        return itemBuilder;
    }

    public static Map<Character, List<Integer>> loadGUI(WildMenu menu, String fileName, ConfigurationSection section) {
        Map<Character, List<Integer>> charSlots = new HashMap<>();

        menu.resetData();

        menu.setTitle(ChatColor.translateAlternateColorCodes('&', section.getString("title", "")));

        List<String> pattern = section.getStringList("pattern");

        menu.setRowsSize(pattern.size());

        for (int row = 0; row < pattern.size(); row++) {
            String patternLine = pattern.get(row);
            int slot = row * 9;

            for (int i = 0; i < patternLine.length(); i++) {
                char ch = patternLine.charAt(i);
                if (ch != ' ') {
                    ItemBuilder itemBuilder = getItemStack(fileName, section.getConfigurationSection("items." + ch));

                    if (itemBuilder != null) {
                        List<String> commands = section.getStringList("commands." + ch);
                        SoundWrapper sound = getSound(section.getConfigurationSection("sounds." + ch));
                        String permission = section.getString("permissions." + ch + ".permission");
                        SoundWrapper noAccessSound = getSound(section.getConfigurationSection("permissions." + ch + ".no-access-sound"));

                        menu.addFillItem(slot, itemBuilder);
                        menu.addCommands(slot, commands);
                        menu.addPermission(slot, permission, noAccessSound);
                        menu.addSound(slot, sound);
                    }

                    if (!charSlots.containsKey(ch))
                        charSlots.put(ch, new ArrayList<>());

                    charSlots.get(ch).add(slot);

                    slot++;
                }
            }
        }

        return charSlots;
    }

    public static SoundWrapper getSound(ConfigurationSection section) {
        Sound sound = null;

        try {
            sound = Sound.valueOf(section.getString("type"));
        } catch (Exception ignored) {
        }

        if (sound == null)
            return null;

        return new SoundWrapper(sound, (float) section.getDouble("volume"), (float) section.getDouble("pitch"));
    }

}
