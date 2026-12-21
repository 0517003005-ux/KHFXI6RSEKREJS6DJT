package me.server.computer;

import org.bukkit.entity.Player;

final class NoPayer implements Payer {
    @Override public boolean available() { return false; }

    @Override public boolean pay(Player player, double amount) { return false; }

    @Override public String format(double amount) { return "$" + (long) amount; }
}
