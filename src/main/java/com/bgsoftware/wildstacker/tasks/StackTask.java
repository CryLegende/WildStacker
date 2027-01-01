package com.bgsoftware.wildstacker.tasks;

import it.unimi.dsi.fastutil.ints.IntOpenHashSet;
import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.api.objects.StackedEntity;
import com.bgsoftware.wildstacker.handlers.SettingsHandler;
import com.bgsoftware.wildstacker.objects.WStackedEntity;
import com.bgsoftware.wildstacker.utils.entity.EntityUtils;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.entity.LivingEntity;
import org.bukkit.scheduler.BukkitRunnable;
import org.bukkit.scheduler.BukkitTask;

public final class StackTask extends BukkitRunnable {

    private static final WildStackerPlugin plugin = WildStackerPlugin.getPlugin();

    private static BukkitTask task;

    // An entity we do not stack (natural mobs...) has no stacked object: one was built, with its saved data read again, on
    // every pass only to be thrown away. Its id is kept instead, for a limited number of passes.
    private static final int IGNORED_PASSES = 20;

    private final IntOpenHashSet ignoredEntities = new IntOpenHashSet();
    private SettingsHandler ignoredSettings;
    private int ignoredPasses = 0;

    private StackTask() {
        if (plugin.getSettings().entitiesStackingEnabled && plugin.getSettings().entitiesStackInterval > 0)
            task = runTaskTimer(plugin, plugin.getSettings().entitiesStackInterval, plugin.getSettings().entitiesStackInterval);
    }

    public static void start() {
        if (task != null)
            task.cancel();

        new StackTask();
    }

    private void forgetIgnoredEntities() {
        if (ignoredSettings != plugin.getSettings() || ++ignoredPasses > IGNORED_PASSES) {
            ignoredSettings = plugin.getSettings();
            ignoredPasses = 0;
            ignoredEntities.clear();
        }
    }

    @Override
    public void run() {
        if (Bukkit.getOnlinePlayers().size() > 0) {
            forgetIgnoredEntities();

            for (World world : Bukkit.getWorlds()) {
                // Nothing is cached in a disabled world
                if (plugin.getSettings().entitiesDisabledWorlds.contains(world.getName()))
                    continue;

                try {
                    for (LivingEntity livingEntity : plugin.getNMSWorld().getLivingEntities(world, ignoredEntities::contains)) {
                        try {
                            if (!EntityUtils.isStackable(livingEntity))
                                continue;

                            StackedEntity stackedEntity = WStackedEntity.of(livingEntity);

                            if (!stackedEntity.isCached()) {
                                ignoredEntities.add(livingEntity.getEntityId());
                                continue;
                            }

                            stackedEntity.runStackAsync(null);
                        } catch (Throwable ignored) {
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }
    }
}
