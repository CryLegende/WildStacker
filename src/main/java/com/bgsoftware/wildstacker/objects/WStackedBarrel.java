package com.bgsoftware.wildstacker.objects;

import com.bgsoftware.wildstacker.WildStackerPlugin;
import com.bgsoftware.wildstacker.api.enums.SpawnCause;
import com.bgsoftware.wildstacker.api.enums.StackCheckResult;
import com.bgsoftware.wildstacker.api.enums.StackResult;
import com.bgsoftware.wildstacker.api.enums.UnstackResult;
import com.bgsoftware.wildstacker.api.objects.StackedBarrel;
import com.bgsoftware.wildstacker.api.objects.StackedObject;
import com.bgsoftware.wildstacker.listeners.BarrelAimListener;
import com.bgsoftware.wildstacker.utils.GeneralUtils;
import com.bgsoftware.wildstacker.utils.ServerVersion;
import com.bgsoftware.wildstacker.utils.events.EventsCaller;
import com.bgsoftware.wildstacker.utils.holograms.PacketDisplay;
import com.bgsoftware.wildstacker.utils.items.ItemUtils;
import com.bgsoftware.wildstacker.utils.particles.ParticleWrapper;
import com.bgsoftware.wildstacker.utils.threads.Executor;
import com.bgsoftware.wildstacker.utils.threads.StackService;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.HumanEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

public final class WStackedBarrel extends WStackedHologramObject<Block> implements StackedBarrel {

    private final List<Inventory> linkedInventories = new ArrayList<>();

    private final ItemStack barrelItem;
    private ArmorStand blockDisplay;
    // Client-side block, on server versions that have one (no server entity then). One per barrel, so its
    // entity id never changes and sending it again replaces it on the client. Guarded by this.
    private PacketDisplay packetDisplay;
    private boolean packetDisplayShown = false;

    public WStackedBarrel(Block block, ItemStack itemStack) {
        this(block, itemStack, 1);
    }

    public WStackedBarrel(Block block, ItemStack itemStack, int stackAmount) {
        super(block, stackAmount);
        this.barrelItem = itemStack;
        setCachedDisplayName(ItemUtils.getFormattedType(barrelItem));
    }

    public static StackedBarrel of(Block block) {
        return plugin.getSystemManager().getStackedBarrel(block);
    }

    public static StackedBarrel of(Location location) {
        return plugin.getSystemManager().getStackedBarrel(location);
    }

    @Override
    public Block getBlock() {
        return object;
    }

    @Override
    public Material getType() {
        return barrelItem.getType();
    }

    @Override
    public short getData() {
        return barrelItem.getDurability();
    }

    @Override
    public synchronized void createDisplayBlock() {
        Location location = getLocation();

        removeDisplayBlock();

        if (location.getBlock().getType() != Material.CAULDRON)
            return;

        if (this.packetDisplay == null)
            this.packetDisplay = plugin.getNMSEntities().createBarrelDisplay(location, barrelItem,
                    plugin.getSettings().barrelsDisplayDistance);

        if (this.packetDisplay != null) {
            this.packetDisplayShown = true;
            // Players that already have the chunk. The others get it with the chunk (PaperChunksHook).
            this.packetDisplay.showToViewers();
            return;
        }

        this.blockDisplay = plugin.getNMSEntities().createEntity(location.add(0.5, 0, 0.5),
                ArmorStand.class, SpawnCause.CUSTOM, entity -> {
                    ArmorStand armorStand = (ArmorStand) entity;
                    armorStand.setVisible(false);
                    armorStand.setSmall(true);
                    armorStand.setGravity(false);
                    armorStand.setHelmet(barrelItem);
                    plugin.getNMSEntities().setCustomName(armorStand, "BlockDisplay");
                    plugin.getNMSEntities().setCustomNameVisible(armorStand, false);
                    return true;
                }, null);
    }

    @Override
    public synchronized void removeDisplayBlock() {
        if (this.packetDisplayShown) {
            this.packetDisplayShown = false;
            this.packetDisplay.hideFromViewers();
        }

        ArmorStand blockDisplay = this.blockDisplay;
        if (blockDisplay == null)
            return;

        this.blockDisplay = null;

        if (ServerVersion.isAtLeast(ServerVersion.v1_17) && !Bukkit.isPrimaryThread()) {
            Executor.sync(blockDisplay::remove);
        } else {
            blockDisplay.remove();
        }
    }

    // A cauldron is one block wide: its hologram never gets wider, so neighbours never overlap.
    private static final float HOLOGRAM_MAX_WIDTH = 0.9F;

    @Override
    protected float getHologramMaxWidth() {
        return HOLOGRAM_MAX_WIDTH;
    }

    @Override
    public ArmorStand getDisplayBlock() {
        return blockDisplay;
    }

    /**
     * Send the client-side block to a player that just received this barrel's chunk.
     */
    public synchronized void showDisplayBlock(Player player) {
        if (this.packetDisplayShown)
            this.packetDisplay.show(player);
    }

    /**
     * Remove the client-side block from a player whose client dropped this barrel's chunk.
     */
    public synchronized void hideDisplayBlock(Player player) {
        if (this.packetDisplayShown)
            this.packetDisplay.hide(player);
    }

    @Override
    public ItemStack getBarrelItem(int amount) {
        ItemStack itemStack = barrelItem.clone();

        if (plugin.getSettings().dropStackedItem) {
            itemStack = ItemUtils.setSpawnerItemAmount(itemStack, amount);
            itemStack.setAmount(1);

            ItemMeta itemMeta = itemStack.getItemMeta();
            itemMeta.setDisplayName(WildStackerPlugin.getPlugin().getSettings().giveItemName
                    .replace("{0}", amount + "")
                    .replace("{1}", ItemUtils.getFormattedType(new ItemStack(getType())))
                    .replace("{2}", "Barrel")
            );

            itemStack.setItemMeta(itemMeta);
        } else {
            itemStack.setAmount(amount);
        }

        return itemStack;
    }

    @Override
    public Location getLocation() {
        return object.getLocation();
    }

    @Override
    public Chunk getChunk() {
        return getLocation().getChunk();
    }

    @Override
    public int getStackLimit() {
        int limit = plugin.getSettings().barrelsLimits.getOrDefault(barrelItem.getType(), Integer.MAX_VALUE);
        return limit < 1 ? Integer.MAX_VALUE : limit;
    }

    @Override
    public int getMergeRadius() {
        int radius = plugin.getSettings().barrelsMergeRadius.getOrDefault(barrelItem.getType(), 0);
        return radius < 1 ? 0 : radius;
    }

    @Override
    public boolean isBlacklisted() {
        return plugin.getSettings().blacklistedBarrels.contains(barrelItem.getType());
    }

    @Override
    public boolean isWhitelisted() {
        return plugin.getSettings().whitelistedBarrels.size() == 0 ||
                plugin.getSettings().whitelistedBarrels.contains(barrelItem.getType());
    }

    @Override
    public boolean isWorldDisabled() {
        return plugin.getSettings().barrelsDisabledWorlds.contains(object.getWorld().getName());
    }

    @Override
    public boolean isCached() {
        return plugin.getSettings().barrelsStackingEnabled && super.isCached();
    }

    @Override
    public void remove() {
        if (!Bukkit.isPrimaryThread()) {
            Executor.sync(this::remove);
            return;
        }

        plugin.getSystemManager().removeStackObject(this);

        plugin.getDataHandler().deleteBarrel(getLocation());

        removeHologram();
        removeDisplayBlock();
        BarrelAimListener.forget(this);

        List<HumanEntity> viewers = new ArrayList<>();
        linkedInventories.forEach(i -> viewers.addAll(i.getViewers()));

        viewers.forEach(HumanEntity::closeInventory);

        linkedInventories.clear();
    }

    @Override
    public void updateName() {
        if (!Bukkit.isPrimaryThread()) {
            Executor.sync(this::updateName);
            return;
        }

        if (getStackAmount() > 0)
            BarrelAimListener.refresh(this);

        String customName = plugin.getSettings().barrelsCustomName;

        if (customName.isEmpty())
            return;

        int amount = getStackAmount();

        if (amount < 1) {
            removeHologram();
            return;
        }

        customName = plugin.getSettings().barrelsNameBuilder.build(this);
        setHologramName(customName, true);
    }

    @Override
    public StackCheckResult runStackCheck(StackedObject stackedObject) {
        if (!plugin.getSettings().barrelsStackingEnabled)
            return StackCheckResult.NOT_ENABLED;

        return super.runStackCheck(stackedObject);
    }

    @Override
    public Optional<Block> runStack() {
        if (getStackLimit() <= 1)
            return Optional.empty();

        Chunk chunk = getChunk();

        boolean chunkMerge = plugin.getSettings().chunkMergeBarrels;
        Location blockLocation = getLocation();

        Stream<StackedBarrel> barrelStream;

        if (chunkMerge) {
            barrelStream = plugin.getSystemManager().getStackedBarrels(chunk).stream();
        } else {
            int range = getMergeRadius();

            if (range <= 0)
                return Optional.empty();

            barrelStream = plugin.getDataHandler().stackedBarrelStore.collectInRange(blockLocation, range).stream();
        }

        Optional<StackedBarrel> barrelOptional = GeneralUtils.getClosest(blockLocation, barrelStream
                .filter(stackedBarrel -> runStackCheck(stackedBarrel) == StackCheckResult.SUCCESS));

        if (barrelOptional.isPresent()) {
            StackedBarrel targetBarrel = barrelOptional.get();

            StackResult stackResult = runStack(targetBarrel);

            if (stackResult == StackResult.SUCCESS) {
                return barrelOptional.map(StackedBarrel::getBlock);
            }
        }

        return Optional.empty();
    }

    @Override
    public StackResult runStack(StackedObject stackedObject) {
        if (!StackService.canStackFromThread())
            return StackResult.THREAD_CATCHER;

        if (runStackCheck(stackedObject) != StackCheckResult.SUCCESS)
            return StackResult.NOT_SIMILAR;

        StackedBarrel targetBarrel = (StackedBarrel) stackedObject;

        if (!EventsCaller.callBarrelStackEvent(targetBarrel, this))
            return StackResult.EVENT_CANCELLED;

        targetBarrel.increaseStackAmount(getStackAmount(), true);

        this.remove();

        spawnStackParticle(true);

        return StackResult.SUCCESS;
    }

    @Override
    public UnstackResult runUnstack(int amount, Entity entity) {
        if (!EventsCaller.callBarrelUnstackEvent(this, entity, amount))
            return UnstackResult.EVENT_CANCELLED;

        int newStackAmount = decreaseStackAmount(amount, true);

        if (newStackAmount < 1)
            remove();

        return UnstackResult.SUCCESS;
    }

    @Override
    public boolean isSimilar(StackedObject stackedObject) {
        return stackedObject instanceof StackedBarrel && getType() == ((StackedBarrel) stackedObject).getType() &&
                getData() == ((StackedBarrel) stackedObject).getData();
    }

    @Override
    public void spawnStackParticle(boolean checkEnabled) {
        if (!checkEnabled || plugin.getSettings().barrelsParticlesEnabled) {
            Location location = getLocation();
            for (ParticleWrapper particleWrapper : plugin.getSettings().barrelsParticles)
                particleWrapper.spawnParticle(location);
        }
    }

    @Override
    public World getWorld() {
        return object.getWorld();
    }

    @Override
    public int hashCode() {
        return getLocation().hashCode();
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof StackedBarrel ? getLocation().equals(((StackedBarrel) obj).getLocation()) : super.equals(obj);
    }

    @Override
    public String toString() {
        return String.format("StackedBarrel{location=%s,amount=%s,type=%s,data=%s}", getLocation(), getStackAmount(), getType().name(), getData());
    }

    public void linkInventory(Inventory inventory) {
        this.linkedInventories.add(inventory);
    }

    public void unlinkInventory(Inventory inventory) {
        this.linkedInventories.remove(inventory);
    }

}
