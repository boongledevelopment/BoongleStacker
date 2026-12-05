package com.boongle.stacker.listener;

import com.boongle.stacker.config.ConfigManager;
import com.boongle.stacker.util.ColorUtil;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.ItemMergeEvent;
import org.bukkit.event.entity.ItemSpawnEvent;
import org.bukkit.event.inventory.InventoryPickupItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.Map;

/**
 * Handles ground item stacking, custom-named item holograms, and safe pickup beyond 64 items.
 */
public class ItemStackerListener implements Listener {

    private final ConfigManager configManager;
    private final NamespacedKey amountKey;

    public ItemStackerListener(ConfigManager configManager, NamespacedKey amountKey) {
        this.configManager = configManager;
        this.amountKey = amountKey;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemSpawn(ItemSpawnEvent event) {
        if (!configManager.getConfig().getBoolean("items.enabled", true)) {
            return;
        }
        Item spawned = event.getEntity();
        ItemStack stack = spawned.getItemStack();
        if (configManager.getBlacklistedMaterials().contains(stack.getType())) {
            return;
        }

        int spawnedAmount = getItemAmount(spawned);
        double radius = configManager.getConfig().getDouble("items.merge-radius", 3.5);
        int maxStack = configManager.getConfig().getInt("items.max-stack-size", 10000);

        for (Entity nearby : spawned.getNearbyEntities(radius, radius, radius)) {
            if (!(nearby instanceof Item target) || target.equals(spawned) || !target.isValid()) {
                continue;
            }
            if (!target.getItemStack().isSimilar(stack)) {
                continue;
            }
            int targetAmount = getItemAmount(target);
            if (maxStack > 0 && targetAmount >= maxStack) {
                continue;
            }

            int canAdd = maxStack > 0 ? Math.min(spawnedAmount, maxStack - targetAmount) : spawnedAmount;
            if (canAdd <= 0) {
                continue;
            }

            setItemAmount(target, targetAmount + canAdd);
            updateHologram(target);

            int leftover = spawnedAmount - canAdd;
            if (leftover <= 0) {
                event.setCancelled(true);
                return;
            } else {
                spawnedAmount = leftover;
                setItemAmount(spawned, leftover);
            }
        }

        setItemAmount(spawned, spawnedAmount);
        updateHologram(spawned);
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onItemMerge(ItemMergeEvent event) {
        if (!configManager.getConfig().getBoolean("items.enabled", true)) {
            return;
        }
        Item source = event.getEntity();
        Item target = event.getTarget();
        if (configManager.getBlacklistedMaterials().contains(target.getItemStack().getType())) {
            return;
        }

        int maxStack = configManager.getConfig().getInt("items.max-stack-size", 10000);
        int sourceAmount = getItemAmount(source);
        int targetAmount = getItemAmount(target);

        if (maxStack > 0 && targetAmount >= maxStack) {
            event.setCancelled(true);
            return;
        }

        // Handle merge manually so stacks above 64 don't get capped by vanilla
        event.setCancelled(true);
        int canAdd = maxStack > 0 ? Math.min(sourceAmount, maxStack - targetAmount) : sourceAmount;
        if (canAdd <= 0) {
            return;
        }

        setItemAmount(target, targetAmount + canAdd);
        updateHologram(target);

        int leftover = sourceAmount - canAdd;
        if (leftover <= 0) {
            source.remove();
        } else {
            setItemAmount(source, leftover);
            updateHologram(source);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityPickup(EntityPickupItemEvent event) {
        if (!configManager.getConfig().getBoolean("items.enabled", true)) {
            return;
        }
        Item itemEntity = event.getItem();
        int totalAmount = getItemAmount(itemEntity);
        ItemStack baseStack = itemEntity.getItemStack();
        int vanillaMax = baseStack.getMaxStackSize();

        if (totalAmount <= vanillaMax) {
            baseStack.setAmount(totalAmount);
            itemEntity.setItemStack(baseStack);
            return;
        }

        if (!(event.getEntity() instanceof Player player)) {
            // Non-player entities pick up one vanilla stack at a time
            event.setCancelled(true);
            return;
        }

        event.setCancelled(true);
        int remaining = addToInventory(player.getInventory(), baseStack, totalAmount);
        if (remaining <= 0) {
            itemEntity.remove();
        } else {
            setItemAmount(itemEntity, remaining);
            updateHologram(itemEntity);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onHopperPickup(InventoryPickupItemEvent event) {
        if (!configManager.getConfig().getBoolean("items.enabled", true)) {
            return;
        }
        Item itemEntity = event.getItem();
        int totalAmount = getItemAmount(itemEntity);
        ItemStack baseStack = itemEntity.getItemStack();
        if (totalAmount <= baseStack.getMaxStackSize()) {
            return;
        }

        event.setCancelled(true);
        int toGive = Math.min(totalAmount, baseStack.getMaxStackSize());
        int leftoverFromHopper = addToInventory(event.getInventory(), baseStack, toGive);
        int newTotal = (totalAmount - toGive) + leftoverFromHopper;
        if (newTotal <= 0) {
            itemEntity.remove();
        } else {
            setItemAmount(itemEntity, newTotal);
            updateHologram(itemEntity);
        }
    }

    private int addToInventory(Inventory inv, ItemStack template, int amount) {
        int remaining = amount;
        int maxStack = template.getMaxStackSize();
        while (remaining > 0) {
            int chunk = Math.min(remaining, maxStack);
            ItemStack give = template.clone();
            give.setAmount(chunk);
            Map<Integer, ItemStack> unadded = inv.addItem(give);
            if (!unadded.isEmpty()) {
                int returned = 0;
                for (ItemStack left : unadded.values()) {
                    returned += left.getAmount();
                }
                remaining -= (chunk - returned);
                break;
            }
            remaining -= chunk;
        }
        return remaining;
    }

    private int getItemAmount(Item item) {
        PersistentDataContainer pdc = item.getPersistentDataContainer();
        Integer stored = pdc.get(amountKey, PersistentDataType.INTEGER);
        return stored != null ? stored : item.getItemStack().getAmount();
    }

    private void setItemAmount(Item item, int amount) {
        item.getPersistentDataContainer().set(amountKey, PersistentDataType.INTEGER, amount);
        ItemStack stack = item.getItemStack();
        stack.setAmount(Math.max(1, Math.min(amount, stack.getMaxStackSize())));
        item.setItemStack(stack);
    }

    private void updateHologram(Item item) {
        int amount = getItemAmount(item);
        boolean showSingle = configManager.getConfig().getBoolean("items.show-hologram-for-single", false);
        if (amount <= 1 && !showSingle) {
            item.setCustomName(null);
            item.setCustomNameVisible(false);
            return;
        }

        String itemName = resolveItemDisplayName(item.getItemStack());
        String rawFormat = configManager.getConfig().getString("items.hologram-format", "&#FACC15{amount}x &f{name}");
        String coloredPrefix = ColorUtil.colorize(rawFormat.replace("{amount}", String.valueOf(amount)));
        item.setCustomName(coloredPrefix.replace("{name}", itemName));
        item.setCustomNameVisible(true);
    }

    public static String resolveItemDisplayName(ItemStack stack) {
        if (stack != null && stack.hasItemMeta()) {
            ItemMeta meta = stack.getItemMeta();
            if (meta != null && meta.hasDisplayName()) {
                return meta.getDisplayName();
            }
        }
        Material type = stack != null ? stack.getType() : Material.STONE;
        return ColorUtil.formatEnumName(type.name());
    }
}
