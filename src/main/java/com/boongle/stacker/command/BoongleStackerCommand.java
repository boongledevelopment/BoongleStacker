package com.boongle.stacker.command;

import com.boongle.stacker.config.ConfigManager;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Handles /boonglestacker &lt;reload|toggle|help&gt;.
 */
public class BoongleStackerCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS = Arrays.asList("reload", "toggle", "help");
    private static final List<String> TOGGLE_TARGETS = Arrays.asList("items", "mobs");
    private final ConfigManager configManager;

    public BoongleStackerCommand(ConfigManager configManager) {
        this.configManager = configManager;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("boonglestacker.admin")) {
            configManager.sendMessage(sender, "no-permission");
            return true;
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            configManager.sendMessageList(sender, "admin.help");
            return true;
        }

        switch (args[0].toLowerCase()) {
            case "reload" -> {
                configManager.loadAndMerge();
                configManager.sendMessage(sender, "admin.reload-success");
            }
            case "toggle" -> {
                if (args.length < 2) {
                    configManager.sendMessage(sender, "admin.toggle-usage");
                    return true;
                }
                if (args[1].equalsIgnoreCase("items")) {
                    boolean enabled = configManager.toggleSetting("items.enabled");
                    String state = configManager.getMessage(enabled ? "admin.state-enabled" : "admin.state-disabled");
                    configManager.sendMessage(sender, "admin.toggle-items", "{state}", state);
                } else if (args[1].equalsIgnoreCase("mobs")) {
                    boolean enabled = configManager.toggleSetting("mobs.enabled");
                    String state = configManager.getMessage(enabled ? "admin.state-enabled" : "admin.state-disabled");
                    configManager.sendMessage(sender, "admin.toggle-mobs", "{state}", state);
                } else {
                    configManager.sendMessage(sender, "admin.toggle-usage");
                }
            }
            default -> configManager.sendMessageList(sender, "admin.help");
        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("boonglestacker.admin")) {
            return Collections.emptyList();
        }
        if (args.length == 1) {
            return filter(SUBCOMMANDS, args[0]);
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("toggle")) {
            return filter(TOGGLE_TARGETS, args[1]);
        }
        return Collections.emptyList();
    }

    private List<String> filter(List<String> options, String input) {
        String prefix = input.toLowerCase();
        List<String> out = new ArrayList<>();
        for (String opt : options) {
            if (opt.startsWith(prefix)) {
                out.add(opt);
            }
        }
        return out;
    }
}
