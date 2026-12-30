package com.cosmiclogic.stashradar.paper;

import com.cosmiclogic.logiclib.paper.LogicVersion;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.EnchantmentStorageMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Enchantments and wear of real items (1.12.0), for {@link StashRadarGear}. */
final class Gear {

    /** Minecraft 1.12.2 servers only know the old Bukkit names. */
    private static final Map<String, String> OLD_NAMES = new HashMap<String, String>();

    static {
        String[] names = {"PROTECTION_ENVIRONMENTAL", "protection", "PROTECTION_FIRE", "fire_protection", "PROTECTION_FALL", "feather_falling",
                "PROTECTION_EXPLOSIONS", "blast_protection", "PROTECTION_PROJECTILE", "projectile_protection", "OXYGEN", "respiration",
                "WATER_WORKER", "aqua_affinity", "DAMAGE_ALL", "sharpness", "DAMAGE_UNDEAD", "smite", "DAMAGE_ARTHROPODS", "bane_of_arthropods",
                "LOOT_BONUS_MOBS", "looting", "DIG_SPEED", "efficiency", "DURABILITY", "unbreaking", "LOOT_BONUS_BLOCKS", "fortune",
                "ARROW_DAMAGE", "power", "ARROW_KNOCKBACK", "punch", "ARROW_FIRE", "flame", "ARROW_INFINITE", "infinity", "LUCK", "luck_of_the_sea"};
        for (int i = 0; i < names.length; i += 2) {
            OLD_NAMES.put(names[i], names[i + 1]);
        }
    }

    private Gear() {
    }

    @SuppressWarnings("deprecation")
    private static String id(Enchantment e) {
        try {
            return e.getKey().toString();
        } catch (Throwable oldServer) {
            String name = String.valueOf(e.getName());
            return OLD_NAMES.containsKey(name) ? OLD_NAMES.get(name) : name.toLowerCase(Locale.ROOT);
        }
    }

    /** Id and level of everything on this item; for enchanted books what they'd put on one. */
    static Map<String, Integer> enchantments(ItemStack stack) {
        Map<String, Integer> out = new LinkedHashMap<String, Integer>();
        try {
            if (!stack.hasItemMeta()) {
                return out;
            }
            ItemMeta meta = stack.getItemMeta();
            for (Map.Entry<Enchantment, Integer> e : meta.getEnchants().entrySet()) {
                out.put(id(e.getKey()), e.getValue());
            }
            if (meta instanceof EnchantmentStorageMeta) {
                for (Map.Entry<Enchantment, Integer> e : ((EnchantmentStorageMeta) meta).getStoredEnchants().entrySet()) {
                    out.put(id(e.getKey()), e.getValue());
                }
            }
        } catch (Throwable ignored) {
            // odd item data
        }
        return out;
    }

    @SuppressWarnings("deprecation")
    private static int damage(ItemStack stack) {
        return stack.getType().getMaxDurability() > 0 ? stack.getDurability() : 0;
    }

    static ContainerSearch.Matcher of(final StashRadarGear gear) {
        return new ContainerSearch.Matcher() {
            @Override
            public boolean test(ItemStack stack) {
                return gear.worn ? gear.matches(damage(stack), stack.getType().getMaxDurability()) : gear.matches(enchantments(stack));
            }
        };
    }

    /** "Diamond Sword: Sharpness IV, Mending" or "Diamond Pickaxe: 12% left". */
    static String detail(StashRadarGear gear, ItemStack stack) {
        String name = ItemNames.pretty(stack.getType());
        try {
            if (stack.hasItemMeta() && stack.getItemMeta().hasDisplayName()) {
                name = org.bukkit.ChatColor.stripColor(stack.getItemMeta().getDisplayName());
            }
        } catch (Throwable ignored) {
            // the plain name then
        }
        return name + ": " + (gear.worn ? StashRadarGear.left(damage(stack), stack.getType().getMaxDurability()) : gear.describe(enchantments(stack)));
    }

    /** What's on the first item found in a container, or "". */
    static String detail(final StashRadarGear gear, ContainerSearch.Hit hit, boolean insideShulkerItems) {
        final ContainerSearch.Matcher match = of(gear);
        final ItemStack[] first = new ItemStack[1];
        ContainerSearch.countAt(hit.world, hit.x, hit.y, hit.z, hit.blockType, new ContainerSearch.Matcher() {
            @Override
            public boolean test(ItemStack stack) {
                boolean fits = match.test(stack);
                first[0] = fits && first[0] == null ? stack : first[0];
                return fits;
            }
        }, insideShulkerItems);
        return first[0] == null ? "" : detail(gear, first[0]);
    }

    /** The search with this text, or null when it's an item ("enchanted book") or something else. */
    static StashRadarGear parse(String text) {
        StashRadarGear gear = StashRadarGear.parse(text);
        return gear == null || ItemNames.all().contains(ItemNames.normalise(text)) ? null : gear;
    }

    static List<String> known() {
        String v = LogicVersion.current().toString();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\\d+(\\.\\d+)*").matcher(v);
        return StashRadarGear.known(m.find() ? m.group() : "1.12.2");
    }
}
