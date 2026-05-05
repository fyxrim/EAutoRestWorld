package cn.eautorestworld.command;

import cn.eautorestworld.EAutoRestWorldPlugin;
import cn.eautorestworld.world.WorldResetManager;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

public final class WorldResetCommand implements CommandExecutor, TabCompleter {

    private final WorldResetManager worldResetManager;
    private final EAutoRestWorldPlugin plugin;

    public WorldResetCommand(WorldResetManager worldResetManager, EAutoRestWorldPlugin plugin) {
        this.worldResetManager = worldResetManager;
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("eautorestworld.admin")) {
            sender.sendMessage(ChatColor.RED + "你没有权限使用这个命令。");
            return true;
        }

        if (args.length == 0) {
            sendHelp(sender, label);
            return true;
        }

        String subCommand = args[0].toLowerCase(Locale.ROOT);
        switch (subCommand) {
            case "reset" -> {
                if (this.worldResetManager.startReset(sender)) {
                    sender.sendMessage(this.worldResetManager.colorize(
                            this.plugin.getConfig().getString("messages.reset-command-ok", "&aReset task started.")));
                } else {
                    sender.sendMessage(this.worldResetManager.getLastStartFailureMessage());
                }
                return true;
            }
            case "reload" -> {
                this.plugin.reloadConfig();
                this.worldResetManager.reload();
                sender.sendMessage(this.worldResetManager.colorize(
                        this.plugin.getConfig().getString("messages.reload-ok", "&aConfig reloaded.")));
                return true;
            }
            case "status" -> {
                sender.sendMessage(ChatColor.GOLD + "[EAutoRestWorld] " + ChatColor.WHITE + "目标世界："
                        + ChatColor.YELLOW + this.worldResetManager.getTargetWorldName());
                sender.sendMessage(ChatColor.GOLD + "[EAutoRestWorld] " + ChatColor.WHITE + "当前状态："
                        + ChatColor.YELLOW + this.worldResetManager.getStatusText());
                sender.sendMessage(ChatColor.GOLD + "[EAutoRestWorld] " + ChatColor.WHITE + "下次重置："
                        + ChatColor.YELLOW + this.worldResetManager.getFormattedNextReset());
                sender.sendMessage(ChatColor.GOLD + "[EAutoRestWorld] " + ChatColor.WHITE + "剩余倒计时："
                        + ChatColor.YELLOW + this.worldResetManager.getFormattedCountdown());
                return true;
            }
            default -> {
                sendHelp(sender, label);
                return true;
            }
        }
    }

    private void sendHelp(CommandSender sender, String label) {
        sender.sendMessage(ChatColor.GOLD + "/" + label + " reset " + ChatColor.GRAY + "- 立即重置目标世界");
        sender.sendMessage(ChatColor.GOLD + "/" + label + " reload " + ChatColor.GRAY + "- 重载插件配置");
        sender.sendMessage(ChatColor.GOLD + "/" + label + " status " + ChatColor.GRAY + "- 查看状态和倒计时");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> suggestions = new ArrayList<>();
        if (args.length == 1) {
            addIfMatches(suggestions, args[0], "reset");
            addIfMatches(suggestions, args[0], "reload");
            addIfMatches(suggestions, args[0], "status");
        }
        return suggestions;
    }

    private void addIfMatches(List<String> suggestions, String input, String value) {
        if (value.startsWith(input.toLowerCase(Locale.ROOT))) {
            suggestions.add(value);
        }
    }
}
