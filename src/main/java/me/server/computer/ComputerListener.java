package me.server.computer;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;

final class ComputerListener implements Listener {

    private final OfficeComputers plugin;

    ComputerListener(OfficeComputers plugin) { this.plugin = plugin; }

    // ------------------------------------------------------- placing and removing

    @EventHandler(ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent e) {
        if (!plugin.isComputerItem(e.getItemInHand())) return;
        Player p = e.getPlayer();
        if (!p.hasPermission("computer.admin")) {
            e.setCancelled(true);
            p.sendMessage(Component.text("Only staff can place computers.", NamedTextColor.RED));
            return;
        }
        plugin.addComputer(e.getBlockPlaced());
        p.sendMessage(Component.text("Computer placed. Right-click it to work.", NamedTextColor.GREEN));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBreak(BlockBreakEvent e) {
        Block b = e.getBlock();
        if (!plugin.isComputer(b)) return;
        Player p = e.getPlayer();
        if (!p.hasPermission("computer.admin")) {
            e.setCancelled(true);
            p.sendMessage(Component.text("Only staff can remove computers.", NamedTextColor.RED));
            return;
        }
        plugin.removeComputer(b);
        e.setDropItems(false);
        b.getWorld().dropItemNaturally(b.getLocation().add(0.5, 0.5, 0.5), plugin.computerItem());
    }

    @EventHandler
    public void onEntityExplode(EntityExplodeEvent e) { e.blockList().removeIf(plugin::isComputer); }

    @EventHandler
    public void onBlockExplode(BlockExplodeEvent e) { e.blockList().removeIf(plugin::isComputer); }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent e) {
        if (e.getBlocks().stream().anyMatch(plugin::isComputer)) e.setCancelled(true);
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent e) {
        if (e.getBlocks().stream().anyMatch(plugin::isComputer)) e.setCancelled(true);
    }

    // ------------------------------------------------------------------- using

    @EventHandler
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK || e.getHand() != EquipmentSlot.HAND) return;
        Block b = e.getClickedBlock();
        if (b == null || !plugin.isComputer(b)) return;
        Player p = e.getPlayer();
        // sneaking with something in hand lets players still build against the block
        if (p.isSneaking() && !p.getInventory().getItemInMainHand().getType().isAir()) return;
        e.setCancelled(true);
        if (!p.hasPermission("computer.use")) {
            p.sendMessage(Component.text("You can't use computers.", NamedTextColor.RED));
            return;
        }
        ComputerMenu.openMain(plugin, p);
    }

    @EventHandler
    public void onClick(InventoryClickEvent e) {
        if (!(e.getView().getTopInventory().getHolder() instanceof ComputerMenu menu)) return;
        e.setCancelled(true);
        if (e.getClickedInventory() == null || e.getClickedInventory() != e.getView().getTopInventory()) return;
        if (!(e.getWhoClicked() instanceof Player p)) return;
        int slot = e.getRawSlot();

        if (menu.kind() == ComputerMenu.Kind.MAIN) {
            ComputerMenu.Kind next = switch (slot) {
                case ComputerMenu.MAIN_EMAIL -> ComputerMenu.Kind.EMAIL;
                case ComputerMenu.MAIN_PROGRAM -> ComputerMenu.Kind.PROGRAM;
                case ComputerMenu.MAIN_SHEET -> ComputerMenu.Kind.SHEET;
                default -> null;
            };
            if (next != null) {
                Bukkit.getScheduler().runTask(plugin, () -> ComputerMenu.openTask(plugin, p, next));
            } else if (slot == ComputerMenu.MAIN_CLOSE) {
                Bukkit.getScheduler().runTask(plugin, () -> p.closeInventory());
            }
            return;
        }

        if (slot == ComputerMenu.BACK_SLOT) {
            Bukkit.getScheduler().runTask(plugin, () -> ComputerMenu.openMain(plugin, p));
            return;
        }
        for (int i = 0; i < ComputerMenu.OPTION_SLOTS.length; i++) {
            if (ComputerMenu.OPTION_SLOTS[i] == slot && i < menu.question().options().size()) {
                plugin.answer(p, menu, i);
                return;
            }
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent e) {
        if (e.getView().getTopInventory().getHolder() instanceof ComputerMenu) e.setCancelled(true);
    }
}
