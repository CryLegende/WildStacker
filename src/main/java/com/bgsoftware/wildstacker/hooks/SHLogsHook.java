package com.bgsoftware.wildstacker.hooks;

import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;

/**
 * Lines written in SHLogs, a plugin of ours which has no public artifact to compile against.
 */
public final class SHLogsHook {

    private static volatile Plugin logsPlugin;
    private static volatile Method logMethod;

    private SHLogsHook() {
    }

    /** False when SHLogs is not there. */
    public static boolean log(String folder, String file, String message) {
        Plugin plugin = Bukkit.getPluginManager().getPlugin("SHLogs");
        if (plugin == null || !plugin.isEnabled())
            return false;

        try {
            // Another instance after SHLogs was loaded again
            if (plugin != logsPlugin) {
                logMethod = Class.forName("org.Cry_Legende.sHLogs.api.SHLogsAPI", true, plugin.getClass().getClassLoader())
                        .getMethod("log", String.class, String.class, String.class);
                logsPlugin = plugin;
            }
            return (boolean) logMethod.invoke(null, folder, file, message);
        } catch (ReflectiveOperationException error) {
            return false;
        }
    }

}
