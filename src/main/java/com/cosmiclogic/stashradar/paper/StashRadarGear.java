package com.cosmiclogic.stashradar.paper;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Searching by enchantment or by wear (1.12.0, "/find enchanted sharpness 4", "/find damaged"): reading what was typed,
 * deciding what fits, and the words of the answer. The same text works as one entry of a list search ("/find all
 * enchanted mending, 64 torch"). Plain Java, shared by every version (Stash Radar Plugin has this copy).
 */
public final class StashRadarGear {

    /** Gear with less than this many percent left counts as worn, unless the player says how many. */
    public static final int WORN = 25;

    /** Minecraft's enchantments and the version they came with. Others (from mods) are found by typing their name. */
    private static final String[] KNOWN = {
        "aqua_affinity", "bane_of_arthropods", "binding_curse", "blast_protection", "breach 1.21", "channeling 1.13", "density 1.21",
        "depth_strider", "efficiency", "feather_falling", "fire_aspect", "fire_protection", "flame", "fortune", "frost_walker",
        "impaling 1.13", "infinity", "knockback", "looting", "loyalty 1.13", "luck_of_the_sea", "lunge 1.21.11", "lure", "mending",
        "multishot 1.14", "piercing 1.14", "power", "projectile_protection", "protection", "punch", "quick_charge 1.14", "respiration",
        "riptide 1.13", "sharpness", "silk_touch", "smite", "soul_speed 1.16", "sweeping_edge", "swift_sneak 1.19", "thorns",
        "unbreaking", "vanishing_curse", "wind_burst 1.21"};

    private static final String[] ROMAN = {"", "I", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X"};

    /** False: an enchantment. True: worn gear. */
    public final boolean worn;
    /** Part of the enchantment's id ("sharpness"), "" = any. */
    public final String enchantment;
    /** At least this level (0 = any). */
    public final int level;
    /** Less than this many percent left (worn gear). */
    public final int percent;
    /** From "r32", or -1. */
    public final int range;

    private StashRadarGear(boolean worn, String enchantment, int level, int percent, int range) {
        this.worn = worn;
        this.enchantment = enchantment;
        this.level = level;
        this.percent = percent;
        this.range = range;
    }

    /** Reads "enchanted", "enchanted sharpness 4 r32", "enchanted mending", "damaged", "damaged 50%". Null when it's something else. */
    public static StashRadarGear parse(String typed) {
        String[] words = typed.trim().toLowerCase(Locale.ROOT).replace("\"", "").split("[\\s_]+");
        if (typed.trim().startsWith("\"")) {
            return null;   // a name search
        }
        boolean worn = words[0].equals("damaged");
        if (!worn && !words[0].equals("enchanted")) {
            return null;
        }
        StringBuilder name = new StringBuilder();
        int number = 0;
        int range = -1;
        for (int i = 1; i < words.length; i++) {
            String w = words[i];
            if (w.matches("r\\d{1,3}")) {
                range = Math.max(1, Math.min(256, Integer.parseInt(w.substring(1))));
            } else if (w.matches("\\d{1,3}[%+]?")) {
                number = Integer.parseInt(w.replaceAll("[%+]", ""));
            } else if (name.length() > 0 && roman(w) > 0) {
                number = roman(w);
            } else if (!w.isEmpty()) {
                name.append(name.length() > 0 ? "_" : "").append(w);
            }
        }
        if (worn) {
            return name.length() > 0 ? null : new StashRadarGear(true, "", 0, number <= 0 ? WORN : Math.min(100, number), range);
        }
        return new StashRadarGear(false, id(name.toString()), number, 0, range);
    }

    private static int roman(String w) {
        for (int i = 1; i < ROMAN.length; i++) {
            if (ROMAN[i].equalsIgnoreCase(w)) {
                return i;
            }
        }
        return 0;
    }

    /** "minecraft:sweeping" and "curse_of_binding" as the ids Minecraft uses today. */
    static String id(String name) {
        String n = name.startsWith("minecraft:") ? name.substring(10) : name;
        return n.equals("sweeping") ? "sweeping_edge" : n.equals("curse_of_binding") ? "binding_curse" : n.equals("curse_of_vanishing") ? "vanishing_curse" : n;
    }

    /** The enchantments of this Minecraft version ("1.21.1"). */
    public static List<String> known(String minecraft) {
        List<String> out = new ArrayList<String>();
        for (String k : KNOWN) {
            int space = k.indexOf(' ');
            if (space < 0 || atLeast(minecraft, k.substring(space + 1))) {
                out.add(space < 0 ? k : k.substring(0, space));
            }
        }
        return out;
    }

    private static boolean atLeast(String have, String need) {
        String[] a = have.split("\\."), b = need.split("\\.");
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? Integer.parseInt(a[i]) : 0, y = i < b.length ? Integer.parseInt(b[i]) : 0;
            if (x != y) {
                return x > y;
            }
        }
        return true;
    }

    /** What the search screen offers for what was typed ("sharp 4", "mend", "enchanted", "damaged"). */
    public static List<StashRadarGear> suggest(String typed, String minecraft) {
        List<StashRadarGear> out = new ArrayList<StashRadarGear>();
        String t = typed.trim().toLowerCase(Locale.ROOT).replaceFirst("^curse of ", "").replaceFirst("^enchanted +(?=\\S)", "");
        if (t.length() < 3) {
            return out;
        }
        if ("enchanted".startsWith(t)) {
            out.add(new StashRadarGear(false, "", 0, 0, -1));
        }
        if ("damaged".startsWith(t) || "worn out".startsWith(t) || "broken".startsWith(t) || "repair".startsWith(t)) {
            out.add(new StashRadarGear(true, "", 0, WORN, -1));
        }
        StashRadarGear want = parse("enchanted " + t);
        if (want != null && !want.enchantment.isEmpty()) {
            for (String k : known(minecraft)) {
                if (k.startsWith(want.enchantment) || k.contains("_" + want.enchantment)) {
                    out.add(new StashRadarGear(false, k, want.level, 0, -1));
                }
            }
        }
        return out;
    }

    // ---- what fits ----

    /** {@code enchantments}: id without "minecraft:" and level. */
    public boolean matches(Map<String, Integer> enchantments) {
        for (Map.Entry<String, Integer> e : enchantments.entrySet()) {
            if (fits(e.getKey()) && e.getValue() >= level) {
                return true;
            }
        }
        return false;
    }

    /** "protection" is only Protection, not Fire Protection; an unfinished name ("prot") is all of them. */
    private boolean fits(String id) {
        String have = id(id);
        String path = have.substring(have.indexOf(':') + 1);
        if (enchantment.isEmpty() || have.equals(enchantment) || path.equals(enchantment)) {
            return true;
        }
        for (String k : KNOWN) {
            if (enchantment.equals(k.replaceFirst(" .*", ""))) {
                return false;
            }
        }
        return have.contains(enchantment);
    }

    /** Durability: {@code damage} of {@code max} is used up. */
    public boolean matches(int damage, int max) {
        return max > 0 && damage > 0 && (max - damage) * 100L < (long) percent * max;
    }

    // ---- words ----

    /** What follows "/find " (no range); works as a list entry too. */
    public String query() {
        return worn ? "damaged" + (percent == WORN ? "" : " " + percent + "%")
                : "enchanted" + (enchantment.isEmpty() ? "" : " " + enchantment.replace('_', ' ')) + (level > 0 ? " " + number(level) : "");
    }

    private static String number(int level) {
        return level < ROMAN.length ? ROMAN[level] : level + "+";
    }

    /** "items with Sharpness IV or better", "enchanted items", "worn items (less than 25% left)". */
    public String title() {
        return worn ? "worn items (less than " + percent + "% left)"
                : enchantment.isEmpty() ? "enchanted items" + (level > 0 ? " (" + number(level) + " or better)" : "")
                : "items with " + name(enchantment) + (level > 0 ? " " + number(level) + " or better" : "");
    }

    /** For a list and the line above a chest: "Sharpness IV", "Enchanted", "Worn". */
    public String shortTitle() {
        return worn ? "Worn" : enchantment.isEmpty() ? "Enchanted" : name(enchantment) + (level > 0 ? " " + number(level) : "");
    }

    /** "fire_aspect" as "Fire Aspect". */
    public static String name(String id) {
        String i = id(id);
        return i.equals("binding_curse") ? "Curse of Binding" : i.equals("vanishing_curse") ? "Curse of Vanishing"
                : ItemNames.prettyName(i.substring(i.indexOf(':') + 1)).replace(" Of ", " of ").replace(" The ", " the ");
    }

    /** What's on one item: "Sharpness IV, Mending". Those that were searched for come first. */
    public String describe(Map<String, Integer> enchantments) {
        List<String> parts = new ArrayList<String>();
        int first = 0;
        for (Map.Entry<String, Integer> e : enchantments.entrySet()) {
            String part = name(e.getKey()) + (e.getValue() > 1 ? " " + (e.getValue() < ROMAN.length ? ROMAN[e.getValue()] : e.getValue()) : "");
            if (!enchantment.isEmpty() && fits(e.getKey())) {
                parts.add(first++, part);
            } else {
                parts.add(part);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(4, parts.size()); i++) {
            sb.append(i > 0 ? ", " : "").append(parts.get(i));
        }
        return parts.size() > 4 ? sb + " +" + (parts.size() - 4) : sb.toString();
    }

    /** "12% left". */
    public static String left(int damage, int max) {
        return max <= 0 ? "" : Math.max(damage < max ? 1 : 0, (int) ((max - damage) * 100L / max)) + "% left";
    }

    /** The same rules checked on every version: returns what's wrong (nothing = all good). */
    public static List<String> selfTest() {
        List<String> bad = new ArrayList<String>();
        same(bad, "an enchantment", "enchanted mending items with Mending -1", show(parse("enchanted Mending")));
        same(bad, "a level and a range", "enchanted sharpness IV items with Sharpness IV or better 32", show(parse("enchanted sharpness 4 r32")));
        same(bad, "a roman level", "enchanted fire aspect II items with Fire Aspect II or better -1", show(parse("enchanted fire aspect ii")));
        same(bad, "any", "enchanted enchanted items -1", show(parse("enchanted")));
        same(bad, "a curse", "enchanted binding curse items with Curse of Binding -1", show(parse("enchanted curse of binding")));
        same(bad, "worn", "damaged worn items (less than 25% left) -1", show(parse("damaged")));
        same(bad, "worn, half", "damaged 50% worn items (less than 50% left) 8", show(parse("damaged 50% r8")));
        same(bad, "short", "Sharpness IV, Enchanted, Worn", parse("enchanted sharpness 4").shortTitle() + ", " + parse("enchanted").shortTitle() + ", " + parse("damaged").shortTitle());
        same(bad, "something else", "null null null", parse("diamond") + " " + parse("damaged goods") + " " + parse("\"enchanted\""));
        for (String q : new String[]{"enchanted luck of the sea III", "damaged 40%", "enchanted"}) {
            same(bad, "read back", q, parse(q).query());
        }
        Map<String, Integer> sword = new LinkedHashMap<String, Integer>();
        sword.put("minecraft:unbreaking", 3);
        sword.put("minecraft:sharpness", 4);
        sword.put("minecraft:fire_protection", 1);
        sword.put("minecraft:mending", 1);
        same(bad, "what fits", "true true false false true", parse("enchanted sharpness").matches(sword) + " " + parse("enchanted sharpness 4").matches(sword)
                + " " + parse("enchanted sharpness 5").matches(sword) + " " + parse("enchanted protection").matches(sword) + " " + parse("enchanted prot").matches(sword));
        same(bad, "any, or none", "true false", parse("enchanted").matches(sword) + " " + parse("enchanted").matches(new LinkedHashMap<String, Integer>()));
        same(bad, "what's on it", "Sharpness IV, Unbreaking III, Fire Protection, Mending", parse("enchanted sharpness").describe(sword));
        sword.put("othermod:wide_swing", 12);
        same(bad, "an enchantment of a mod", "true Wide Swing 12, Unbreaking III, Sharpness IV, Fire Protection +1",
                parse("enchanted wide swing").matches(sword) + " " + parse("enchanted wide swing").describe(sword));
        same(bad, "how worn", "true false false false", parse("damaged").matches(80, 100) + " " + parse("damaged").matches(75, 100)
                + " " + parse("damaged 100").matches(0, 100) + " " + parse("damaged").matches(5, 0));
        same(bad, "what's left", "20% left, 1% left, 0% left", left(80, 100) + ", " + left(1560, 1561) + ", " + left(100, 100));
        same(bad, "offered: sharp 4", "[enchanted sharpness IV]", queries(suggest("sharp 4", "1.21.1")));
        same(bad, "offered: aspect", "[enchanted fire aspect]", queries(suggest("aspect", "1.16.5")));
        same(bad, "offered: ench", "[enchanted]", queries(suggest("ench", "1.16.5")));
        same(bad, "offered: worn", "[damaged]", queries(suggest("worn", "1.16.5")));
        same(bad, "too short", "[]", queries(suggest("sh", "1.21")));
        same(bad, "by version", "false true true false", known("1.20.6").contains("breach") + " " + known("1.21").contains("breach") + " "
                + known("26.4").contains("lunge") + " " + known("1.12.2").contains("riptide"));
        return bad;
    }

    private static String queries(List<StashRadarGear> list) {
        List<String> out = new ArrayList<String>();
        for (StashRadarGear g : list) {
            out.add(g.query());
        }
        return out.toString();
    }

    private static String show(StashRadarGear g) {
        return g == null ? "null" : g.query() + " " + g.title() + " " + g.range;
    }

    private static void same(List<String> bad, String what, String expected, String got) {
        if (!expected.equals(got)) {
            bad.add("gear: " + what + ": expected " + expected + ", got " + got);
        }
    }
}
