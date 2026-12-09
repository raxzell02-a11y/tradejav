package id.my.javrock.fish.trade;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.scheduler.BukkitTask;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

public class Blast3x3Listener implements Listener {

    private final JavrockTradeAddon plugin;
    private final TradeConfigManager configManager;
    private final Set<UUID> activeBreakers = new HashSet<>();
    private BukkitTask expirationTask;

    public Blast3x3Listener(JavrockTradeAddon plugin, TradeConfigManager configManager) {
        this.plugin = plugin;
        this.configManager = configManager;
    }

    public void startExpirationTask() {
        stopExpirationTask();
        long intervalSec = Math.max(5L, plugin.getConfig().getLong("blast-pickaxe.expire-check-interval-seconds", 30L));
        long intervalTicks = intervalSec * 20L;
        this.expirationTask = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            for (Player player : Bukkit.getOnlinePlayers()) {
                purgeExpiredPickaxes(player);
            }
        }, 40L, intervalTicks);
    }

    public void restartExpirationTask() {
        startExpirationTask();
    }

    public void stopExpirationTask() {
        if (this.expirationTask != null) {
            this.expirationTask.cancel();
            this.expirationTask = null;
        }
    }

    public boolean purgeExpiredPickaxes(Player player) {
        boolean destroyed = false;

        ItemStack[] contents = player.getInventory().getContents();
        for (int i = 0; i < contents.length; i++) {
            ItemStack item = contents[i];
            if (configManager.isBlastPickaxeExpired(item)) {
                contents[i] = null;
                destroyed = true;
            }
        }
        if (destroyed) {
            player.getInventory().setContents(contents);
        }

        Inventory ender = player.getEnderChest();
        for (int i = 0; i < ender.getSize(); i++) {
            ItemStack item = ender.getItem(i);
            if (configManager.isBlastPickaxeExpired(item)) {
                ender.setItem(i, null);
                destroyed = true;
            }
        }

        ItemStack cursor = player.getItemOnCursor();
        if (configManager.isBlastPickaxeExpired(cursor)) {
            player.setItemOnCursor(null);
            destroyed = true;
        }

        if (destroyed) {
            player.playSound(player.getLocation(), Sound.ENTITY_ITEM_BREAK, 1.0f, 0.9f);
            player.sendMessage(plugin.formatMessage("blast-expired"));
        }
        return destroyed;
    }

    @EventHandler
    public void onPlayerJoin(PlayerJoinEvent event) {
        purgeExpiredPickaxes(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.LOW)
    public void onPlayerInteract(PlayerInteractEvent event) {
        Player player = event.getPlayer();
        ItemStack item = event.getItem();
        if (item != null && configManager.isBlastPickaxeExpired(item)) {
            event.setCancelled(true);
            purgeExpiredPickaxes(player);
        }
    }

    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onBlastBreak(BlockBreakEvent event) {
        Player player = event.getPlayer();
        UUID uuid = player.getUniqueId();
        if (activeBreakers.contains(uuid)) {
            return;
        }

        ItemStack tool = player.getInventory().getItemInMainHand();
        if (!configManager.isBlastPickaxe(tool)) {
            return;
        }

        if (configManager.isBlastPickaxeExpired(tool)) {
            event.setCancelled(true);
            purgeExpiredPickaxes(player);
            return;
        }

        Block center = event.getBlock();
        World world = center.getWorld();
        int radius = Math.max(1, plugin.getConfig().getInt("blast-pickaxe.blast-radius", 1));

        activeBreakers.add(uuid);
        try {
            int baseX = center.getX();
            int baseY = center.getY();
            int baseZ = center.getZ();

            for (int dx = -radius; dx <= radius; dx++) {
                for (int dy = -radius; dy <= radius; dy++) {
                    for (int dz = -radius; dz <= radius; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        Location loc = new Location(world, baseX + dx, baseY + dy, baseZ + dz);
                        Block target = world.getBlockAt(loc);
                        Material type = target.getType();
                        if (type == Material.AIR || type == Material.BEDROCK || type == Material.BARRIER
                                || type == Material.END_PORTAL_FRAME || type == Material.END_PORTAL
                                || type == Material.NETHER_PORTAL || type.getHardness() < 0) {
                            continue;
                        }
                        if (!target.isPreferredTool(tool)) {
                            continue;
                        }
                        BlockBreakEvent subEvent = new BlockBreakEvent(target, player);
                        Bukkit.getPluginManager().callEvent(subEvent);
                        if (!subEvent.isCancelled()) {
                            target.breakNaturally(tool, true);
                        }
                    }
                }
            }
        } finally {
            activeBreakers.remove(uuid);
        }
    }
}
