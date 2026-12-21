package me.server.computer;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Sound;
import org.bukkit.block.Block;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class OfficeComputers extends JavaPlugin implements CommandExecutor, TabCompleter {

    /** What a player has done today. Kept in memory, so it starts fresh after a restart. */
    static final class Stats {
        LocalDate day;
        int tasks;
        double earned;
    }

    private NamespacedKey computerKey;
    private Payer payer = new NoPayer();
    private Tasks tasks;
    private ZoneId zone = ZoneId.of("Asia/Jakarta");
    private final Set<String> computers = new HashSet<>();
    private final Map<UUID, Stats> stats = new HashMap<>();
    private File computersFile;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        computerKey = new NamespacedKey(this, "computer");
        computersFile = new File(getDataFolder(), "computers.yml");
        loadAll();
        getServer().getPluginManager().registerEvents(new ComputerListener(this), this);
        if (getCommand("computer") != null) {
            getCommand("computer").setExecutor(this);
            getCommand("computer").setTabCompleter(this);
        }
        getLogger().info("OfficeComputers ready. " + computers.size() + " computer(s) placed.");
    }

    @Override
    public void onDisable() { saveComputers(); }

    /** Reads the config, the placed computers and the economy again. */
    private void loadAll() {
        reloadConfig();
        try {
            zone = ZoneId.of(getConfig().getString("timezone", "Asia/Jakarta"));
        } catch (Exception ex) {
            getLogger().warning("Unknown timezone in config.yml, using Asia/Jakarta.");
            zone = ZoneId.of("Asia/Jakarta");
        }
        if (tasks == null) tasks = new Tasks(this);
        else tasks.reload();

        payer = new NoPayer();
        if (getServer().getPluginManager().isPluginEnabled("Vault")) {
            try {
                payer = new VaultPayer(this);
            } catch (Throwable t) {
                getLogger().warning("Vault is installed but could not be used: " + t.getMessage());
            }
        } else {
            getLogger().info("Vault not found: computers work, but nobody is paid.");
        }

        computers.clear();
        computers.addAll(YamlConfiguration.loadConfiguration(computersFile).getStringList("computers"));
    }

    // ---------------------------------------------------------------- accessors

    Payer payer() { return payer; }

    Tasks tasks() { return tasks; }

    double pay(String key) { return getConfig().getDouble("pay." + key, 20); }

    int dailyLimit() { return getConfig().getInt("daily-paid-task-limit", 40); }

    Stats stats(UUID id) {
        Stats s = stats.computeIfAbsent(id, k -> new Stats());
        LocalDate today = LocalDate.now(zone);
        if (!today.equals(s.day)) {
            s.day = today;
            s.tasks = 0;
            s.earned = 0;
        }
        return s;
    }

    // ------------------------------------------------------- placed computers

    private static String key(Block b) {
        return b.getWorld().getName() + ";" + b.getX() + ";" + b.getY() + ";" + b.getZ();
    }

    boolean isComputer(Block b) { return computers.contains(key(b)); }

    void addComputer(Block b) {
        computers.add(key(b));
        saveComputers();
    }

    void removeComputer(Block b) {
        computers.remove(key(b));
        saveComputers();
    }

    private void saveComputers() {
        YamlConfiguration y = new YamlConfiguration();
        y.set("computers", new ArrayList<>(computers));
        try {
            getDataFolder().mkdirs();
            y.save(computersFile);
        } catch (IOException ex) {
            getLogger().warning("Could not save computers.yml: " + ex.getMessage());
        }
    }

    ItemStack computerItem() {
        Material m = Material.matchMaterial(getConfig().getString("computer-block", "SMITHING_TABLE"));
        if (m == null || !m.isBlock()) m = Material.SMITHING_TABLE;
        ItemStack it = new ItemStack(m);
        ItemMeta meta = it.getItemMeta();
        meta.displayName(Component.text("Computer", NamedTextColor.AQUA).decoration(TextDecoration.ITALIC, false));
        meta.lore(List.of(Component.text("Place it, then right-click to work.", NamedTextColor.GRAY)
                .decoration(TextDecoration.ITALIC, false)));
        meta.getPersistentDataContainer().set(computerKey, PersistentDataType.BYTE, (byte) 1);
        it.setItemMeta(meta);
        return it;
    }

    boolean isComputerItem(ItemStack it) {
        if (it == null || !it.hasItemMeta()) return false;
        return it.getItemMeta().getPersistentDataContainer().has(computerKey, PersistentDataType.BYTE);
    }

    // ------------------------------------------------------------------- answers

    private static void msg(Player p, String text, NamedTextColor color) {
        p.sendMessage(Component.text(text, color));
    }

    /** Checks a player's answer, pays if it is right, and opens the next task of the same kind. */
    void answer(Player p, ComputerMenu menu, int choice) {
        Question q = menu.question();
        Stats s = stats(p.getUniqueId());
        if (choice == q.correct()) {
            long seconds = (System.currentTimeMillis() - menu.openedAt()) / 1000L;
            double amount = pay(switch (menu.kind()) {
                case EMAIL -> "email";
                case PROGRAM -> "program";
                default -> "spreadsheet";
            });
            if (seconds < getConfig().getInt("min-answer-seconds", 3)) {
                msg(p, "Correct, but that was very quick. Read the task first - no pay this time.", NamedTextColor.YELLOW);
            } else if (s.tasks >= dailyLimit()) {
                msg(p, "Correct! You've reached today's paid-work limit, so this one is unpaid.", NamedTextColor.YELLOW);
            } else if (!payer.available()) {
                msg(p, "Correct! (No economy plugin is installed, so there's no pay.)", NamedTextColor.GREEN);
            } else if (payer.pay(p, amount)) {
                s.tasks++;
                s.earned += amount;
                msg(p, "Correct! +" + payer.format(amount), NamedTextColor.GREEN);
            } else {
                msg(p, "Correct, but the payment failed. Tell a staff member.", NamedTextColor.RED);
            }
            p.playSound(p.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 0.8f, 1.3f);
        } else {
            msg(p, "Not quite. The best answer was: " + q.options().get(q.correct()), NamedTextColor.RED);
            p.playSound(p.getLocation(), Sound.BLOCK_NOTE_BLOCK_BASS, 0.8f, 0.8f);
        }
        Bukkit.getScheduler().runTask(this, () -> {
            if (p.isOnline()) ComputerMenu.openTask(this, p, menu.kind());
        });
    }

    // ------------------------------------------------------------------ commands

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("computer.admin")) {
            sender.sendMessage("You don't have permission.");
            return true;
        }
        String usage = "Usage: /computer <give [player] | open | reload>";
        if (args.length == 0) { sender.sendMessage(usage); return true; }
        switch (args[0].toLowerCase()) {
            case "give" -> {
                Player target = args.length > 1 ? Bukkit.getPlayer(args[1])
                        : (sender instanceof Player self ? self : null);
                if (target == null) { sender.sendMessage("Usage: /computer give <player>"); return true; }
                final Player to = target;
                to.getInventory().addItem(computerItem()).values()
                        .forEach(it -> to.getWorld().dropItemNaturally(to.getLocation(), it));
                sender.sendMessage("Gave a computer to " + to.getName() + ".");
            }
            case "open" -> {
                if (sender instanceof Player p) ComputerMenu.openMain(this, p);
                else sender.sendMessage("Run this in game.");
            }
            case "reload" -> {
                loadAll();
                sender.sendMessage("OfficeComputers reloaded.");
            }
            default -> sender.sendMessage(usage);
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> out = new ArrayList<>();
        if (!sender.hasPermission("computer.admin")) return out;
        if (args.length == 1) {
            for (String s : List.of("give", "open", "reload"))
                if (s.startsWith(args[0].toLowerCase())) out.add(s);
        } else if (args.length == 2 && args[0].equalsIgnoreCase("give")) {
            for (Player p : Bukkit.getOnlinePlayers())
                if (p.getName().toLowerCase().startsWith(args[1].toLowerCase())) out.add(p.getName());
        }
        return out;
    }
}
