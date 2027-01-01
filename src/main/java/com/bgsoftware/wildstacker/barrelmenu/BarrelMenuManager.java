package com.bgsoftware.wildstacker.barrelmenu;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.hooks.SHLogsHook;
import com.bgsoftware.wildstacker.utils.files.FileUtils;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.VisibleForTesting;

import java.io.File;
import java.util.Locale;

/**
 * The withdraw menu of the barrels: a left click on a barrel opens it, for the members of its island. It needs
 * SuperiorSkyblock2, without it a left click breaks the barrel as usual.
 */
public final class BarrelMenuManager {

    static final String SETTINGS_FILE = "barrel-menu.yml";
    private static final String MESSAGES_FILE = "barrel-menu-messages.yml";

    private final WildStackerPlugin plugin;
    private volatile Loaded loaded;

    /** The two files, always replaced together. */
    public record Loaded(BarrelMenuSettings settings, BarrelMenuMessages messages) {
    }

    public BarrelMenuManager(WildStackerPlugin plugin) {
        this.plugin = plugin;
        this.loaded = new Loaded(BarrelMenuSettings.load(loadOrJar(SETTINGS_FILE)), new BarrelMenuMessages(loadOrJar(MESSAGES_FILE)));
    }

    /**
     * Reads the files without using them yet.
     *
     * @throws InvalidConfigurationException when one of them cannot be read, with its name and the line
     */
    public Loaded read() throws InvalidConfigurationException {
        return new Loaded(BarrelMenuSettings.load(load(SETTINGS_FILE)), new BarrelMenuMessages(load(MESSAGES_FILE)));
    }

    public void use(Loaded loaded) {
        this.loaded = loaded;
    }

    BarrelMenuSettings settings() {
        return loaded.settings;
    }

    BarrelMenuMessages messages() {
        return loaded.messages;
    }

    /** At startup, a file that cannot be read is left as it is and the values of the jar are used. */
    private YamlConfiguration loadOrJar(String name) {
        try {
            return load(name);
        } catch (InvalidConfigurationException error) {
            plugin.getLogger().severe(error.getMessage() + ". Les valeurs du jar s'appliquent en attendant.");
            return FileUtils.loadJarYaml(name);
        }
    }

    private YamlConfiguration load(String name) throws InvalidConfigurationException {
        File file = new File(plugin.getDataFolder(), name);
        if (!file.exists())
            FileUtils.saveResource(name);

        YamlConfiguration config = FileUtils.loadYaml(file);
        complete(config, FileUtils.loadJarYaml(name));
        return config;
    }

    /**
     * An option the file does not have takes the value of the jar. The buttons are content: one the staff removed
     * does not come back.
     */
    @VisibleForTesting
    static void complete(YamlConfiguration config, YamlConfiguration jar) {
        for (String path : jar.getKeys(true)) {
            if (path.startsWith("menu.buttons.") || jar.isConfigurationSection(path) || config.isSet(path))
                continue;

            config.set(path, jar.get(path));
        }
    }

    String blockName(Material material) {
        String name = plugin.getSettings().customNames.get(material.name());
        return name != null ? name.replace('§', '&') : material.name().replace('_', ' ').toLowerCase(Locale.ROOT);
    }

    /** One line in SHLogs, or in the console on a server without it. */
    void logWithdrawal(String message) {
        if (!SHLogsHook.log("WildStacker", "retraits", message))
            plugin.getLogger().info("retraits : " + message);
    }

    /** Tells the staff from the main thread, out of the tick of the worlds. */
    void alertStaff(Component message, boolean actionBar) {
        if (message == null)
            return;

        Bukkit.getScheduler().runTask(plugin, () -> {
            String permission = settings().alertsPermission();
            for (Player online : Bukkit.getOnlinePlayers()) {
                if (!online.hasPermission(permission))
                    continue;

                if (actionBar)
                    online.sendActionBar(message);
                else
                    online.sendMessage(message);
            }
        });
    }

    void debug(String message) {
        if (settings().debug())
            plugin.getLogger().info(message);
    }

}
