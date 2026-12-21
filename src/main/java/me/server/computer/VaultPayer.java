package me.server.computer;

import net.milkbowl.vault.economy.Economy;
import org.bukkit.entity.Player;
import org.bukkit.plugin.RegisteredServiceProvider;

/** Only loaded when the Vault plugin is installed. */
final class VaultPayer implements Payer {
    private final OfficeComputers plugin;
    private Economy economy;

    VaultPayer(OfficeComputers plugin) { this.plugin = plugin; }

    /** Looked up late, because the economy plugin may start after this one. */
    private Economy eco() {
        if (economy == null) {
            RegisteredServiceProvider<Economy> rsp =
                    plugin.getServer().getServicesManager().getRegistration(Economy.class);
            if (rsp != null) economy = rsp.getProvider();
        }
        return economy;
    }

    @Override public boolean available() { return eco() != null; }

    @Override public boolean pay(Player player, double amount) {
        Economy e = eco();
        return e != null && e.depositPlayer(player, amount).transactionSuccess();
    }

    @Override public String format(double amount) {
        Economy e = eco();
        return e == null ? "$" + (long) amount : e.format(amount);
    }
}
