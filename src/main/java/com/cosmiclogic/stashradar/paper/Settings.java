package com.cosmiclogic.stashradar.paper;

import org.bukkit.configuration.Configuration;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Every setting of the plugin (1.2.0 "make it yours"): the owner's settings and limits in config.yml, and each
 * player's own look (/find settings). Same rules as the mod: a bad value gives a warning and the default, never
 * an error. Player keys are the mod's ("highlightColor", "particleType", ...) so the commands are the same.
 */
final class Settings {

    private Settings() {
    }

    static final List<String> STYLES = Collections.unmodifiableList(Arrays.asList("particles", "lines", "off"));
    static final List<String> PARTICLES = Collections.unmodifiableList(Arrays.asList(
            "dust", "end_rod", "flame", "soul_fire_flame", "happy_villager", "crit", "glow", "electric_spark"));
    static final double LINE_SPACING = 0.0625;
    static final double LINE_SIZE = 0.5;

    // ------------------------------------------------------------------ themes (same as the mod)

    static final class Theme {
        final String id, outline, glow, chat;

        Theme(String id, String outline, String glow, String chat) {
            this.id = id;
            this.outline = outline;
            this.glow = glow;
            this.chat = chat;
        }
    }

    static final List<Theme> THEMES = Collections.unmodifiableList(Arrays.asList(
            new Theme("radar", "#3CFF7A", "#3CFF7A", "#55FF55"),
            new Theme("colorblind", "#E69F00", "#FFAA00", "#56B4E9"),
            new Theme("contrast", "#FFFF00", "#FFFF55", "#FFFF55"),
            new Theme("ocean", "#3CC8FF", "#55FFFF", "#55FFFF"),
            new Theme("sunset", "#FF8800", "#FFAA00", "#FFAA00"),
            new Theme("berry", "#FF55FF", "#FF55FF", "#FF55FF"),
            new Theme("mono", "#FFFFFF", "#FFFFFF", "#AAAAAA")));

    static Theme theme(String id) {
        for (Theme t : THEMES) {
            if (t.id.equalsIgnoreCase(id)) {
                return t;
            }
        }
        return null;
    }

    // ------------------------------------------------------------------ descriptors

    enum Kind { INT, DOUBLE, BOOL, COLOR, GLOW_COLOR, CHOICE }

    static final class Setting {
        final String key;
        final Kind kind;
        final double min, max;
        final List<String> choices;
        final String def;

        Setting(String key, Kind kind, double min, double max, List<String> choices, String def) {
            this.key = key;
            this.kind = kind;
            this.min = min;
            this.max = max;
            this.choices = choices;
            this.def = def;
        }

        /** The value in its normal written form, or null if it isn't valid. */
        String normalize(Object raw) {
            if (raw == null) {
                return null;
            }
            String v = String.valueOf(raw).trim();
            switch (kind) {
                case INT:
                    try {
                        double d = Double.parseDouble(v);
                        return d == Math.rint(d) && d >= min && d <= max ? String.valueOf((long) d) : null;
                    } catch (NumberFormatException e) {
                        return null;
                    }
                case DOUBLE:
                    try {
                        double d = Double.parseDouble(v);
                        return !Double.isNaN(d) && d >= min && d <= max ? number(d) : null;
                    } catch (NumberFormatException e) {
                        return null;
                    }
                case BOOL: {
                    String b = v.toLowerCase(Locale.ROOT);
                    if (b.equals("true") || b.equals("on") || b.equals("yes")) {
                        return "true";
                    }
                    return b.equals("false") || b.equals("off") || b.equals("no") ? "false" : null;
                }
                case GLOW_COLOR:
                    if (v.equalsIgnoreCase("same")) {
                        return "same";
                    }
                    return color(v);
                case COLOR:
                    return color(v);
                default: {
                    String c = v.toLowerCase(Locale.ROOT).replace('-', '_');
                    return choices.contains(c) ? c : null;
                }
            }
        }

        String describe() {
            switch (kind) {
                case INT:
                    return (long) min + " to " + (long) max;
                case DOUBLE:
                    return number(min) + " to " + number(max);
                case BOOL:
                    return "on or off";
                case COLOR:
                    return "a color like #FF8800 or a theme name";
                case GLOW_COLOR:
                    return "a color like #FF8800, a theme name, or same";
                default:
                    return String.join(", ", choices);
            }
        }

        /** Java value to store in config.yml. */
        Object stored(String normal) {
            switch (kind) {
                case INT:
                    return Integer.parseInt(normal);
                case DOUBLE:
                    return Double.parseDouble(normal);
                case BOOL:
                    return Boolean.parseBoolean(normal);
                default:
                    return normal;
            }
        }
    }

    private static Setting s(String key, Kind kind, double min, double max, String def) {
        return new Setting(key, kind, min, max, null, def);
    }

    private static Setting choice(String key, List<String> choices, String def) {
        return new Setting(key, Kind.CHOICE, 0, 0, choices, def);
    }

    /** config.yml (owner). Defaults are exactly 1.1.x's. */
    static final List<Setting> SERVER = Collections.unmodifiableList(Arrays.asList(
            s("range", Kind.INT, 1, 256, "16"),
            s("max-range", Kind.INT, 1, 256, "32"),
            s("cooldown-seconds", Kind.INT, 0, 3600, "5"),
            s("search-inside-shulker-items", Kind.BOOL, 0, 0, "true"),
            s("search-item-frames", Kind.BOOL, 0, 0, "true"),
            s("search-dropped-items", Kind.BOOL, 0, 0, "true"),
            s("search-ender-chest", Kind.BOOL, 0, 0, "true"),
            s("skip-claimed-containers", Kind.BOOL, 0, 0, "true"),
            s("highlight-seconds", Kind.INT, 1, 600, "12"),
            s("highlight-color", Kind.COLOR, 0, 0, "#3CFF7A"),
            s("max-highlights", Kind.INT, 1, 256, "24"),
            s("glow-through-walls", Kind.BOOL, 0, 0, "true"),
            choice("outline-style", STYLES, "particles"),
            choice("particle-type", PARTICLES, "dust"),
            s("particle-size", Kind.DOUBLE, 0.3, 4.0, "1.0"),
            s("particle-spacing", Kind.DOUBLE, 0.05, 1.0, "0.25"),
            s("glow-color", Kind.GLOW_COLOR, 0, 0, "same"),
            s("chat-color", Kind.COLOR, 0, 0, "#55FF55"),
            s("chat-results", Kind.BOOL, 0, 0, "true"),
            s("sound-on-results", Kind.BOOL, 0, 0, "false"),
            s("sound-volume", Kind.INT, 0, 100, "100"),
            s("update-ticks", Kind.INT, 5, 100, "10"),
            s("max-particles-per-update", Kind.INT, 50, 4000, "2000"),
            s("guide-bar", Kind.BOOL, 0, 0, "true"),
            s("auto-next", Kind.BOOL, 0, 0, "true"),
            s("max-highlight-seconds", Kind.INT, 1, 600, "60"),
            s("allow-player-settings", Kind.BOOL, 0, 0, "true"),
            s("max-favorites", Kind.INT, 0, 50, "20")));

    /** A player's own look (/find settings). Missing key = the server's default. */
    static final List<Setting> LOOK = Collections.unmodifiableList(Arrays.asList(
            s("highlightColor", Kind.COLOR, 0, 0, "#3CFF7A"),
            s("glowColor", Kind.GLOW_COLOR, 0, 0, "same"),
            s("chatColor", Kind.COLOR, 0, 0, "#55FF55"),
            choice("outlineStyle", STYLES, "particles"),
            choice("particleType", PARTICLES, "dust"),
            s("particleSize", Kind.DOUBLE, 0.3, 4.0, "1.0"),
            s("particleSpacing", Kind.DOUBLE, 0.05, 1.0, "0.25"),
            s("highlightSeconds", Kind.INT, 1, 600, "12"),
            s("glowThroughWalls", Kind.BOOL, 0, 0, "true"),
            s("chatResults", Kind.BOOL, 0, 0, "true"),
            s("soundOnResults", Kind.BOOL, 0, 0, "false"),
            s("soundVolume", Kind.INT, 0, 100, "100"),
            s("guideBar", Kind.BOOL, 0, 0, "true"),
            s("autoNext", Kind.BOOL, 0, 0, "true")));

    static Setting find(List<Setting> list, String key) {
        for (Setting s : list) {
            if (s.key.equalsIgnoreCase(key)) {
                return s;
            }
        }
        return null;
    }

    /** Checks config.yml; a bad value is replaced by its default. Returns one warning per fixed key. */
    static List<String> validate(Configuration c) {
        List<String> warnings = new ArrayList<String>();
        for (Setting s : SERVER) {
            Object raw = c.get(s.key);
            String ok = s.normalize(raw);
            if (ok == null) {
                warnings.add(s.key + " = " + raw + " isn't valid (" + s.describe() + "), using the default " + s.def);
                c.set(s.key, s.stored(s.def));
            } else if (!ok.equals(String.valueOf(raw))) {
                c.set(s.key, s.stored(ok));
            }
        }
        if (c.getInt("max-range") < c.getInt("range")) {
            warnings.add("range " + c.getInt("range") + " is above max-range " + c.getInt("max-range") + ", searches use at most " + c.getInt("max-range"));
        }
        return warnings;
    }

    /** Drops unknown keys and bad values from a player's look; returns what was dropped. */
    static List<String> cleanLook(Map<String, String> look) {
        List<String> dropped = new ArrayList<String>();
        Map<String, String> clean = new LinkedHashMap<String, String>();
        for (Map.Entry<String, String> e : look.entrySet()) {
            Setting s = find(LOOK, e.getKey());
            if (s == null) {
                dropped.add(e.getKey() + " isn't a setting");
                continue;
            }
            String v = e.getValue();
            if (v == null || v.trim().isEmpty() || v.trim().equalsIgnoreCase("default")) {
                continue;
            }
            String ok = s.normalize(v);
            if (ok == null) {
                dropped.add(s.key + " = " + v + " isn't valid (" + s.describe() + ")");
            } else {
                clean.put(s.key, ok);
            }
        }
        look.clear();
        look.putAll(clean);
        return dropped;
    }

    // ------------------------------------------------------------------ the look a search uses

    static final class Look {
        int outline, glow, chat;
        String style, particle;
        double size, spacing;
        int seconds;
        boolean glowThroughWalls, chatResults, sound;
        float volume;
        /** 1.10.0, see Guide. */
        boolean guideBar, autoNext;

        /** True when this draws exactly like 1.1.x (LogicLib's own box outline). */
        boolean classic() {
            return "particles".equals(style) && "dust".equals(particle) && size == 1.0 && spacing == 0.25;
        }
    }

    static Look effective(Configuration server, Map<String, String> mine) {
        Map<String, String> p = server.getBoolean("allow-player-settings", true) && mine != null ? mine : Collections.<String, String>emptyMap();
        Look l = new Look();
        l.outline = rgb(pick(p, "highlightColor", server.get("highlight-color")));
        String glow = pick(p, "glowColor", server.get("glow-color"));
        l.glow = "same".equals(glow) ? l.outline : rgb(glow);
        l.chat = rgb(pick(p, "chatColor", server.get("chat-color")));
        l.style = pick(p, "outlineStyle", server.get("outline-style"));
        l.particle = pick(p, "particleType", server.get("particle-type"));
        l.size = Double.parseDouble(pick(p, "particleSize", server.get("particle-size")));
        l.spacing = Double.parseDouble(pick(p, "particleSpacing", server.get("particle-spacing")));
        int serverSeconds = Math.max(1, server.getInt("highlight-seconds", 12));
        l.seconds = Math.min(Integer.parseInt(pick(p, "highlightSeconds", serverSeconds)),
                Math.max(serverSeconds, server.getInt("max-highlight-seconds", 60)));
        l.glowThroughWalls = server.getBoolean("glow-through-walls", true) && Boolean.parseBoolean(pick(p, "glowThroughWalls", "true"));
        l.chatResults = Boolean.parseBoolean(pick(p, "chatResults", server.get("chat-results")));
        l.sound = Boolean.parseBoolean(pick(p, "soundOnResults", server.get("sound-on-results")));
        l.volume = Integer.parseInt(pick(p, "soundVolume", server.get("sound-volume"))) / 100f;
        l.guideBar = Boolean.parseBoolean(pick(p, "guideBar", server.get("guide-bar")));
        l.autoNext = Boolean.parseBoolean(pick(p, "autoNext", server.get("auto-next")));
        return l;
    }

    private static String pick(Map<String, String> mine, String key, Object server) {
        Setting s = find(LOOK, key);
        String v = s.normalize(mine.get(key));
        if (v != null) {
            return v;
        }
        v = s.normalize(server);
        return v != null ? v : s.def;
    }

    // ------------------------------------------------------------------ colors

    static String color(String raw) {
        if (raw == null) {
            return null;
        }
        String v = raw.trim();
        Theme t = theme(v);
        if (t != null) {
            return t.outline;
        }
        if (v.startsWith("#")) {
            v = v.substring(1);
        }
        if (v.matches("[0-9a-fA-F]{3}")) {
            v = "" + v.charAt(0) + v.charAt(0) + v.charAt(1) + v.charAt(1) + v.charAt(2) + v.charAt(2);
        }
        return v.matches("[0-9a-fA-F]{6}") ? "#" + v.toUpperCase(Locale.ROOT) : null;
    }

    static int rgb(String hex) {
        String c = color(hex);
        return c == null ? 0xFFFFFF : Integer.parseInt(c.substring(1), 16);
    }

    static final int[] CHAT_COLORS = {
            0x000000, 0x0000AA, 0x00AA00, 0x00AAAA, 0xAA0000, 0xAA00AA, 0xFFAA00, 0xAAAAAA,
            0x555555, 0x5555FF, 0x55FF55, 0x55FFFF, 0xFF5555, 0xFF55FF, 0xFFFF55, 0xFFFFFF};

    static int nearestChatColor(int rgb) {
        int best = 15;
        long bestDist = Long.MAX_VALUE;
        for (int i = 0; i < CHAT_COLORS.length; i++) {
            int c = CHAT_COLORS[i];
            long dr = ((rgb >> 16) & 0xFF) - ((c >> 16) & 0xFF);
            long dg = ((rgb >> 8) & 0xFF) - ((c >> 8) & 0xFF);
            long db = (rgb & 0xFF) - (c & 0xFF);
            long d = dr * dr * 3 + dg * dg * 4 + db * db * 2;
            if (d < bestDist) {
                bestDist = d;
                best = i;
            }
        }
        return best;
    }

    /**
     * The "&a" color code for a chat color: the exact color on 1.16+ (&x&R&R&G&G&B&B), else the nearest of the
     * 16. The default green stays "&a", exactly like before.
     */
    static String chatCode(int rgb, boolean hex) {
        if ((rgb & 0xFFFFFF) == 0x55FF55) {
            return "&a";
        }
        if (hex) {
            String h = String.format(Locale.ROOT, "%06X", rgb & 0xFFFFFF);
            StringBuilder sb = new StringBuilder("&x");
            for (char ch : h.toCharArray()) {
                sb.append('&').append(ch);
            }
            return sb.toString();
        }
        return "&" + "0123456789abcdef".charAt(nearestChatColor(rgb));
    }

    static String number(double d) {
        if (d == Math.rint(d)) {
            return (long) d + ".0";
        }
        String s = String.format(Locale.ROOT, "%.4f", d).replaceAll("0+$", "");
        return s.endsWith(".") ? s + "0" : s;
    }
}
