package com.boongle.stacker.listener;

import com.boongle.stacker.config.ConfigManager;
import com.boongle.stacker.util.ColorUtil;
import org.bukkit.NamespacedKey;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Handles mob stacking with configurable health and loot multipliers.
 */
public class MobStackerListener implements Listener {

    private final ConfigManager configManager;
    private final NamespacedKey mobAmountKey;
    private final NamespacedKey baseHealthKey;
    private boolean internalSpawn = false;

    public MobStackerListener(ConfigManager configManager, NamespacedKey mobAmountKey, NamespacedKey baseHealthKey) {
        this.configManager = configManager;
        this.mobAmountKey = mobAmountKey;
        this.baseHealthKey = baseHealthKey;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCreatureSpawn(CreatureSpawnEvent event) {
        if (internalSpawn || !configManager.getConfig().getBoolean("mobs.enabled", true)) {
            return;
        }
        if (!isSpawnReasonAllowed(event.getSpawnReason())) {
            return;
        }
        LivingEntity spawned = event.getEntity();
        Set<EntityType> blacklist = configManager.getBlacklistedEntityTypes();
        if (blacklist.contains(spawned.getType())) {
            return;
        }
        if (configManager.getConfig().getBoolean("mobs.ignore-custom-named-mobs", true)
                && spawned.getCustomName() != null) {
            return;
        }

        double baseHealth = getBaseMaxHealth(spawned);
        spawned.getPersistentDataContainer().set(baseHealthKey, PersistentDataType.DOUBLE, baseHealth);

        double radius = configManager.getConfig().getDouble("mobs.merge-radius", 5.0);
        int maxStack = configManager.getConfig().getInt("mobs.max-stack-size", 500);

        for (Entity nearby : spawned.getNearbyEntities(radius, radius, radius)) {
            if (!(nearby instanceof LivingEntity target) || target.equals(spawned) || !target.isValid() || target.isDead()) {
                continue;
            }
            if (target.getType() != spawned.getType()) {
                continue;
            }
            int currentAmount = getMobAmount(target);
            if (currentAmount == 1
                    && configManager.getConfig().getBoolean("mobs.ignore-custom-named-mobs", true)
                    && target.getCustomName() != null) {
                continue;
            }
            if (maxStack > 0 && currentAmount >= maxStack) {
                continue;
            }

            int newAmount = currentAmount + 1;
            setMobAmount(target, newAmount);
            updateMobStatsAndName(target, newAmount);
            event.setCancelled(true);
            return;
        }

        setMobAmount(spawned, 1);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityDeath(EntityDeathEvent event) {
        if (!configManager.getConfig().getBoolean("mobs.enabled", true)) {
            return;
        }
        LivingEntity dead = event.getEntity();
        int amount = getMobAmount(dead);
        if (amount <= 1) {
            return;
        }

        boolean killEntireStack = configManager.getConfig().getBoolean("mobs.kill-entire-stack", true);
        if (killEntireStack) {
            boolean multiplyLoot = configManager.getConfig().getBoolean("mobs.multiply-loot", true);
            if (multiplyLoot) {
                event.setDroppedExp(event.getDroppedExp() * amount);
                List<ItemStack> originalDrops = new ArrayList<>(event.getDrops());
                for (int i = 1; i < amount; i++) {
                    for (ItemStack drop : originalDrops) {
                        if (drop != null) {
                            event.getDrops().add(drop.clone());
                        }
                    }
                }
            }
            return;
        }

        // Kill 1 mob at a time: spawn remaining (amount - 1) stack
        int remaining = amount - 1;
        internalSpawn = true;
        try {
            Entity spawned = dead.getWorld().spawnEntity(dead.getLocation(), dead.getType());
            if (spawned instanceof LivingEntity nextMob) {
                double baseHealth = getStoredBaseHealth(dead);
                nextMob.getPersistentDataContainer().set(baseHealthKey, PersistentDataType.DOUBLE, baseHealth);
                setMobAmount(nextMob, remaining);
                updateMobStatsAndName(nextMob, remaining);
            }
        } finally {
            internalSpawn = false;
        }
    }

    private boolean isSpawnReasonAllowed(CreatureSpawnEvent.SpawnReason reason) {
        boolean onlyCommand = configManager.getConfig().getBoolean("mobs.only-stack-command-spawns", true);
        if (!onlyCommand) {
            return true;
        }
        if (reason == CreatureSpawnEvent.SpawnReason.COMMAND) {
            return true;
        }
        boolean allowManual = configManager.getConfig().getBoolean("mobs.allow-manual-spawns", false);
        if (allowManual) {
            return reason == CreatureSpawnEvent.SpawnReason.SPAWNER_EGG
                    || reason == CreatureSpawnEvent.SpawnReason.DISPENSE_EGG
                    || reason == CreatureSpawnEvent.SpawnReason.BUILD_IRONGOLEM
                    || reason == CreatureSpawnEvent.SpawnReason.BUILD_SNOWMAN
                    || reason == CreatureSpawnEvent.SpawnReason.BUILD_WITHER;
        }
        return false;
    }

    private int getMobAmount(LivingEntity entity) {
        Integer stored = entity.getPersistentDataContainer().get(mobAmountKey, PersistentDataType.INTEGER);
        return stored != null ? stored : 1;
    }

    private void setMobAmount(LivingEntity entity, int amount) {
        entity.getPersistentDataContainer().set(mobAmountKey, PersistentDataType.INTEGER, amount);
    }

    private double getBaseMaxHealth(LivingEntity entity) {
        AttributeInstance attr = entity.getAttribute(Attribute.GENERIC_MAX_HEALTH);
        return attr != null ? attr.getBaseValue() : 20.0;
    }

    private double getStoredBaseHealth(LivingEntity entity) {
        Double stored = entity.getPersistentDataContainer().get(baseHealthKey, PersistentDataType.DOUBLE);
        return stored != null ? stored : getBaseMaxHealth(entity);
    }

    private void updateMobStatsAndName(LivingEntity entity, int amount) {
        if (amount <= 1) {
            entity.setCustomName(null);
            entity.setCustomNameVisible(false);
        } else {
            String mobName = ColorUtil.formatEnumName(entity.getType().name());
            String format = configManager.getConfig().getString("mobs.hologram-format", "&#FACC15{amount}x &f{name}");
            String formatted = format.replace("{amount}", String.valueOf(amount)).replace("{name}", mobName);
            entity.setCustomName(ColorUtil.colorize(formatted));
            entity.setCustomNameVisible(true);
        }

        boolean multiplyHealth = configManager.getConfig().getBoolean("mobs.multiply-health", false);
        AttributeInstance maxHealthAttr = entity.getAttribute(Attribute.GENERIC_MAX_HEALTH);
        if (maxHealthAttr != null) {
            double base = getStoredBaseHealth(entity);
            double targetMax = multiplyHealth ? Math.min(2048.0, base * amount) : base;
            maxHealthAttr.setBaseValue(targetMax);
            entity.setHealth(targetMax);
        }
    }
}
