package com.bgsoftware.wildstacker.hooks;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

import javax.annotation.Nullable;

/**
 * The economy is asked for at every use: the plugin which provides it can be reloaded.
 * Only load this class when Vault is enabled.
 */
public final class VaultHook {

    private VaultHook() {
    }

    public static boolean hasEconomy() {
        return getEconomy() != null;
    }

    public static double getMoneyInBank(Player player) {
        Economy economy = getEconomy();
        if (economy == null)
            return 0D;

        if (!economy.hasAccount(player))
            economy.createPlayerAccount(player);

        return economy.getBalance(player);
    }

    public static void withdrawMoney(Player player, double amount) {
        Economy economy = getEconomy();
        if (economy == null)
            return;

        if (!economy.hasAccount(player))
            economy.createPlayerAccount(player);

        economy.withdrawPlayer(player, amount);
    }

    @Nullable
    private static Economy getEconomy() {
        RegisteredServiceProvider<Economy> registration = Bukkit.getServicesManager().getRegistration(Economy.class);
        return registration == null ? null : registration.getProvider();
    }

}
