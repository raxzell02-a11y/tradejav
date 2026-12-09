package id.my.javrock.fish.trade;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.List;

public final class JavrockTradeAddon extends JavaPlugin implements TabCompleter {

    private static final MiniMessage MINI_MESSAGE = MiniMessage.miniMessage();
    private TradeConfigManager tradeConfigManager;
    private CustomTradeManager customTradeManager;
    private Blast3x3Listener blastListener;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        this.tradeConfigManager = new TradeConfigManager(this);
        this.customTradeManager = new CustomTradeManager(this, this.tradeConfigManager);
        this.blastListener = new Blast3x3Listener(this, this.tradeConfigManager);

        Bukkit.getPluginManager().registerEvents(this.customTradeManager, this);
        Bukkit.getPluginManager().registerEvents(this.blastListener, this);
        this.blastListener.startExpirationTask();

        if (getCommand("jtrade") != null) {
            getCommand("jtrade").setExecutor(this);
            getCommand("jtrade").setTabCompleter(this);
        }

        getLogger().info("JavrockTradeAddon v1.1.0 aktif! Blast 3x3 Pickaxe (min 4 hari auto-destroy + trade cooldown) siap.");
    }

    @Override
    public void onDisable() {
        if (this.blastListener != null) {
            this.blastListener.stopExpirationTask();
        }
    }

    public Component formatMessage(String key) {
        String prefix = getConfig().getString("messages.prefix", "");
        String msg = getConfig().getString("messages." + key, "");
        return MINI_MESSAGE.deserialize(prefix + msg);
    }

    public TradeConfigManager getTradeConfigManager() {
        return tradeConfigManager;
    }

    public CustomTradeManager getCustomTradeManager() {
        return customTradeManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!command.getName().equalsIgnoreCase("jtrade")) {
            return false;
        }

        if (args.length > 0 && args[0].equalsIgnoreCase("reload")) {
            if (!sender.hasPermission("javrocktrade.admin")) {
                sender.sendMessage(formatMessage("no-permission"));
                return true;
            }
            reloadConfig();
            tradeConfigManager.reload();
            blastListener.restartExpirationTask();
            sender.sendMessage(formatMessage("reloaded"));
            return true;
        }

        if (!(sender instanceof Player player)) {
            sender.sendMessage(formatMessage("player-only"));
            return true;
        }

        if (!player.hasPermission("javrocktrade.use")) {
            player.sendMessage(formatMessage("no-permission"));
            return true;
        }

        customTradeManager.openTradeMenu(player);
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            List<String> options = new ArrayList<>(List.of("open"));
            if (sender.hasPermission("javrocktrade.admin")) {
                options.add("reload");
            }
            options.removeIf(s -> !s.startsWith(args[0].toLowerCase()));
            return options;
        }
        return List.of();
    }
}
