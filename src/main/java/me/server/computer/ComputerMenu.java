package me.server.computer;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.List;

/**
 * A chest-style menu that works as the computer screen. Chest menus show up on Java and,
 * through Geyser, on Bedrock too.
 */
final class ComputerMenu implements InventoryHolder {

    enum Kind {
        MAIN("Desktop"), EMAIL("Email"), PROGRAM("Fix the program"), SHEET("Spreadsheet");

        final String title;

        Kind(String title) { this.title = title; }
    }

    // slots in the 27-slot menu
    static final int[] OPTION_SLOTS = {10, 12, 14, 16};
    static final int TASK_SLOT = 4;
    static final int BACK_SLOT = 22;
    static final int MAIN_EMAIL = 11;
    static final int MAIN_PROGRAM = 13;
    static final int MAIN_SHEET = 15;
    static final int MAIN_CLOSE = 22;

    private final Kind kind;
    private final Question question;
    private final long openedAt = System.currentTimeMillis();
    private Inventory inventory;

    private ComputerMenu(Kind kind, Question question) {
        this.kind = kind;
        this.question = question;
    }

    Kind kind() { return kind; }

    Question question() { return question; }

    long openedAt() { return openedAt; }

    @Override public Inventory getInventory() { return inventory; }

    // ------------------------------------------------------------------ opening

    static void openMain(OfficeComputers plugin, Player p) {
        ComputerMenu menu = new ComputerMenu(Kind.MAIN, null);
        Inventory inv = Bukkit.createInventory(menu, 27, Component.text("Computer - Desktop"));
        menu.inventory = inv;
        fill(inv);

        OfficeComputers.Stats s = plugin.stats(p.getUniqueId());
        boolean paid = plugin.payer().available();
        inv.setItem(TASK_SLOT, item(Material.CLOCK, "Today", NamedTextColor.GOLD, NamedTextColor.GRAY, List.of(
                "Paid tasks: " + s.tasks + " / " + plugin.dailyLimit(),
                paid ? "Earned: " + plugin.payer().format(s.earned) : "No economy plugin: practice only")));
        inv.setItem(MAIN_EMAIL, item(Material.WRITABLE_BOOK, "Email", NamedTextColor.AQUA, NamedTextColor.GRAY, List.of(
                "Read an email and pick the best reply.", payLine(plugin, "email"))));
        inv.setItem(MAIN_PROGRAM, item(Material.COMMAND_BLOCK, "Fix a program", NamedTextColor.GREEN, NamedTextColor.GRAY, List.of(
                "Find the bug in some code.", payLine(plugin, "program"))));
        inv.setItem(MAIN_SHEET, item(Material.FILLED_MAP, "Spreadsheet", NamedTextColor.YELLOW, NamedTextColor.GRAY, List.of(
                "Work out the numbers in a table.", payLine(plugin, "spreadsheet"))));
        inv.setItem(MAIN_CLOSE, item(Material.BARRIER, "Shut down", NamedTextColor.RED, NamedTextColor.GRAY, List.of("Close the computer.")));
        p.openInventory(inv);
    }

    private static String payLine(OfficeComputers plugin, String key) {
        return plugin.payer().available() ? "Pay: " + plugin.payer().format(plugin.pay(key)) : "Practice only";
    }

    static void openTask(OfficeComputers plugin, Player p, Kind kind) {
        Question q = plugin.tasks().next(kind);
        ComputerMenu menu = new ComputerMenu(kind, q);
        Inventory inv = Bukkit.createInventory(menu, 27, Component.text("Computer - " + kind.title));
        menu.inventory = inv;
        fill(inv);

        // the task itself
        ItemStack task = new ItemStack(Material.PAPER);
        ItemMeta meta = task.getItemMeta();
        meta.displayName(Component.text(q.title(), NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
        List<Component> lore = new ArrayList<>();
        for (String line : q.lines()) lore.add(plain(line.isEmpty() ? " " : line, NamedTextColor.GRAY));
        lore.add(plain(" ", NamedTextColor.GRAY));
        lore.add(plain(q.prompt(), NamedTextColor.YELLOW));
        meta.lore(lore);
        task.setItemMeta(meta);
        inv.setItem(TASK_SLOT, task);

        // the answers
        for (int i = 0; i < q.options().size() && i < OPTION_SLOTS.length; i++) {
            char letter = (char) ('A' + i);
            inv.setItem(OPTION_SLOTS[i], item(Material.BOOK, "Option " + letter, NamedTextColor.GREEN,
                    NamedTextColor.WHITE, wrap(q.options().get(i), 34)));
        }
        inv.setItem(BACK_SLOT, item(Material.ARROW, "Back", NamedTextColor.YELLOW, NamedTextColor.GRAY,
                List.of("Return to the desktop.")));
        p.openInventory(inv);
    }

    // ------------------------------------------------------------------ helpers

    private static Component plain(String text, NamedTextColor color) {
        return Component.text(text, color).decoration(TextDecoration.ITALIC, false);
    }

    static ItemStack item(Material material, String name, NamedTextColor nameColor, NamedTextColor loreColor,
                          List<String> lore) {
        ItemStack it = new ItemStack(material);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(plain(name, nameColor));
        if (lore != null && !lore.isEmpty()) {
            List<Component> lines = new ArrayList<>();
            for (String s : lore) lines.add(plain(s, loreColor));
            meta.lore(lines);
        }
        it.setItemMeta(meta);
        return it;
    }

    private static void fill(Inventory inv) {
        ItemStack pane = new ItemStack(Material.GRAY_STAINED_GLASS_PANE);
        ItemMeta meta = pane.getItemMeta();
        meta.displayName(Component.text(" "));
        pane.setItemMeta(meta);
        for (int i = 0; i < inv.getSize(); i++) inv.setItem(i, pane);
    }

    /** Splits text into lines of about the given width, on word boundaries. */
    static List<String> wrap(String text, int width) {
        List<String> out = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split("\\s+")) {
            if (word.isEmpty()) continue;
            if (line.length() > 0 && line.length() + 1 + word.length() > width) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (line.length() > 0) line.append(' ');
            line.append(word);
        }
        if (line.length() > 0) out.add(line.toString());
        return out;
    }
}
