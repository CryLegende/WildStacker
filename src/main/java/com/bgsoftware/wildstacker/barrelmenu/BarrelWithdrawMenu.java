package com.bgsoftware.wildstacker.barrelmenu;

import com.bgsoftware.wildstacker.api.enums.UnstackResult;
import com.bgsoftware.wildstacker.api.objects.StackedBarrel;
import com.bgsoftware.wildstacker.menu.WildMenu;
import com.bgsoftware.wildstacker.utils.items.ItemUtils;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.Locale;
import java.util.Map;

/**
 * Good for one withdrawal: the first click on a button uses it up, the next ones, even in the same tick, take nothing.
 * The stock is read again at the click, on the thread of the world of the barrel, and the withdrawal is a normal
 * unstack: two players on the same barrel cannot take more than it holds.
 */
public final class BarrelWithdrawMenu extends WildMenu {

    private final BarrelMenuManager manager;
    private final BarrelMenuSettings settings;
    private final BarrelMenuMessages messages;
    private final Block block;
    private final Material material;
    private boolean used;

    BarrelWithdrawMenu(BarrelMenuManager manager, Player player, Block block, Material material, int stock) {
        super("barrelWithdraw");
        this.manager = manager;
        this.settings = manager.settings();
        this.messages = manager.messages();
        this.block = block;
        this.material = material;
        this.inventory = Bukkit.createInventory(this, settings.size(), messages.title());

        String blockName = manager.blockName(material);

        if (settings.filler() != null) {
            ItemStack filler = new ItemStack(settings.filler());
            filler.editMeta(meta -> {
                meta.displayName(Component.space());
                meta.setHideTooltip(true);
            });
            for (int slot = 0; slot < settings.size(); slot++)
                inventory.setItem(slot, filler);
        }

        if (settings.infoSlot() >= 0 && settings.infoSlot() < settings.size())
            inventory.setItem(settings.infoSlot(), createInfo(blockName, stock));

        int space = getFreeSpace(player);
        for (Map.Entry<Integer, BarrelMenuSettings.Button> entry : settings.buttons().entrySet()) {
            BarrelMenuSettings.Button button = entry.getValue();
            int amount = Math.min(getWanted(button, stock), space);
            inventory.setItem(entry.getKey(), createItem(button.material() == null ? material : button.material(), button.amount(),
                    "menu.buttons." + button.id(),
                    "%block_name%", blockName,
                    "%block_amount%", String.valueOf(stock),
                    "%withdraw_amount%", String.valueOf(amount),
                    "%block_amount_after%", String.valueOf(stock - amount)));
        }
    }

    private ItemStack createInfo(String blockName, int stock) {
        BigDecimal levels = Islands.levels(block.getLocation(), material, stock);
        return createItem(material, 1, levels.signum() > 0 ? "menu.info" : "menu.info-no-level",
                "%block_name%", blockName,
                "%block_amount%", formatNumber(BigDecimal.valueOf(stock)),
                "%levels%", formatNumber(levels));
    }

    private ItemStack createItem(Material type, int amount, String path, String... placeholders) {
        ItemStack itemStack = new ItemStack(type, amount);
        itemStack.editMeta(meta -> {
            meta.displayName(messages.itemName(path, placeholders));
            meta.lore(messages.itemLore(path, placeholders));
        });
        return itemStack;
    }

    /** 12480.50 is written "12 480,5". */
    static String formatNumber(BigDecimal value) {
        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.ROOT);
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        DecimalFormat format = new DecimalFormat("#,##0.##", symbols);
        format.setRoundingMode(RoundingMode.HALF_UP);
        return format.format(value);
    }

    @Override
    public Inventory getInventory() {
        return inventory;
    }

    @Override
    public void onPlayerClick(InventoryClickEvent e) {
        BarrelMenuSettings.Button button = settings.buttons().get(e.getRawSlot());
        if (button != null && !used)
            withdraw((Player) e.getWhoClicked(), button);
    }

    @Override
    public void onMenuClose(InventoryCloseEvent e) {
    }

    private void withdraw(Player player, BarrelMenuSettings.Button button) {
        // Same world as the barrel: the click runs on the thread which ticks the barrel
        Location center = block.getLocation().add(0.5, 0.5, 0.5);
        if (player.getWorld() != block.getWorld() || player.getLocation().distanceSquared(center) > settings.maxDistanceSquared()) {
            manager.debug(player.getName() + " est trop loin du tonneau " + position(block) + ", menu fermé.");
            close(player);
            return;
        }

        StackedBarrel barrel = plugin.getSystemManager().isStackedBarrel(block) ? plugin.getSystemManager().getStackedBarrel(block) : null;
        int stock = barrel == null ? 0 : barrel.getStackAmount();
        if (stock <= 0) {
            refuse(player, "barrel-gone");
            manager.debug(player.getName() + " a cliqué sur un tonneau qui n'existe plus (" + position(block) + ").");
            if (settings.debug())
                manager.alertStaff(messages.component("alerts.barrel-gone", "%player%", player.getName(), "%location%",
                        block.getWorld().getName() + " (" + block.getX() + ", " + block.getY() + ", " + block.getZ() + ")"), false);
            return;
        }

        if (barrel.getType() != material) {
            refuse(player, "invalid-block");
            return;
        }

        if (!Islands.canUse(player, block.getLocation())) {
            refuse(player, "no-island");
            return;
        }

        int wanted = getWanted(button, stock);
        int amount = Math.min(wanted, getFreeSpace(player));
        if (amount <= 0) {
            refuse(player, "full-inventory");
            return;
        }

        close(player);

        // SuperiorSkyblock2 updates the worth and the level of the island on this event, or cancels it (role without the right)
        if (barrel.runUnstack(amount, player) != UnstackResult.SUCCESS) {
            manager.debug("Retrait de " + amount + " " + material.name() + " annulé pour " + player.getName() + " (" + position(block) + ").");
            return;
        }

        int left = barrel.getStackAmount();
        if (left <= 0 && block.getType() == Material.CAULDRON)
            block.setType(Material.AIR);

        int maxStackSize = material.getMaxStackSize();
        for (int given = 0; given < amount; given += maxStackSize)
            ItemUtils.giveItem(new ItemStack(material, Math.min(maxStackSize, amount - given)), player);

        // The message says the rest stayed in the barrel: only when the button asked for more
        if (button.withdraw() != BarrelMenuSettings.Withdraw.INVENTORY && amount < wanted)
            messages.send(player, "full-inventory");

        int rest = amount % maxStackSize;
        messages.send(player, "remove-block",
                "%amount%", String.valueOf(amount),
                "%stack%", messages.raw(rest == 0 ? "stacks" : "stacks-with-rest",
                        "%stacks%", String.valueOf(amount / maxStackSize), "%rest%", String.valueOf(rest)),
                "%block_name%", manager.blockName(material));
        play(player, settings.withdrawSound());

        boolean important = amount >= settings.importantWithdrawal();
        String details = amount + " " + material.name() + ", " + position(block) + ", reste " + left;
        manager.logWithdrawal(player.getName() + " -> retrait (" + details + (important ? ", important" : "") + ")");
        // A trace and not a failure: as a warning, the staff would be alerted
        if (important)
            plugin.getLogger().info("Gros retrait : " + player.getName() + " a retiré " + details + ".");
        if (settings.alertWithdrawals())
            manager.alertStaff(messages.component("alerts.withdrawal",
                    "%player%", player.getName(),
                    "%amount%", String.valueOf(amount),
                    "%block%", material.name(),
                    "%x%", String.valueOf(block.getX()),
                    "%y%", String.valueOf(block.getY()),
                    "%z%", String.valueOf(block.getZ()),
                    "%left%", String.valueOf(left)), true);
    }

    private void refuse(Player player, String message) {
        messages.send(player, message);
        play(player, settings.refusalSound());
        close(player);
    }

    private static void play(Player player, Sound sound) {
        if (sound != null)
            player.playSound(sound);
    }

    /** Uses the menu up, and closes it in the next tick: closing it while the click is handled is not safe. */
    private void close(Player player) {
        used = true;
        player.getScheduler().run(plugin, task -> {
            if (player.getOpenInventory().getTopInventory().getHolder(false) == this)
                player.closeInventory();
        }, null);
    }

    private int getWanted(BarrelMenuSettings.Button button, int stock) {
        return button.withdraw() != BarrelMenuSettings.Withdraw.STACKS ? stock :
                (int) Math.min((long) button.stacks() * material.getMaxStackSize(), stock);
    }

    /** Room for this block in the inventory, without the armor and the off hand, like addItem. */
    private int getFreeSpace(Player player) {
        ItemStack reference = new ItemStack(material);
        int space = 0;
        for (ItemStack itemStack : player.getInventory().getStorageContents()) {
            if (itemStack == null || itemStack.isEmpty())
                space += material.getMaxStackSize();
            else if (itemStack.isSimilar(reference))
                space += Math.max(0, itemStack.getMaxStackSize() - itemStack.getAmount());
        }
        return space;
    }

    static String position(Block block) {
        return block.getWorld().getName() + " " + block.getX() + " " + block.getY() + " " + block.getZ();
    }

}
