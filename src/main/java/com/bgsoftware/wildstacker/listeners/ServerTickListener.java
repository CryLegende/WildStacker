package com.bgsoftware.wildstacker.listeners;

import com.destroystokyo.paper.event.server.ServerTickEndEvent;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.util.Collections;
import java.util.Iterator;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@SuppressWarnings("unused")
public final class ServerTickListener implements Listener {

    private static final Set<Runnable> TICK_END_TASKS = Collections.newSetFromMap(new ConcurrentHashMap<>());

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onServerTickEnd(ServerTickEndEvent e) {
        // each task leaves the set before it runs: a task the stacking threads add meanwhile stays for the next tick
        // (forEach then clear() dropped it)
        for (Iterator<Runnable> iterator = TICK_END_TASKS.iterator(); iterator.hasNext(); ) {
            Runnable task = iterator.next();
            iterator.remove();
            task.run();
        }
    }

    public static void addTickEndTask(Runnable code) {
        TICK_END_TASKS.add(code);
    }

}
