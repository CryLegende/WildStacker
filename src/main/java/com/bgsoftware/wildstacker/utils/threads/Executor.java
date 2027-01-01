package com.bgsoftware.wildstacker.utils.threads;

import com.bgsoftware.wildstacker.listeners.ServerTickListener;
import com.bgsoftware.wildstacker.WildStackerPlugin;
import org.bukkit.Bukkit;
import org.bukkit.scheduler.BukkitTask;

public final class Executor {

    private static final WildStackerPlugin plugin = WildStackerPlugin.getPlugin();
    private static volatile boolean shutdown = false;

    public static void sync(Runnable runnable) {
        if (shutdown)
            return;

        if (!Bukkit.isPrimaryThread())
            Bukkit.getScheduler().runTask(plugin, runnable);
        else
            runnable.run();
    }

    public static void sync(Runnable runnable, long delayedTime) {
        if (shutdown)
            return;

        Bukkit.getScheduler().runTaskLater(plugin, runnable, delayedTime);
    }

    public static void runAtEndOfTick(Runnable code) {
        if (shutdown)
            return;

        ServerTickListener.addTickEndTask(code);
    }

    public static void async(Runnable runnable) {
        if (shutdown)
            return;

        if (!Bukkit.isPrimaryThread())
            runnable.run();
        else
            Bukkit.getScheduler().runTaskAsynchronously(plugin, runnable);
    }

    public static void async(Runnable runnable, long delay) {
        if (shutdown)
            return;

        Bukkit.getScheduler().runTaskLaterAsynchronously(plugin, runnable, delay);
    }

    public static BukkitTask timer(Runnable runnable, long period) {
        return Bukkit.getScheduler().runTaskTimer(plugin, runnable, 0L, period);
    }

    public static void stop() {
        shutdown = true;
    }

}
