package com.cosmiclogic.stashradar.paper;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.inventory.meta.PotionMeta;
import org.bukkit.util.Vector;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The item a player holds or looks at, and what their hotbar is running low on (1.8.0). */
final class Pointed {

    /** How far away the thing you look at may be, in blocks. */
    private static final int REACH = 20;

    private Pointed() {
    }

    private static boolean empty(ItemStack stack) {
        return stack == null || stack.getType() == Material.AIR || stack.getAmount() < 1;
    }

    /** The item in the main hand, else the off hand, else what the player looks at. Null when there's nothing. */
    static ItemStack held(Player player) {
        PlayerInventory inventory = player.getInventory();
        return !empty(inventory.getItemInMainHand()) ? inventory.getItemInMainHand()
                : !empty(inventory.getItemInOffHand()) ? inventory.getItemInOffHand() : looked(player);
    }

    /** What the player looks at: the item in an item frame, an item on the ground, or the block itself. Null when there's nothing. */
    static ItemStack looked(LivingEntity viewer) {
        Location eye = viewer.getEyeLocation();
        Vector look = eye.getDirection();
        ItemStack found = null;
        double nearest = REACH;
        Block block = viewer.getTargetBlock((Set<Material>) null, REACH);
        if (block != null && !block.getType().name().endsWith("AIR")) {
            Material item = item(block);
            found = item == null ? null : new ItemStack(item);
            nearest = block.getLocation().add(0.5, 0.5, 0.5).distance(eye);
        }
        for (Entity e : viewer.getNearbyEntities(REACH, REACH, REACH)) {
            ItemStack shown = e instanceof ItemFrame ? ((ItemFrame) e).getItem() : e instanceof Item ? ((Item) e).getItemStack() : null;
            if (empty(shown)) {
                continue;
            }
            Vector to = e.getLocation().toVector().subtract(eye.toVector());
            if (e instanceof Item) {
                to.setY(to.getY() + 0.125);   // its middle, not its feet
            }
            double along = to.dot(look);
            // Half a block to each side for a frame, a bit less for an item on the ground.
            if (along > 0 && along <= nearest + 0.6 && to.subtract(look.clone().multiply(along)).length() < (e instanceof ItemFrame ? 0.45 : 0.3)) {
                nearest = along;
                found = shown;
            }
        }
        return found;
    }

    /** The item for a block: a wall torch is a torch, wheat is wheat seeds. Null for water, fire and the like. */
    static Material item(Block block) {
        String name = block.getType().name();
        if (ItemNames.all().contains(name.toLowerCase(Locale.ROOT)) && !name.equals("WATER") && !name.equals("LAVA") && !name.equals("FIRE")) {
            return block.getType();
        }
        try {
            // 1.19.4+ knows it for every block
            Object data = block.getClass().getMethod("getBlockData").invoke(block);
            Material m = (Material) Class.forName("org.bukkit.block.data.BlockData").getMethod("getPlacementMaterial").invoke(data);
            return m == null || m.name().endsWith("AIR") ? null : m;
        } catch (Throwable ignored) {
            String plain = name.replace("WALL_", "");
            return ItemNames.all().contains(plain.toLowerCase(Locale.ROOT)) ? Material.getMaterial(plain) : null;
        }
    }

    /** "minecraft:strong_healing" for potions and tipped arrows, else null. */
    private static String potion(ItemStack stack) {
        if (!stack.hasItemMeta() || !(stack.getItemMeta() instanceof PotionMeta)) {
            return null;
        }
        Object type = stack.getItemMeta().serialize().get("potion-type");
        return type == null ? null : String.valueOf(type);
    }

    /** "Diamond Sword", "Potion (Healing)". Without a name from an anvil. */
    static String name(ItemStack stack) {
        String potion = potion(stack);
        String item = ItemNames.pretty(stack.getType());
        return potion == null ? item : item + " (" + ItemNames.prettyName(potion.substring(potion.indexOf(':') + 1)) + ")";
    }

    /** The same item; potions must be the same potion too. */
    static ContainerSearch.Matcher like(ItemStack stack) {
        final Material type = stack.getType();
        final String potion = potion(stack);
        return new ContainerSearch.Matcher() {
            @Override
            public boolean test(ItemStack other) {
                return other.getType() == type && (potion == null || potion.equals(potion(other)));
            }
        };
    }

    /** The list that fills up the hotbar and the off hand again ("all 64 torch"), or null when nothing is running low. */
    static String refill(ItemStack[] contents) {
        List<StashRadarLists.Stack> carried = new ArrayList<StashRadarLists.Stack>();
        for (int i = 0; i < contents.length; i++) {
            if (!empty(contents[i])) {
                // 0-8 is the hotbar, 40 the off hand
                carried.add(new StashRadarLists.Stack(contents[i].getType().name().toLowerCase(Locale.ROOT), contents[i].getAmount(),
                        contents[i].getMaxStackSize(), i < 9 || i == 40));
            }
        }
        return StashRadarLists.refill(carried);
    }
}
