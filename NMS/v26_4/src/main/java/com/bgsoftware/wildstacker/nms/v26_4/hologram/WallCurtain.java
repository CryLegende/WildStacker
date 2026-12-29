package com.bgsoftware.wildstacker.nms.v26_4.hologram;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.Display;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import javax.annotation.Nullable;
import java.lang.reflect.Field;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Has a player's client stop drawing the barrels and the names that walls hide from him: how far they are drawn goes to nothing, then
 * back. They stay on his client, and keep being kept up to date: nothing is to be sent again but that.
 * <p>
 * It listens to what {@link ChunkViewers} sends.
 */
final class WallCurtain {

    private static final EntityDataAccessor<Float> RANGE = accessor(Display.class, "DATA_VIEW_RANGE_ID");
    private static final EntityDataAccessor<Float> WIDTH = accessor(Display.class, "DATA_WIDTH_ID");
    private static final EntityDataAccessor<Float> HEIGHT = accessor(Display.class, "DATA_HEIGHT_ID");
    private static final EntityDataAccessor<Byte> STYLE = accessor(Display.TextDisplay.class, "DATA_STYLE_FLAGS_ID");

    /** Nothing is ever hidden on a server where one of them is not found. */
    private static final boolean READY = RANGE != null && WIDTH != null && HEIGHT != null && STYLE != null;

    private static final Walls WALLS = new Walls(WildStackerPlugin.getPlugin());
    private static final Map<UUID, Map<Integer, Shown>> PLAYERS = new ConcurrentHashMap<>();

    static {
        if (READY)
            Bukkit.getScheduler().runTaskTimer(WildStackerPlugin.getPlugin(), () -> WallCurtain.tick(), 1L, 1L);
    }

    /** A display a player has on his client. */
    private static final class Shown {
        private final double x;
        private final double y;
        private final double z;
        private volatile float range = 1F;
        private volatile float width;
        private volatile float height;
        private volatile boolean dark;
        /** A text made to be read through blocks. */
        private volatile boolean seenThrough;

        private Shown(double x, double y, double z) {
            this.x = x;
            this.y = y;
            this.z = z;
        }

        private double[] box() {
            double aside = Math.max(0.5D, width / 2D);
            return new double[]{x - aside, y, z - aside, x + aside, y + Math.max(0.3D, height), z + aside};
        }
    }

    private WallCurtain() {
    }

    @Nullable
    @SuppressWarnings("unchecked")
    private static <T> EntityDataAccessor<T> accessor(Class<?> owner, String name) {
        try {
            Field field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return (EntityDataAccessor<T>) field.get(null);
        } catch (ReflectiveOperationException | RuntimeException error) {
            return null;
        }
    }

    static void sent(Player player, Packet<?> packet) {
        if (!READY)
            return;
        if (packet instanceof ClientboundBundlePacket bundle) {
            for (Packet<?> part : bundle.subPackets())
                sent(player, part);
        } else if (packet instanceof ClientboundAddEntityPacket add) {
            WALLS.forget(player.getUniqueId(), add.getId());
            PLAYERS.computeIfAbsent(player.getUniqueId(), id -> new ConcurrentHashMap<>()).put(add.getId(), new Shown(add.getX(), add.getY(), add.getZ()));
        } else if (packet instanceof ClientboundSetEntityDataPacket data) {
            Map<Integer, Shown> his = PLAYERS.get(player.getUniqueId());
            Shown shown = his == null ? null : his.get(data.id());
            if (shown != null)
                read(player, data, shown);
        } else if (packet instanceof ClientboundRemoveEntitiesPacket remove) {
            Map<Integer, Shown> his = PLAYERS.get(player.getUniqueId());
            for (int id : remove.entityIds()) {
                if (his != null && his.remove(id) != null)
                    WALLS.forget(player.getUniqueId(), id);
            }
        }
    }

    private static void read(Player player, ClientboundSetEntityDataPacket data, Shown shown) {
        boolean ranged = false;
        for (SynchedEntityData.DataValue<?> value : data.packedItems()) {
            if (value.id() == RANGE.id() && value.value() instanceof Float range) {
                shown.range = range;
                ranged = true;
            } else if (value.id() == WIDTH.id() && value.value() instanceof Float width) {
                shown.width = width;
            } else if (value.id() == HEIGHT.id() && value.value() instanceof Float height) {
                shown.height = height;
            } else if (value.id() == STYLE.id() && value.value() instanceof Byte flags) {
                shown.seenThrough = (flags & Display.TextDisplay.FLAG_SEE_THROUGH) != 0;
            }
        }
        // the first time one is asked for, its box is given to the server
        if (!shown.seenThrough)
            WALLS.hides(player, data.id(), shown::box);
        if (ranged && shown.dark)
            draw(player, data.id(), 0F);
    }

    private static void tick() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            int[] changes = WALLS.changes(player);
            Map<Integer, Shown> his = changes.length == 0 ? null : PLAYERS.get(player.getUniqueId());
            if (his == null)
                continue;
            for (int id : changes) {
                Shown shown = his.get(id);
                boolean dark = shown != null && WALLS.hides(player, id, shown::box);
                if (shown != null && shown.dark != dark) {
                    shown.dark = dark;
                    draw(player, id, dark ? 0F : shown.range);
                }
            }
        }
        if (PLAYERS.size() > Bukkit.getOnlinePlayers().size()) {
            PLAYERS.keySet().removeIf(id -> {
                boolean gone = Bukkit.getPlayer(id) == null;
                if (gone)
                    WALLS.forget(id);
                return gone;
            });
        }
    }

    private static void draw(Player player, int id, float range) {
        ChunkViewers.sendQuietly(player, new ClientboundSetEntityDataPacket(id, List.of(SynchedEntityData.DataValue.create(RANGE, range))));
    }

}
