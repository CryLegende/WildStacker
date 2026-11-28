package com.bgsoftware.wildstacker.hooks;

import com.bgsoftware.superiorskyblock.api.SuperiorSkyblockAPI;
import com.bgsoftware.superiorskyblock.api.island.Island;
import com.bgsoftware.superiorskyblock.api.island.IslandFlag;
import com.bgsoftware.superiorskyblock.api.wrappers.SuperiorPlayer;
import com.bgsoftware.wildstacker.Locale;
import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.api.events.EntityStackEvent;
import com.bgsoftware.wildstacker.api.events.EntityUnstackEvent;
import com.bgsoftware.wildstacker.api.events.SpawnerStackedEntitySpawnEvent;
import com.bgsoftware.wildstacker.api.objects.StackedEntity;
import com.bgsoftware.wildstacker.handlers.SettingsHandler;
import com.bgsoftware.wildstacker.utils.GeneralUtils;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class SuperiorSkyblockHook {

    private static IslandFlag ENTITIES_STACKING;
    private static boolean registered = false;
    private static boolean lastEntityListenerRegistered = false;

    public static void register(WildStackerPlugin plugin) {
        // Always listening, so island-last-entity can be toggled with a reload.
        if (!lastEntityListenerRegistered) {
            plugin.getServer().getPluginManager().registerEvents(new LastEntityListener(plugin), plugin);
            lastEntityListenerRegistered = true;
        }

        if (!plugin.getSettings().superiorSkyblockHook)
            return;

        if (registered)
            return;

        try {
            ENTITIES_STACKING = IslandFlag.getByName("ENTITIES_STACKING");
        } catch (NullPointerException error) {
            IslandFlag.register("ENTITIES_STACKING");
            try {
                ENTITIES_STACKING = IslandFlag.getByName("ENTITIES_STACKING");
            } catch (NullPointerException error2) {
                WildStackerPlugin.log("&cCouldn't register a custom island-flag into SuperiorSkyblock - open an issue on github.");
                return;
            }
        }

        assert ENTITIES_STACKING != null;

        SuperiorSkyblockAPI.getSuperiorSkyblock().getMenus().updateSettings(ENTITIES_STACKING);
        plugin.getServer().getPluginManager().registerEvents(new EntityListener(), plugin);

        registered = true;
    }

    private static class EntityListener implements Listener {

        @EventHandler
        public void onEntityStack(EntityStackEvent e) {
            Island island = SuperiorSkyblockAPI.getIslandAt(e.getTarget().getLocation());
            if (island != null && !island.hasSettingsEnabled(ENTITIES_STACKING))
                e.setCancelled(true);
        }

        @EventHandler
        public void onEntityStackedSpawn(SpawnerStackedEntitySpawnEvent e) {
            Island island = SuperiorSkyblockAPI.getIslandAt(e.getSpawner().getLocation());
            if (island != null && !island.hasSettingsEnabled(ENTITIES_STACKING))
                e.setShouldBeStacked(false);
        }

    }

    /**
     * Players outside an island kill at most all but one entity of a stack on it, so the
     * stack a spawner feeds is never emptied by visitors.
     */
    private static class LastEntityListener implements Listener {

        private final WildStackerPlugin plugin;
        private final Map<UUID, Long> lastMessages = new ConcurrentHashMap<>();

        LastEntityListener(WildStackerPlugin plugin) {
            this.plugin = plugin;
        }

        @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
        public void onEntityUnstack(EntityUnstackEvent e) {
            SettingsHandler settings = plugin.getSettings();
            if (!settings.islandLastEntityEnabled || !(e.getUnstackSource() instanceof Player))
                return;

            StackedEntity stackedEntity = e.getEntity();
            int stackAmount = stackedEntity.getStackAmount();
            if (e.getAmount() < stackAmount || !GeneralUtils.contains(settings.islandLastEntityTypes, stackedEntity))
                return;

            Island island = SuperiorSkyblockAPI.getIslandAt(stackedEntity.getLivingEntity().getLocation());
            if (island == null)
                return;

            Player player = (Player) e.getUnstackSource();
            SuperiorPlayer superiorPlayer = SuperiorSkyblockAPI.getPlayer(player);
            if (superiorPlayer == null || superiorPlayer.hasBypassModeEnabled() || island.isMember(superiorPlayer) ||
                    (settings.islandLastEntityCoop && island.isCoop(superiorPlayer)))
                return;

            if (stackAmount > 1) {
                e.setAmount(stackAmount - 1);
            } else {
                // Cancelling leaves the entity alive with no damage and no death event.
                e.setCancelled(true);
                sendMessage(player, settings.islandLastEntityMessageCooldown);
            }
        }

        private void sendMessage(Player player, long cooldown) {
            String message = Locale.ISLAND_LAST_ENTITY.getMessage();
            if (message == null)
                return;

            long now = System.currentTimeMillis();
            Long last = lastMessages.get(player.getUniqueId());
            if (last != null && now - last < cooldown)
                return;
            lastMessages.put(player.getUniqueId(), now);
            if (lastMessages.size() > 512)
                lastMessages.values().removeIf(time -> now - time > Math.max(cooldown, 1000L));

            ActionBar.send(player, message);
        }

    }

    /**
     * Action bar through Adventure on Paper (looked up once), plain chat elsewhere.
     */
    private static final class ActionBar {

        private static final Object SERIALIZER;
        private static final Method DESERIALIZE;
        private static final Method SEND_ACTION_BAR;

        static {
            Object serializer = null;
            Method deserialize = null;
            Method sendActionBar = null;
            try {
                Class<?> serializerClass = Class.forName("net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer");
                serializer = serializerClass.getMethod("legacySection").invoke(null);
                deserialize = serializerClass.getMethod("deserialize", String.class);
                sendActionBar = Class.forName("net.kyori.adventure.audience.Audience")
                        .getMethod("sendActionBar", Class.forName("net.kyori.adventure.text.Component"));
            } catch (Throwable ignored) {
                serializer = null;
            }
            SERIALIZER = serializer;
            DESERIALIZE = deserialize;
            SEND_ACTION_BAR = sendActionBar;
        }

        static void send(Player player, String message) {
            if (SERIALIZER != null) {
                try {
                    SEND_ACTION_BAR.invoke(player, DESERIALIZE.invoke(SERIALIZER, message));
                    return;
                } catch (Throwable ignored) {
                }
            }
            player.sendMessage(message);
        }

    }

}
