package com.boongle.stacker.config;

import com.boongle.stacker.util.ColorUtil;
import org.bukkit.Material;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.Plugin;

import java.io.File;
import java.io.IOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.logging.Level;

/**
 * Manages config.yml and messages.yml loading, live reloading, toggling, and auto-updating.
 */
public class ConfigManager {

    private final Plugin plugin;
    private final File configFile;
    private final File messagesFile;

    private FileConfiguration config;
    private FileConfiguration messages;

    public ConfigManager(Plugin plugin) {
        this.plugin = plugin;
        this.configFile = new File(plugin.getDataFolder(), "config.yml");
        this.messagesFile = new File(plugin.getDataFolder(), "messages.yml");
    }

    public void loadAndMerge() {
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdirs();
        }
        if (!configFile.exists()) {
            plugin.saveResource("config.yml", false);
        }
        if (!messagesFile.exists()) {
            plugin.saveResource("messages.yml", false);
        }

        this.config = YamlConfiguration.loadConfiguration(configFile);
        if (this.config.getBoolean("general.auto-update-config", true)) {
            try {
                if (ConfigUpdater.update(plugin, "config.yml", configFile)) {
                    plugin.getLogger().info("Updated config.yml with new configuration options.");
                    this.config = YamlConfiguration.loadConfiguration(configFile);
                }
                if (ConfigUpdater.update(plugin, "messages.yml", messagesFile)) {
                    plugin.getLogger().info("Updated messages.yml with new message keys.");
                }
            } catch (IOException e) {
                plugin.getLogger().log(Level.WARNING, "Failed to auto-update configuration files", e);
            }
        }
        this.messages = YamlConfiguration.loadConfiguration(messagesFile);
    }

    public FileConfiguration getConfig() {
        return config;
    }

    public boolean toggleSetting(String path) {
        boolean next = !config.getBoolean(path, true);
        config.set(path, next);
        try {
            config.save(configFile);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save config.yml", e);
        }
        return next;
    }

    public String getMessage(String path, String... placeholders) {
        String prefix = messages.getString("prefix", "&#FACC15&lBoongleStacker &8» &r");
        String raw = messages.getString(path, "&cMissing message: " + path).replace("{prefix}", prefix);
        for (int i = 0; i + 1 < placeholders.length; i += 2) {
            raw = raw.replace(placeholders[i], placeholders[i + 1]);
        }
        return ColorUtil.colorize(raw);
    }

    public void sendMessage(CommandSender sender, String path, String... placeholders) {
        String msg = getMessage(path, placeholders);
        if (!msg.isEmpty()) {
            sender.sendMessage(msg);
        }
    }

    public void sendMessageList(CommandSender sender, String path) {
        String prefix = messages.getString("prefix", "&#FACC15&lBoongleStacker &8» &r");
        List<String> lines = messages.getStringList(path);
        for (String line : lines) {
            sender.sendMessage(ColorUtil.colorize(line.replace("{prefix}", prefix)));
        }
    }

    public Set<Material> getBlacklistedMaterials() {
        Set<Material> set = new HashSet<>();
        for (String name : config.getStringList("items.blacklisted-materials")) {
            Material mat = Material.matchMaterial(name.toUpperCase());
            if (mat != null) {
                set.add(mat);
            }
        }
        return set;
    }

    public Set<EntityType> getBlacklistedEntityTypes() {
        Set<EntityType> set = new HashSet<>();
        for (String name : config.getStringList("mobs.blacklisted-types")) {
            try {
                set.add(EntityType.valueOf(name.toUpperCase()));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return set;
    }
}
