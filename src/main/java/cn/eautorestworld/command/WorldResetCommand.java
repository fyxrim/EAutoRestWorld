package cn.eautorestworld.command;

import cn.eautorestworld.EAutoRestWorldPlugin;
import cn.eautorestworld.world.ManagedWorldConfig;
import cn.eautorestworld.world.WorldConfigRepository;
import cn.eautorestworld.world.WorldResetManager;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

public final class WorldResetCommand implements CommandExecutor, TabCompleter {

    private final WorldResetManager worldResetManager;
    private final WorldConfigRepository worldConfigRepository;
    private final EAutoRestWorldPlugin plugin;

    public WorldResetCommand(WorldResetManager worldResetManager, EAutoRestWorldPlugin plugin) {
        this.worldResetManager = worldResetManager;
        this.worldConfigRepository = plugin.getWorldConfigRepository();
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
                sender.sendMessage(ChatColor.GOLD + "[EAutoRestWorld] " + ChatColor.WHITE + "当前方案："
                        + ChatColor.YELLOW + this.worldConfigRepository.getActiveWorldId());
                sender.sendMessage(ChatColor.GOLD + "[EAutoRestWorld] " + ChatColor.WHITE + "当前状态："
                        + ChatColor.YELLOW + this.worldResetManager.getStatusText());
                sender.sendMessage(ChatColor.GOLD + "[EAutoRestWorld] " + ChatColor.WHITE + "下次重置："
                        + ChatColor.YELLOW + this.worldResetManager.getFormattedNextReset());
                sender.sendMessage(ChatColor.GOLD + "[EAutoRestWorld] " + ChatColor.WHITE + "剩余倒计时："
                        + ChatColor.YELLOW + this.worldResetManager.getFormattedCountdown());
                return true;
            }
            case "list" -> {
                sendWorldList(sender);
                return true;
            }
            case "add" -> {
                if (args.length < 4) {
                    sender.sendMessage(ChatColor.RED + "用法: /" + label + " add <id> <worldName> <lobbyWorld> [environment]");
                    return true;
                }
                String environment = args.length >= 5 ? args[4] : "NORMAL";
                boolean added = this.worldConfigRepository.addWorld(args[1], args[2], args[3], environment);
                sender.sendMessage(added
                        ? ChatColor.GREEN + "已添加世界方案: " + args[1]
                        : ChatColor.RED + "添加失败，该方案已存在。");
                this.worldResetManager.reload();
                return true;
            }
            case "set" -> {
                if (args.length < 4) {
                    sender.sendMessage(ChatColor.RED + "用法: /" + label + " set <id> <field> <value>");
                    return true;
                }
                String value = joinArgs(args, 3);
                boolean updated = this.worldConfigRepository.updateWorldField(args[1], args[2], value);
                sender.sendMessage(updated
                        ? ChatColor.GREEN + "已更新世界方案: " + args[1] + " -> " + args[2] + "=" + value
                        : ChatColor.RED + "更新失败，请检查方案 ID 或字段名。");
                this.worldResetManager.reload();
                return true;
            }
            case "remove", "delete" -> {
                if (args.length < 2) {
                    sender.sendMessage(ChatColor.RED + "用法: /" + label + " remove <id>");
                    return true;
                }
                boolean removed = this.worldConfigRepository.removeWorld(args[1]);
                sender.sendMessage(removed
                        ? ChatColor.GREEN + "已删除世界方案: " + args[1]
                        : ChatColor.RED + "删除失败，未找到该方案。");
                this.worldResetManager.reload();
                return true;
            }
            case "use", "select" -> {
                if (args.length < 2) {
                    sender.sendMessage(ChatColor.RED + "用法: /" + label + " use <id>");
                    return true;
                }
                boolean selected = this.worldConfigRepository.setActiveWorld(args[1]);
                sender.sendMessage(selected
                        ? ChatColor.GREEN + "当前启用方案已切换为: " + args[1]
                        : ChatColor.RED + "切换失败，未找到该方案。");
                this.worldResetManager.reload();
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
        sender.sendMessage(ChatColor.GOLD + "/" + label + " list " + ChatColor.GRAY + "- 显示世界方案列表");
        sender.sendMessage(ChatColor.GOLD + "/" + label + " add <id> <world> <lobby> [environment] " + ChatColor.GRAY + "- 添加世界方案");
        sender.sendMessage(ChatColor.GOLD + "/" + label + " set <id> <field> <value> " + ChatColor.GRAY + "- 修改世界方案");
        sender.sendMessage(ChatColor.GOLD + "/" + label + " remove <id> " + ChatColor.GRAY + "- 删除世界方案");
        sender.sendMessage(ChatColor.GOLD + "/" + label + " use <id> " + ChatColor.GRAY + "- 切换当前启用方案");
    }

    private void sendWorldList(CommandSender sender) {
        Collection<ManagedWorldConfig> worlds = this.worldConfigRepository.getWorlds();
        sender.sendMessage(ChatColor.GOLD + "[EAutoRestWorld] " + ChatColor.WHITE + "世界方案列表:");
        if (worlds.isEmpty()) {
            sender.sendMessage(ChatColor.GRAY + "- 暂无方案");
            return;
        }
        String activeId = this.worldConfigRepository.getActiveWorldId();
        for (ManagedWorldConfig world : worlds) {
            boolean active = world.id().equalsIgnoreCase(activeId);
            sender.sendMessage((active ? ChatColor.GREEN + "* " : ChatColor.GRAY + "- ")
                    + ChatColor.YELLOW + world.id()
                    + ChatColor.WHITE + " -> world="
                    + ChatColor.AQUA + world.worldName()
                    + ChatColor.WHITE + ", lobby="
                    + ChatColor.AQUA + world.lobbyWorld()
                    + ChatColor.WHITE + ", env="
                    + ChatColor.AQUA + world.environment().name()
                    + ChatColor.WHITE + ", time="
                    + ChatColor.AQUA + String.format("%02d:%02d", world.hour(), world.minute()));
        }
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        List<String> suggestions = new ArrayList<>();
        if (args.length == 1) {
            addIfMatches(suggestions, args[0], "reset");
            addIfMatches(suggestions, args[0], "reload");
            addIfMatches(suggestions, args[0], "status");
            addIfMatches(suggestions, args[0], "list");
            addIfMatches(suggestions, args[0], "add");
            addIfMatches(suggestions, args[0], "set");
            addIfMatches(suggestions, args[0], "remove");
            addIfMatches(suggestions, args[0], "use");
        } else if (args.length == 2 && List.of("set", "remove", "use").contains(args[0].toLowerCase(Locale.ROOT))) {
            for (ManagedWorldConfig world : this.worldConfigRepository.getWorlds()) {
                addIfMatches(suggestions, args[1], world.id());
            }
        } else if (args.length == 3 && "set".equalsIgnoreCase(args[0])) {
            for (String field : this.worldConfigRepository.getFieldNames()) {
                addIfMatches(suggestions, args[2], field);
            }
        }
        return suggestions;
    }

    private String joinArgs(String[] args, int startIndex) {
        StringBuilder builder = new StringBuilder();
        for (int i = startIndex; i < args.length; i++) {
            if (i > startIndex) {
                builder.append(' ');
            }
            builder.append(args[i]);
        }
        return builder.toString();
    }

    private void addIfMatches(List<String> suggestions, String input, String value) {
        if (value.startsWith(input.toLowerCase(Locale.ROOT))) {
            suggestions.add(value);
        }
    }
}
