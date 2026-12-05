package com.boongle.stacker;

import com.boongle.stacker.command.BoongleStackerCommand;
import com.boongle.stacker.config.ConfigManager;
import com.boongle.stacker.listener.ItemStackerListener;
import com.boongle.stacker.listener.MobStackerListener;
import org.bukkit.NamespacedKey;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Main entrypoint for the BoongleStacker plugin.
 */
public class BoongleStackerPlugin extends JavaPlugin {

    private ConfigManager configManager;

    @Override
    public void onEnable() {
        this.configManager = new ConfigManager(this);
        this.configManager.loadAndMerge();

        NamespacedKey itemAmountKey = new NamespacedKey(this, "stack_amount");
        NamespacedKey mobAmountKey = new NamespacedKey(this, "mob_stack_amount");
        NamespacedKey baseHealthKey = new NamespacedKey(this, "mob_base_health");

        getServer().getPluginManager().registerEvents(
                new ItemStackerListener(configManager, itemAmountKey), this);
        getServer().getPluginManager().registerEvents(
                new MobStackerListener(configManager, mobAmountKey, baseHealthKey), this);

        PluginCommand adminCmd = getCommand("boonglestacker");
        if (adminCmd != null) {
            BoongleStackerCommand executor = new BoongleStackerCommand(configManager);
            adminCmd.setExecutor(executor);
            adminCmd.setTabCompleter(executor);
        }

        getLogger().info("BoongleStacker v" + getDescription().getVersion() + " enabled successfully!");
    }

    @Override
    public void onDisable() {
        getLogger().info("BoongleStacker disabled.");
    }
}
