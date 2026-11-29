package com.bgsoftware.wildstacker.nms.v26_3.hologram;

import com.bgsoftware.wildstacker.utils.holograms.Hologram;
import com.bgsoftware.wildstacker.utils.holograms.HologramStyle;
import com.bgsoftware.wildstacker.utils.holograms.PacketDisplay;
import com.mojang.math.Transformation;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundAddEntityPacket;
import net.minecraft.network.protocol.game.ClientboundBundlePacket;
import net.minecraft.network.protocol.game.ClientboundRemoveEntitiesPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityDataPacket;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.phys.Vec3;
import org.bukkit.ChatColor;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.util.CraftChatMessage;
import org.bukkit.entity.Player;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import javax.annotation.Nullable;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * A stack hologram drawn by a text display that only the clients know about: nothing to tick, track or save
 * on the server. It is sent once it has a text, then only the text is sent again when it changes.
 * Shown to the players that have its chunk, or to one player only (owner).
 */
public final class PacketHologram implements Hologram, PacketDisplay {

    // The armor stand holograms drew their name tag from 0.5 above their feet downwards, one line of
    // 9 px x 0.025. A text display draws upwards from its position: start where that text ended.
    private static final double TEXT_BOTTOM = 0.5D - 9 * 0.025D;
    private static final float BLOCKS_PER_PIXEL = 0.025F;
    // Culling box: the client skips the text when this box is off screen.
    private static final float CULLING_HEIGHT = 0.3F;

    private final World world;
    private final int chunkX;
    private final int chunkZ;
    private final float maxWidth;
    @Nullable
    private final Player owner;
    private final int entityId;
    private final Display.TextDisplay display;
    private final ClientboundAddEntityPacket addPacket;
    private final Packet<ClientGamePacketListener> removePacket;

    // Guarded by this.
    private Packet<ClientGamePacketListener> spawnPacket;
    private boolean shown = false;
    private boolean removed = false;

    /**
     * @param maxWidth Widest the text may be, in blocks: a longer text is drawn smaller (0 = any width).
     * @param owner    The only player that sees it, or null for every player that has the chunk.
     */
    public PacketHologram(Location location, HologramStyle style, float maxWidth, @Nullable Player owner) {
        ServerLevel serverLevel = ((CraftWorld) location.getWorld()).getHandle();

        // Never added to the world: only used to build the data the client needs, with the server's own codecs.
        this.display = new Display.TextDisplay(EntityTypes.TEXT_DISPLAY, serverLevel);
        display.setBillboardConstraints(billboard(style.getBillboard()));
        display.getEntityData().set(Display.TextDisplay.DATA_BACKGROUND_COLOR_ID, style.getBackground());
        byte flags = 0;
        if (style.hasShadow())
            flags |= Display.TextDisplay.FLAG_SHADOW;
        if (style.isSeeThrough())
            flags |= Display.TextDisplay.FLAG_SEE_THROUGH;
        display.setFlags(flags);
        display.setViewRange(style.getViewDistance() / 64F);
        display.setHeight(CULLING_HEIGHT);

        this.world = location.getWorld();
        this.chunkX = location.getBlockX() >> 4;
        this.chunkZ = location.getBlockZ() >> 4;
        this.maxWidth = maxWidth;
        this.owner = owner;
        this.entityId = display.getId();

        this.addPacket = new ClientboundAddEntityPacket(entityId, display.getUUID(), location.getX(),
                location.getY() + TEXT_BOTTOM, location.getZ(), 0F, 0F, EntityTypes.TEXT_DISPLAY, 0, Vec3.ZERO, 0D);
        this.removePacket = new ClientboundRemoveEntitiesPacket(entityId);
    }

    @Override
    public synchronized void setHologramName(String name) {
        Component text = CraftChatMessage.fromStringOrNull(name);
        display.setText(text == null ? Component.empty() : text);

        float width = textWidth(name == null ? "" : name) * BLOCKS_PER_PIXEL;
        float scale = maxWidth > 0 && width > maxWidth ? maxWidth / width : 1F;
        display.setTransformation(new Transformation(new Vector3f(), new Quaternionf(),
                new Vector3f(scale, scale, scale), new Quaternionf()));
        display.setWidth(Math.max(0.5F, width * scale));
        display.setHeight(CULLING_HEIGHT * scale);

        SynchedEntityData entityData = display.getEntityData();
        List<SynchedEntityData.DataValue<?>> changed = entityData.packDirty();
        this.spawnPacket = new ClientboundBundlePacket(List.of(addPacket,
                new ClientboundSetEntityDataPacket(entityId, entityData.getNonDefaultValues())));

        if (removed)
            return;

        if (!shown) {
            shown = true;
            send(viewers(), spawnPacket);
        } else if (changed != null && !changed.isEmpty()) {
            send(viewers(), new ClientboundSetEntityDataPacket(entityId, changed));
        }
    }

    @Override
    public synchronized void removeHologram() {
        if (removed)
            return;
        removed = true;
        if (shown)
            send(viewers(), removePacket);
    }

    @Override
    public synchronized void show(Player player) {
        if (shown && !removed && isViewer(player))
            ChunkViewers.send(player, spawnPacket);
    }

    @Override
    public synchronized void hide(Player player) {
        if (shown && !removed && isViewer(player))
            ChunkViewers.send(player, removePacket);
    }

    @Override
    public synchronized void showToViewers() {
        if (shown && !removed)
            send(viewers(), spawnPacket);
    }

    @Override
    public synchronized void hideFromViewers() {
        if (shown && !removed)
            send(viewers(), removePacket);
    }

    private boolean isViewer(Player player) {
        return owner == null || owner.getUniqueId().equals(player.getUniqueId());
    }

    private Collection<Player> viewers() {
        if (owner != null)
            return owner.isOnline() ? Collections.singletonList(owner) : Collections.emptyList();
        return ChunkViewers.of(world, chunkX, chunkZ);
    }

    private static void send(Collection<Player> players, Packet<?> packet) {
        for (Player player : players)
            ChunkViewers.send(player, packet);
    }

    private static Display.BillboardConstraints billboard(String name) {
        try {
            return Display.BillboardConstraints.valueOf(name.toUpperCase(Locale.ENGLISH));
        } catch (IllegalArgumentException | NullPointerException error) {
            return Display.BillboardConstraints.VERTICAL;
        }
    }

    /**
     * Width in pixels of the text in the default font (advance of each character, bold adds one).
     */
    static int textWidth(String name) {
        boolean bold = name.contains(ChatColor.COLOR_CHAR + "l") || name.contains(ChatColor.COLOR_CHAR + "L");
        String plain = ChatColor.stripColor(name);
        int width = 0;
        for (int i = 0; i < plain.length(); i++)
            width += charWidth(plain.charAt(i)) + (bold ? 1 : 0);
        return Math.max(0, width - 1);
    }

    private static int charWidth(char c) {
        switch (c) {
            case '!': case '\'': case ',': case '.': case ':': case ';': case '|': case 'i':
                return 2;
            case '`': case 'l':
                return 3;
            case ' ': case '"': case '(': case ')': case '*': case 'I': case '[': case ']': case 't': case '{': case '}':
                return 4;
            case '<': case '>': case 'f': case 'k':
                return 5;
            case '@': case '~':
                return 7;
            default:
                return 6;
        }
    }

}
