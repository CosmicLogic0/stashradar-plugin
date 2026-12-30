package com.cosmiclogic.stashradar.paper;

import org.bukkit.Bukkit;
import org.bukkit.ChatColor;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.inventory.meta.LeatherArmorMeta;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/**
 * {@code /find settings}: a chest menu where each player picks their own look (1.2.0). Nothing can be taken out
 * of it. Left click = choose / more, right click = less, shift click = back to the server's default.
 * Any exact color: {@code /find settings highlightColor #FF8800}.
 */
final class SettingsMenu implements Listener {

    static final String TITLE = "Stash Radar: your look";
    static final int RESET = 49;
    static final int CLOSE = 53;

    /** Marks our inventory (so clicks in it are ours). */
    static final class Holder implements InventoryHolder {
        final UUID player;
        Inventory inventory;

        Holder(UUID player) {
            this.player = player;
        }

        @Override
        public Inventory getInventory() {
            return inventory;
        }
    }

    private final StashRadarPlugin plugin;

    SettingsMenu(StashRadarPlugin plugin) {
        this.plugin = plugin;
    }

    void open(Player player) {
        Holder h = new Holder(player.getUniqueId());
        h.inventory = Bukkit.createInventory(h, 54, TITLE);
        fill(h.inventory, player.getUniqueId());
        player.openInventory(h.inventory);
    }

    /** Puts every button in the menu for this player's current look. */
    void fill(Inventory inv, UUID id) {
        inv.clear();
        Map<String, String> mine = plugin.looks().get(id);
        Settings.Look look = Settings.effective(plugin.getConfig(), mine);
        for (int i = 0; i < Settings.THEMES.size(); i++) {
            Settings.Theme t = Settings.THEMES.get(i);
            boolean on = t.outline.equals(mine.get("highlightColor")) && t.chat.equals(mine.get("chatColor"));
            inv.setItem(i, dyed(item(on, "Theme: " + themeName(t.id), "Outline " + t.outline + ", chat " + t.chat,
                    "Click to use these colors"), Settings.rgb(t.outline)));
        }
        inv.setItem(8, item(false, "Your colors", "Outline " + hex(look.outline) + star(mine, "highlightColor"),
                "Glow " + hex(look.glow) + star(mine, "glowColor"), "Chat " + hex(look.chat) + star(mine, "chatColor"),
                "Any color: /find settings highlightColor #FF8800", "* = your own choice", "", "This menu: " + ChatColor.WHITE + "/find settings"));

        String[][] styles = {{"particles", "REDSTONE"}, {"lines", "STRING"}, {"off", "BARRIER"}};
        for (int i = 0; i < styles.length; i++) {
            inv.setItem(10 + i, icon(styles[i][1], styles[i][0].equals(look.style), "Outline: " + title(styles[i][0]),
                    styles[i][0].equals("lines") ? "Thin solid edges" : styles[i][0].equals("off") ? "Glow and chat only" : "Dotted edges"));
        }
        inv.setItem(14, icon("GLOWSTONE_DUST", look.glowThroughWalls, "Glow through walls: " + onOff(look.glowThroughWalls),
                plugin.getConfig().getBoolean("glow-through-walls", true) ? "Far results glow (1.19.4+)" : "Turned off by this server"));
        inv.setItem(15, icon("PAPER", look.chatResults, "Chat answer: " + onOff(look.chatResults), "The \"Found ...\" message"));
        inv.setItem(16, icon("NOTE_BLOCK", look.sound, "Sound: " + onOff(look.sound), "A short sound when results come in"));

        String[][] types = {{"dust", "REDSTONE"}, {"end_rod", "END_ROD"}, {"flame", "BLAZE_POWDER"},
                {"soul_fire_flame", "SOUL_TORCH", "BLAZE_ROD"}, {"happy_villager", "EMERALD"}, {"crit", "IRON_SWORD"},
                {"glow", "GLOW_INK_SAC", "GLOWSTONE_DUST"}, {"electric_spark", "LIGHTNING_ROD", "REDSTONE_TORCH"}};
        for (int i = 0; i < types.length; i++) {
            String type = types[i][0];
            boolean here = Outline.available(type).equals(type);
            inv.setItem(18 + i, icon(types[i].length > 2 ? types[i][1] + "," + types[i][2] : types[i][1], type.equals(look.particle),
                    "Particle: " + title(type), type.equals("dust") ? "Takes your outline color" : "Has its own color",
                    here ? "" : "Not on this server version (dust is used)"));
        }
        inv.setItem(28, icon("SUGAR", mine.containsKey("particleSize"), "Size: " + Settings.number(look.size), "Left +0.1, right -0.1", "Shift: server default"));
        inv.setItem(30, icon("FEATHER", mine.containsKey("particleSpacing"), "Spacing: " + Settings.number(look.spacing), "Left +0.05, right -0.05", "Smaller is denser"));
        inv.setItem(32, icon("CLOCK,WATCH", mine.containsKey("highlightSeconds"), "Highlight time: " + look.seconds + "s", "Left +2, right -2",
                "Longest this server allows: " + Math.max(plugin.getConfig().getInt("highlight-seconds", 12), plugin.getConfig().getInt("max-highlight-seconds", 60)) + "s"));
        inv.setItem(34, icon("JUKEBOX", mine.containsKey("soundVolume"), "Volume: " + Math.round(look.volume * 100), "Left +10, right -10"));
        inv.setItem(39, icon("COMPASS", look.guideBar, "Arrow to the next one: " + onOff(look.guideBar), "After /find next: an arrow and the", "distance above your hotbar"));
        inv.setItem(41, icon("HOPPER", look.autoNext, "Go on when empty: " + onOff(look.autoNext), "After /find next: goes on to the next", "container once one is empty"));
        inv.setItem(RESET, icon("BARRIER", false, ChatColor.YELLOW + "Reset to defaults", "Back to this server's look"));
        inv.setItem(CLOSE, icon("ARROW", false, "Close"));
        // Empty slots get a black glass pane (1.13+), so the menu reads as a panel.
        Material pane = Material.getMaterial("BLACK_STAINED_GLASS_PANE");
        if (pane != null) {
            ItemStack filler = new ItemStack(pane);
            ItemMeta meta = filler.getItemMeta();
            if (meta != null) {
                meta.setDisplayName(" ");
                filler.setItemMeta(meta);
            }
            for (int i = 0; i < inv.getSize(); i++) {
                if (inv.getItem(i) == null) {
                    inv.setItem(i, filler);
                }
            }
        }
    }

    /** True for a real button (not empty, not a filler pane). */
    static boolean isButton(ItemStack it) {
        return it != null && !it.getType().name().endsWith("STAINED_GLASS_PANE");
    }

    /** What a click does. Returns false if the slot is empty. Public for the self-test. */
    boolean click(Player player, UUID id, int slot, boolean right, boolean shift) {
        Map<String, String> mine = plugin.looks().get(id);
        Settings.Look look = Settings.effective(plugin.getConfig(), mine);
        if (slot >= 0 && slot < Settings.THEMES.size()) {
            Settings.Theme t = Settings.THEMES.get(slot);
            mine.put("highlightColor", t.outline);
            mine.put("glowColor", t.glow);
            mine.put("chatColor", t.chat);
        } else if (slot >= 10 && slot <= 12) {
            mine.put("outlineStyle", Settings.STYLES.get(slot - 10));
        } else if (slot == 14) {
            mine.put("glowThroughWalls", String.valueOf(!look.glowThroughWalls));
        } else if (slot == 15) {
            mine.put("chatResults", String.valueOf(!look.chatResults));
        } else if (slot == 16) {
            mine.put("soundOnResults", String.valueOf(!look.sound));
        } else if (slot >= 18 && slot <= 25) {
            mine.put("particleType", Settings.PARTICLES.get(slot - 18));
        } else if (slot == 28) {
            step(mine, "particleSize", look.size, 0.1, right, shift);
        } else if (slot == 30) {
            step(mine, "particleSpacing", look.spacing, 0.05, right, shift);
        } else if (slot == 32) {
            step(mine, "highlightSeconds", look.seconds, 2, right, shift);
        } else if (slot == 34) {
            step(mine, "soundVolume", Math.round(look.volume * 100), 10, right, shift);
        } else if (slot == 39) {
            mine.put("guideBar", String.valueOf(!look.guideBar));
        } else if (slot == 41) {
            mine.put("autoNext", String.valueOf(!look.autoNext));
        } else if (slot == RESET) {
            mine.clear();
        } else if (slot == CLOSE) {
            if (player != null) {
                player.closeInventory();
            }
            return true;
        } else {
            return false;
        }
        Settings.cleanLook(mine);
        int max = Math.max(plugin.getConfig().getInt("highlight-seconds", 12), plugin.getConfig().getInt("max-highlight-seconds", 60));
        if (mine.containsKey("highlightSeconds") && Integer.parseInt(mine.get("highlightSeconds")) > max) {
            mine.put("highlightSeconds", String.valueOf(max));
        }
        plugin.looks().put(id, mine);
        return true;
    }

    private static void step(Map<String, String> mine, String key, double now, double by, boolean down, boolean shift) {
        if (shift) {
            mine.remove(key);
            return;
        }
        Settings.Setting s = Settings.find(Settings.LOOK, key);
        double v = Math.max(s.min, Math.min(s.max, now + (down ? -by : by)));
        mine.put(key, s.kind == Settings.Kind.INT ? String.valueOf(Math.round(v)) : Settings.number(Math.round(v * 100) / 100.0));
    }

    @EventHandler
    public void onClick(InventoryClickEvent event) {
        InventoryHolder top = event.getView().getTopInventory().getHolder();
        if (!(top instanceof Holder)) {
            return;
        }
        event.setCancelled(true);   // nothing moves in or out of the menu
        if (!(event.getWhoClicked() instanceof Player) || event.getRawSlot() < 0 || event.getRawSlot() >= 54) {
            return;
        }
        Player player = (Player) event.getWhoClicked();
        if (!plugin.getConfig().getBoolean("allow-player-settings", true)) {
            player.closeInventory();
            return;
        }
        if (click(player, ((Holder) top).player, event.getRawSlot(), event.isRightClick(), event.isShiftClick())
                && event.getRawSlot() != CLOSE) {
            fill(event.getView().getTopInventory(), ((Holder) top).player);
        }
    }

    @EventHandler
    public void onDrag(InventoryDragEvent event) {
        if (event.getView().getTopInventory().getHolder() instanceof Holder) {
            event.setCancelled(true);
        }
    }

    // ------------------------------------------------------------------ items

    private static String star(Map<String, String> mine, String key) {
        return mine.containsKey(key) ? " *" : "";
    }

    private static String onOff(boolean on) {
        return on ? "on" : "off";
    }

    private static String hex(int rgb) {
        return String.format(Locale.ROOT, "#%06X", rgb & 0xFFFFFF);
    }

    static String title(String id) {
        String s = id.replace('_', ' ');
        return Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    /** The theme names the mod's settings screen uses. */
    static String themeName(String id) {
        if (id.equals("radar")) {
            return "Radar (default)";
        }
        if (id.equals("colorblind")) {
            return "Color-blind safe";
        }
        if (id.equals("contrast")) {
            return "High contrast";
        }
        return title(id);
    }

    /**
     * Hides the "Dyed" line and the item's own stats ("When on Body: +3 Armor", attack damage) on every version.
     * On 1.20.5 to 1.21.4 HIDE_ATTRIBUTES only hides modifiers the item sets itself, so each button gets one
     * harmless modifier (+0 luck); the menu items can't be taken out, so it never applies to anyone.
     */
    static void hideExtras(ItemMeta meta) {
        hideFlags(meta);
        try {
            Class<?> attribute = Class.forName("org.bukkit.attribute.Attribute");
            Object luck = null;
            for (String n : new String[] {"LUCK", "GENERIC_LUCK"}) {
                try {
                    luck = attribute.getField(n).get(null);
                    break;
                } catch (Throwable ignored) {
                    // renamed in 1.21.3
                }
            }
            if (luck == null) {
                return;
            }
            Class<?> modifier = Class.forName("org.bukkit.attribute.AttributeModifier");
            Class<?> operation = Class.forName("org.bukkit.attribute.AttributeModifier$Operation");
            Object add = operation.getField("ADD_NUMBER").get(null);
            Object made;
            try {
                Class<?> key = Class.forName("org.bukkit.NamespacedKey");
                Class<?> group = Class.forName("org.bukkit.inventory.EquipmentSlotGroup");
                made = modifier.getConstructor(key, double.class, operation, group).newInstance(
                        key.getConstructor(String.class, String.class).newInstance("stashradar", "menu"), 0.0, add, group.getField("ANY").get(null));
            } catch (Throwable older) {
                made = modifier.getConstructor(UUID.class, String.class, double.class, operation).newInstance(
                        UUID.nameUUIDFromBytes("stashradar:menu".getBytes(java.nio.charset.StandardCharsets.UTF_8)), "stashradar_menu", 0.0, add);
            }
            ItemMeta.class.getMethod("addAttributeModifier", attribute, modifier).invoke(meta, luck, made);
        } catch (Throwable ignored) {
            // 1.13: no modifiers on item meta, and HIDE_ATTRIBUTES already hides the item's own stats
        }
    }

    /**
     * The extra hide flags. On 1.20.5 to 1.21.4 a flag is kept inside the part it hides, so HIDE_DYE only
     * sticks once the item has a color: dyed() sets it again after coloring.
     */
    static void hideFlags(ItemMeta meta) {
        for (String flag : new String[] {"HIDE_DYE", "HIDE_ADDITIONAL_TOOLTIP", "HIDE_POTION_EFFECTS"}) {
            try {
                meta.addItemFlags(ItemFlag.valueOf(flag));
            } catch (Throwable ignored) {
                // not on this version
            }
        }
    }

    /** First material name that exists here (modern name first, then the 1.12 one). */
    static Material material(String names) {
        for (String n : names.split(",")) {
            Material m = Material.getMaterial(n.trim());
            if (m != null) {
                return m;
            }
        }
        return Material.PAPER;
    }

    private static ItemStack icon(String names, boolean selected, String name, String... lore) {
        return item(selected, name, lore, material(names));
    }

    private static ItemStack item(boolean selected, String name, String... lore) {
        return item(selected, name, lore, material("LEATHER_CHESTPLATE"));
    }

    private static ItemStack item(boolean selected, String name, String[] lore, Material type) {
        ItemStack stack = new ItemStack(type);
        ItemMeta meta = stack.getItemMeta();
        if (meta == null) {
            return stack;
        }
        meta.setDisplayName((selected ? ChatColor.GREEN + "» " : ChatColor.WHITE.toString()) + name);
        List<String> lines = new ArrayList<String>();
        for (String l : lore) {
            if (!l.isEmpty()) {
                lines.add(ChatColor.GRAY + l);
            }
        }
        meta.setLore(lines);
        meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES, ItemFlag.HIDE_ENCHANTS);
        hideExtras(meta);
        if (selected) {
            Enchantment glint = glint();
            if (glint != null) {
                meta.addEnchant(glint, 1, true);
            }
        }
        stack.setItemMeta(meta);
        return stack;
    }

    private static ItemStack dyed(ItemStack stack, int rgb) {
        if (stack.getItemMeta() instanceof LeatherArmorMeta) {
            LeatherArmorMeta meta = (LeatherArmorMeta) stack.getItemMeta();
            meta.setColor(Color.fromRGB(rgb & 0xFFFFFF));
            meta.addItemFlags(ItemFlag.HIDE_ATTRIBUTES);
            hideFlags(meta);
            stack.setItemMeta(meta);
        }
        return stack;
    }

    /** An enchantment just for the shine (hidden): "unbreaking" on every version. */
    private static Enchantment glint() {
        for (String n : Arrays.asList("DURABILITY", "UNBREAKING")) {
            try {
                Enchantment e = Enchantment.getByName(n);
                if (e != null) {
                    return e;
                }
            } catch (Throwable ignored) {
                // renamed on this version
            }
        }
        return null;
    }
}
