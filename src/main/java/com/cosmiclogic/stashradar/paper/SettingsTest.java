package com.cosmiclogic.stashradar.paper;

import org.bukkit.Bukkit;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * 1.2.0 settings checks for the self-test: every owner and player setting (works, a bad value falls back to the
 * default with a warning, reset), the defaults are exactly 1.1.x's, an old config.yml loads unchanged, the
 * owner's limits win, the chest menu's buttons, and players.yml.
 */
final class SettingsTest {

    private final List<String> problems;
    int checks;

    private SettingsTest(List<String> problems) {
        this.problems = problems;
    }

    static int run(StashRadarPlugin plugin, List<String> problems) {
        SettingsTest t = new SettingsTest(problems);
        try {
            t.all(plugin);
        } catch (Throwable e) {
            problems.add("settings test threw " + e);
        }
        return t.checks;
    }

    private void check(String what, boolean ok) {
        checks++;
        if (!ok) {
            problems.add(what);
        }
    }

    private void all(StashRadarPlugin plugin) throws Exception {
        Configuration defaults = plugin.getConfig().getDefaults();
        for (Settings.Setting s : Settings.SERVER) {
            check("config.yml default " + s.key + " = " + s.def, defaults != null && s.def.equals(s.normalize(defaults.get(s.key))));
            YamlConfiguration c = copyOfDefaults(defaults);
            String good = sample(s);
            c.set(s.key, s.stored(good));
            check(s.key + " takes " + good, about(Settings.validate(c), s.key) == 0 && good.equals(s.normalize(c.get(s.key))));
            c.set(s.key, "nonsense");
            List<String> w = Settings.validate(c);
            check(s.key + " bad value -> default + warning", about(w, s.key) == 1 && s.def.equals(s.normalize(c.get(s.key))));
            c.set(s.key, s.stored(good));
            c.set(s.key, defaults.get(s.key));
            check(s.key + " reset", s.def.equals(s.normalize(c.get(s.key))));
        }
        YamlConfiguration old = new YamlConfiguration();
        old.loadFromString("range: 20\nmax-range: 48\ncooldown-seconds: 5\ncontainers: [CHEST]\nsearch-inside-shulker-items: true\n"
                + "search-item-frames: false\nsearch-ender-chest: true\nhighlight-seconds: 30\nhighlight-color: '#FF0000'\n"
                + "max-highlights: 24\nglow-through-walls: true\nconfig-version: 2\n");
        old.setDefaults(defaults);
        check("a 1.1.x config.yml needs no fixing", Settings.validate(old).isEmpty() && old.getInt("range") == 20);

        for (Settings.Setting s : Settings.LOOK) {
            Map<String, String> look = new LinkedHashMap<String, String>();
            look.put(s.key, sample(s));
            check("look " + s.key + " kept", Settings.cleanLook(look).isEmpty() && sample(s).equals(look.get(s.key)));
            Map<String, String> bad = new LinkedHashMap<String, String>();
            bad.put(s.key, "???");
            check("look " + s.key + " bad value dropped", Settings.cleanLook(bad).size() == 1 && bad.isEmpty());
        }

        YamlConfiguration server = copyOfDefaults(defaults);
        Settings.Look d = Settings.effective(server, new LinkedHashMap<String, String>());
        check("default look is 1.1.x's", d.classic() && d.outline == 0x3CFF7A && d.glow == 0x3CFF7A && d.chat == 0x55FF55
                && d.seconds == 12 && d.glowThroughWalls && d.chatResults && !d.sound);
        check("default chat color leaves &a alone", "&a".equals(Settings.chatCode(d.chat, true)));
        check("hex chat color", "&x&F&F&8&8&0&0".equals(Settings.chatCode(0xFF8800, true)) && "&6".equals(Settings.chatCode(0xFF8800, false)));
        Map<String, String> mine = new LinkedHashMap<String, String>();
        mine.put("particleType", "flame");
        mine.put("highlightSeconds", "500");
        mine.put("outlineStyle", "lines");
        Settings.Look l = Settings.effective(server, mine);
        check("my choices apply, time capped by the owner", "flame".equals(l.particle) && l.seconds == 60 && !l.classic());
        server.set("allow-player-settings", false);
        check("owner can turn player choices off", Settings.effective(server, mine).classic());
        server.set("allow-player-settings", true);
        server.set("glow-through-walls", false);
        mine.put("glowThroughWalls", "true");
        check("owner's glow switch wins", !Settings.effective(server, mine).glowThroughWalls);
        for (String type : Settings.PARTICLES) {
            check("particle " + type + " resolves", Outline.available(type) != null);
        }

        // players.yml: saved, read back, bad entries skipped
        File f = new File(plugin.getDataFolder(), "players-selftest.yml");
        YamlConfiguration y = new YamlConfiguration();
        y.set(new UUID(1, 1) + ".highlightColor", "#00FF00");
        y.set(new UUID(1, 1) + ".particleSize", "99");
        y.set("not-a-uuid.x", "1");
        y.save(f);
        PlayerLooks pl = new PlayerLooks(f, plugin.getLogger());
        check("players file: good kept, bad dropped", "#00FF00".equals(pl.get(new UUID(1, 1)).get("highlightColor"))
                && !pl.get(new UUID(1, 1)).containsKey("particleSize") && pl.size() == 1);
        f.delete();

        // 1.4.0: favorites.yml: saved in order, read back, bad entries skipped, limit, remove by number or text
        File ff = new File(plugin.getDataFolder(), "favorites-selftest.yml");
        YamlConfiguration fy = new YamlConfiguration();
        fy.set(new UUID(1, 1).toString(), java.util.Arrays.asList("diamond", "  name   ore box ", "diamond", ""));
        fy.set("not-a-uuid", java.util.Arrays.asList("dirt"));
        fy.save(ff);
        PlayerFavorites fav = new PlayerFavorites(ff, plugin.getLogger());
        UUID one = new UUID(1, 1), two = new UUID(2, 2);
        check("favorites file: read, cleaned, no doubles", fav.get(one).equals(java.util.Arrays.asList("diamond", "name ore box")));
        check("favorite added", fav.add(one, "#logs 24", 3) && !fav.add(one, "#logs 24", 9));
        check("favorites limit", !fav.add(one, "dirt", 3) && fav.get(one).size() == 3);
        check("favorites are per player", fav.get(two).isEmpty() && fav.add(two, "torch", 3) && !fav.get(one).contains("torch"));
        check("favorite removed by number and by text", "diamond".equals(fav.remove(one, "1")) && "#logs 24".equals(fav.remove(one, "#logs 24"))
                && fav.remove(one, "7") == null && fav.remove(one, "gold") == null);
        check("favorites kept after a restart", new PlayerFavorites(ff, plugin.getLogger()).get(one).equals(java.util.Arrays.asList("name ore box")));
        check("a favorite can't be too long or hold color codes", PlayerFavorites.clean(new String(new char[PlayerFavorites.MAX_LENGTH + 1]).replace('\0', 'a')) == null
                && "a b".equals(PlayerFavorites.clean("a\u00a7\nb")));
        net.md_5.bungee.api.chat.BaseComponent[] row = PlayerFavorites.line("name ore box");
        StringBuilder clicks = new StringBuilder();
        for (net.md_5.bungee.api.chat.BaseComponent part : row) {
            if (part.getClickEvent() != null && clicks.indexOf("|" + part.getClickEvent().getValue() + "|") < 0) {
                clicks.append('|').append(part.getClickEvent().getValue()).append('|');
            }
        }
        check("favorite line runs and removes the search (" + clicks + ")",
                clicks.toString().equals("|/find name ore box||/find favorites remove name ore box|"));
        ff.delete();

        // 1.5.0: the mod's look and HUD data
        UUID modder = new UUID(8, 8);
        ModLink link = plugin.modLink();
        plugin.looks().put(modder, new LinkedHashMap<String, String>());
        check("mod link: nobody has the mod at first", !link.has(modder));
        link.sync(modder, "highlightColor=#ff8800;particleType=flame;particleSize=99;bogus=1", plugin.looks(), true);
        check("mod link: the mod's look is used, bad values dropped", link.has(modder) && plugin.looks().get(modder).size() == 2
                && "#FF8800".equals(plugin.looks().get(modder).get("highlightColor")) && "flame".equals(plugin.looks().get(modder).get("particleType")));
        link.sync(modder, "-", plugin.looks(), true);
        check("mod link: no look in the mod keeps the one made here", plugin.looks().get(modder).size() == 2);
        link.sync(modder, "outlineStyle=lines", plugin.looks(), false);
        check("mod link: the owner can turn player looks off", plugin.looks().get(modder).size() == 2);
        link.sync(modder, "reset", plugin.looks(), true);
        check("mod link: reset", plugin.looks().get(modder).isEmpty());
        link.forget(modder);
        check("mod link: forgotten when the player leaves", !link.has(modder));
        List<ContainerSearch.Hit> spots = new java.util.ArrayList<ContainerSearch.Hit>();
        check("HUD data: nothing found", "stashradar.hud|v1|Oak/Log|0|0|".equals(ModLink.hud("Oak|Log", spots, 0)));
        for (int i = 0; i < 20; i++) {
            spots.add(new ContainerSearch.Hit(null, i, 64, -i, "CHEST", 2, i));
        }
        String hud = ModLink.hud("Diamond", spots, 12);
        check("HUD data: total of everything, the 16 nearest spots", hud.startsWith("stashradar.hud|v1|Diamond|40|12|0,64,0,2;1,64,-1,2;")
                && hud.endsWith(";15,64,-15,2") && hud.split(";").length == 16);
        check("/stashsync is registered", plugin.getCommand("stashsync") != null && plugin.getCommand("stashsync").getExecutor() == plugin);
        check("1.12 games can see the plugin has it", com.cosmiclogic.logiclib.paper.LogicVersion.current().isAtLeast(1, 13, 0)
                || Bukkit.getMessenger().isIncomingChannelRegistered(plugin, ModLink.CHANNEL));

        // The chest menu: every button changes the look; reset clears it.
        UUID id = new UUID(7, 7);
        plugin.looks().put(id, new LinkedHashMap<String, String>());
        Inventory inv = Bukkit.createInventory(null, 54, SettingsMenu.TITLE);
        plugin.menu().fill(inv, id);
        int filled = 0;
        for (ItemStack it : inv.getContents()) {
            if (SettingsMenu.isButton(it)) {
                filled++;
            }
        }
        check("menu has its buttons (" + filled + ")", filled == 30);
        if (org.bukkit.Material.getMaterial("BLACK_STAINED_GLASS_PANE") != null) {
            int panes = 0;
            for (ItemStack it : inv.getContents()) {
                if (it != null && !SettingsMenu.isButton(it)) {
                    panes++;
                }
            }
            check("menu: empty slots get a glass pane (" + panes + ")", panes == 54 - 30);
        }
        org.bukkit.inventory.meta.ItemMeta theme = inv.getItem(1) == null ? null : inv.getItem(1).getItemMeta();
        check("menu: theme button named like the mod's screen", theme != null && theme.getDisplayName().contains("Color-blind safe"));
        boolean dyeHidden = true;
        try {
            dyeHidden = theme != null && theme.hasItemFlag(org.bukkit.inventory.ItemFlag.valueOf("HIDE_DYE"));
        } catch (IllegalArgumentException older) {
            // no "Dyed" line before 1.16.2
        }
        boolean statsHidden = theme != null && theme.hasItemFlag(org.bukkit.inventory.ItemFlag.HIDE_ATTRIBUTES);
        try {
            Object has = org.bukkit.inventory.meta.ItemMeta.class.getMethod("hasAttributeModifiers").invoke(theme);
            statsHidden = statsHidden && Boolean.TRUE.equals(has);
        } catch (NoSuchMethodException older) {
            // 1.13: HIDE_ATTRIBUTES alone hides the item's own stats
        } catch (Exception e) {
            statsHidden = false;
        }
        check("menu: no \"Dyed\" line on buttons", dyeHidden);
        check("menu: no armor/attack lines on buttons", statsHidden);
        SettingsMenu m = plugin.menu();
        m.click(null, id, 1, false, false);
        check("menu: theme", "#E69F00".equals(plugin.looks().get(id).get("highlightColor")));
        m.click(null, id, 11, false, false);
        check("menu: style lines", "lines".equals(plugin.looks().get(id).get("outlineStyle")));
        m.click(null, id, 20, false, false);
        check("menu: particle flame", "flame".equals(plugin.looks().get(id).get("particleType")));
        m.click(null, id, 28, false, false);
        check("menu: size up", "1.1".equals(plugin.looks().get(id).get("particleSize")));
        m.click(null, id, 30, true, false);
        check("menu: spacing down", "0.2".equals(plugin.looks().get(id).get("particleSpacing")));
        m.click(null, id, 32, false, false);
        check("menu: time up", "14".equals(plugin.looks().get(id).get("highlightSeconds")));
        m.click(null, id, 34, true, false);
        check("menu: volume down", "90".equals(plugin.looks().get(id).get("soundVolume")));
        Settings.Look before = Settings.effective(plugin.getConfig(), plugin.looks().get(id));
        m.click(null, id, 14, false, false);
        m.click(null, id, 15, false, false);
        m.click(null, id, 16, false, false);
        m.click(null, id, 39, false, false);
        m.click(null, id, 41, false, false);
        check("menu: arrow and auto-next", "false".equals(plugin.looks().get(id).get("guideBar")) && "false".equals(plugin.looks().get(id).get("autoNext")));
        Map<String, String> after = plugin.looks().get(id);
        check("menu: toggles flip the current value", String.valueOf(!before.glowThroughWalls).equals(after.get("glowThroughWalls"))
                && String.valueOf(!before.chatResults).equals(after.get("chatResults"))
                && String.valueOf(!before.sound).equals(after.get("soundOnResults")));
        m.click(null, id, 28, false, true);
        check("menu: shift = server default", !plugin.looks().get(id).containsKey("particleSize"));
        plugin.menu().fill(inv, id);
        check("menu: shows the choice", inv.getItem(20) != null && inv.getItem(20).getItemMeta().getDisplayName().contains("»"));
        m.click(null, id, SettingsMenu.RESET, false, false);
        check("menu: reset to defaults", plugin.looks().get(id).isEmpty());
        check("menu: a filler slot does nothing", !m.click(null, id, 40, false, false));
    }

    private static int about(List<String> warnings, String key) {
        int n = 0;
        for (String w : warnings) {
            if (w.startsWith(key + " = ")) {
                n++;
            }
        }
        return n;
    }

    private static YamlConfiguration copyOfDefaults(Configuration defaults) {
        YamlConfiguration c = new YamlConfiguration();
        if (defaults != null) {
            for (String k : defaults.getKeys(true)) {
                Object v = defaults.get(k);
                if (!(v instanceof org.bukkit.configuration.ConfigurationSection)) {
                    c.set(k, v);
                }
            }
        }
        return c;
    }

    private static String sample(Settings.Setting s) {
        switch (s.kind) {
            case INT:
                return String.valueOf((long) Math.min(s.max, s.min + 1));
            case DOUBLE:
                return Settings.number(Math.min(s.max, s.min + 0.25));
            case BOOL:
                return "true".equals(s.def) ? "false" : "true";
            case COLOR:
            case GLOW_COLOR:
                return "#FF8800";
            default:
                return s.choices.get(s.choices.size() - 1);
        }
    }
}
