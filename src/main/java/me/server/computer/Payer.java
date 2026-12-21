package me.server.computer;

import org.bukkit.entity.Player;

/** Pays players. The real one uses Vault; without Vault nobody is paid. */
interface Payer {
    boolean available();

    boolean pay(Player player, double amount);

    String format(double amount);
}
