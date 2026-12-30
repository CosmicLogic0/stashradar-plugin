package com.cosmiclogic.stashradar.paper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Searching for several items at once (1.7.0, "/find all diamond, 64 oak planks, #logs 32"): reading the list, putting
 * the results of the single searches together and the words of the answer. Plain Java, shared by every version (Stash
 * Radar Plugin has this copy), so the self-tests can check it directly.
 */
public final class StashRadarLists {

    /** Most items in one list. */
    public static final int MAX = 9;
    /** A whole chat command may be 256 characters long. */
    public static final int MAX_LENGTH = 230;

    private StashRadarLists() {
    }

    /** Tells the reader whether some words together are one item ("golden carrot"). */
    public interface Names {
        boolean isItem(String words);
    }

    /** One entry of a list. */
    public static final class Want {
        /** What the player typed: "diamond", "#logs", "golden carrot". */
        public final String text;
        /** How many they need, or 0 when they didn't say. */
        public final int amount;

        public Want(String text, int amount) {
            this.text = text;
            this.amount = amount;
        }

        @Override
        public String toString() {
            return amount > 0 ? amount + " " + text : text;
        }
    }

    /** A list as it was typed. */
    public static final class Parsed {
        public final List<Want> wants = new ArrayList<Want>();
        /** The number at the end, or -1. */
        public int range = -1;
        /** True when there were more than {@link #MAX} entries (the rest is left out). */
        public boolean tooMany;
    }

    /**
     * Reads "diamond, 64 oak planks, #logs 32". Commas separate the items; a number in front (or "x64" behind) is how
     * many are needed; a number at the very end is the range. Without commas every word is an item, unless all of them
     * together are one.
     */
    public static Parsed parse(String typed, Names names) {
        Parsed out = new Parsed();
        List<String> parts = split(typed);
        if (parts.isEmpty()) {
            return out;
        }
        boolean commas = parts.size() > 1 || typed.trim().endsWith(",");
        String last = parts.get(parts.size() - 1);
        int space = last.lastIndexOf(' ');
        String end = last.substring(space + 1);
        if (end.matches("\\d{1,3}") && (space > 0 || parts.size() > 1)) {
            out.range = Math.max(1, Integer.parseInt(end));
            parts.remove(parts.size() - 1);
            if (space > 0) {
                parts.add(last.substring(0, space).trim());
            }
        }
        if (!commas && !names.isItem(want(parts.get(0)).text) && parts.get(0).indexOf('[') < 0 && parts.get(0).indexOf('{') < 0) {
            String[] words = parts.remove(0).split(" ");
            for (int i = 0; i < words.length; i++) {
                // "64 diamond 3 emerald": a number belongs to the word after it.
                parts.add(words[i].matches("\\d{1,5}x?") && i + 1 < words.length ? words[i] + " " + words[++i] : words[i]);
            }
        }
        for (String part : parts) {
            Want w = want(part);
            boolean known = w.text.isEmpty();
            for (Want before : out.wants) {
                known |= before.text.equalsIgnoreCase(w.text);
            }
            if (known) {
                continue;
            }
            if (out.wants.size() >= MAX) {
                out.tooMany = true;
                break;
            }
            out.wants.add(w);
        }
        return out;
    }

    /** "64 oak planks", "64x oak planks" and "oak planks x64" all mean the same. */
    static Want want(String part) {
        String p = part.trim();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d{1,5})x?\\s+(.+)|(.+)\\s+x(\\d{1,5})").matcher(p);
        if (m.matches()) {
            boolean front = m.group(1) != null;
            return new Want(clean(front ? m.group(2) : m.group(3)), Integer.parseInt(front ? m.group(1) : m.group(4)));
        }
        return new Want(clean(p), 0);
    }

    private static String clean(String text) {
        return text.indexOf('[') >= 0 || text.indexOf('{') >= 0 ? text.trim() : text.replace("\"", "").trim();
    }

    /** Splits on commas, but not inside [ ], { } or quotes (diamond_sword[damage=5,...]). */
    private static List<String> split(String typed) {
        List<String> out = new ArrayList<String>();
        StringBuilder sb = new StringBuilder();
        int depth = 0;
        boolean quoted = false;
        for (char c : (typed + ",").toCharArray()) {
            if (c == '"') {
                quoted = !quoted;
            } else if (c == '[' || c == '{') {
                depth++;
            } else if (c == ']' || c == '}') {
                depth--;
            }
            if (c == ',' && depth <= 0 && !quoted) {
                add(out, sb);
            } else {
                sb.append(c);
            }
        }
        add(out, sb);   // an unclosed quote or bracket
        return out;
    }

    private static void add(List<String> out, StringBuilder sb) {
        String s = sb.toString().trim().replaceAll("\\s+", " ");
        sb.setLength(0);
        if (!s.isEmpty()) {
            out.add(s);
        }
    }

    /** One container (or spot on the ground) and how many of each entry are in it. */
    public static final class Place {
        public final int x;
        public final int y;
        public final int z;
        public final String where;
        public final double distance;
        public final int[] counts;

        Place(int x, int y, int z, String where, double distance, int wants) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.where = where;
            this.distance = distance;
            this.counts = new int[wants];
        }

        /** How many different entries of the list are here. */
        public int kinds() {
            int n = 0;
            for (int c : counts) {
                n += c > 0 ? 1 : 0;
            }
            return n;
        }

        public int total() {
            int n = 0;
            for (int c : counts) {
                n += c;
            }
            return n;
        }
    }

    /** Puts the results of one search per entry together. */
    public static final class Results {
        private final int wants;
        private final Map<String, Place> places = new LinkedHashMap<String, Place>();

        public Results(int wants) {
            this.wants = wants;
        }

        public void add(int want, int x, int y, int z, String where, int count, double distance) {
            String key = x + " " + y + " " + z + " " + where;
            Place p = places.get(key);
            if (p == null) {
                p = new Place(x, y, z, where, distance, wants);
                places.put(key, p);
            }
            p.counts[want] += count;
        }

        /** The places with the most different entries first, then the nearest. */
        public List<Place> best() {
            List<Place> out = new ArrayList<Place>(places.values());
            Collections.sort(out, new Comparator<Place>() {
                @Override
                public int compare(Place a, Place b) {
                    return a.kinds() != b.kinds() ? b.kinds() - a.kinds() : Double.compare(a.distance, b.distance);
                }
            });
            return out;
        }

        /** How many of this entry are stored nearby. */
        public int stored(int want) {
            int n = 0;
            for (Place p : places.values()) {
                n += p.counts[want];
            }
            return n;
        }

        /** The nearest place with this entry, or null. */
        public Place nearest(int want) {
            Place best = null;
            for (Place p : places.values()) {
                if (p.counts[want] > 0 && (best == null || p.distance < best.distance)) {
                    best = p;
                }
            }
            return best;
        }
    }

    /** True when there is enough of an entry: as many as asked for, or at least one stored nearby. */
    public static boolean enough(int amount, int stored, int mine) {
        return amount > 0 ? (long) stored + mine >= amount : stored > 0;
    }

    /** "40 nearby, you have 10, 14 of 64 missing": {@code mine} is what the player carries or has in the ender chest. */
    public static String status(int amount, int stored, int mine) {
        StringBuilder sb = new StringBuilder(stored > 0 ? stored + " nearby" : "none nearby");
        if (mine > 0) {
            sb.append(", you have ").append(mine);
        }
        if (amount > 0) {
            long missing = (long) amount - stored - mine;
            sb.append(missing > 0 ? ", " + missing + " of " + amount + " missing" : ", enough for " + amount);
        }
        return sb.toString();
    }

    /** The HUD's part of the data for one entry: "Oak Planks,40,64" (name, how many there are, how many are needed). */
    public static String hud(String name, int have, int amount) {
        return name.replace('|', '/').replace(',', ' ').replace(';', ' ') + "," + have + "," + amount;
    }

    /** Reads the HUD's list back: "Diamond x12", "Oak Planks 40/64". Unreadable entries are left out. */
    public static List<String> hudLines(String data) {
        List<String> out = new ArrayList<String>();
        for (String entry : data.split(";")) {
            String[] n = entry.split(",");
            if (n.length == 3 && n[1].matches("\\d{1,9}") && n[2].matches("\\d{1,9}") && out.size() < MAX) {
                out.add(n[0] + ("0".equals(n[2]) ? " x" + n[1] : " " + n[1] + "/" + n[2]));
            }
        }
        return out;
    }

    /** "minecraft:oak_planks" is short for a list: the command has room for 256 characters. */
    public static String shorten(String id) {
        return id.startsWith("minecraft:") ? id.substring(10) : id.startsWith("#minecraft:") ? "#" + id.substring(11) : id;
    }

    /**
     * The list a player is putting together in the search screen: adds a search ("minecraft:diamond", "#logs", name "x",
     * or a whole saved list), or takes it out again if it's in there. False when it doesn't fit.
     */
    public static boolean toggle(List<String> list, String query, int amount) {
        if (query.startsWith("all ")) {
            List<String> parts = split(query.substring(4));
            list.clear();
            list.addAll(parts.subList(0, Math.min(MAX, parts.size())));
            return true;
        }
        String text = shorten(query.startsWith("name ") ? query.substring(5).replace("\"", "").replace(',', ' ').trim() : query);
        for (int i = 0; i < list.size(); i++) {
            if (want(list.get(i)).text.equals(text)) {
                list.remove(i);
                if (amount <= 0) {
                    return true;
                }
                break;   // a new amount replaces the old one
            }
        }
        String entry = new Want(text, amount).toString();
        if (text.isEmpty() || list.size() >= MAX || query(list).length() + entry.length() + 2 > MAX_LENGTH) {
            return false;
        }
        list.add(entry);
        return true;
    }

    /** What follows "/find " for a list. */
    public static String query(List<String> list) {
        StringBuilder sb = new StringBuilder("all ");
        for (int i = 0; i < list.size(); i++) {
            sb.append(i > 0 ? ", " : "").append(list.get(i));
        }
        // One entry that is a single word would be read the same with or without a comma; "ore box" needs it.
        return list.size() == 1 ? sb.append(',').toString() : sb.toString();
    }

    // ---- "/find refill" (1.8.0) ----

    /** One stack a player carries. */
    public static final class Stack {
        final String id;
        final int count;
        final int max;
        final boolean hotbar;

        /** {@code hotbar}: this stack should be kept full (the hotbar and the off hand). */
        public Stack(String id, int count, int max, boolean hotbar) {
            this.id = id;
            this.count = count;
            this.max = max;
            this.hotbar = hotbar;
        }
    }

    /**
     * What it takes to fill up the stacks in the hotbar, as a list to search for ("all 64 torch, 128 cobblestone").
     * Things that don't stack and things the player has enough of elsewhere in the inventory are left out. Null when
     * nothing is running low.
     */
    public static String refill(List<Stack> carried) {
        Map<String, int[]> need = new LinkedHashMap<String, int[]>();
        for (Stack s : carried) {
            if (s.hotbar && s.max > 1) {
                int[] n = need.get(s.id);
                if (n == null) {
                    n = new int[2];
                    need.put(s.id, n);
                }
                n[0] += s.max;
            }
        }
        for (Stack s : carried) {
            if (need.containsKey(s.id)) {
                need.get(s.id)[1] += s.count;
            }
        }
        List<String> list = new ArrayList<String>();
        for (Map.Entry<String, int[]> e : need.entrySet()) {
            if (e.getValue()[1] < e.getValue()[0]) {
                toggle(list, e.getKey(), e.getValue()[0]);
            }
        }
        return list.isEmpty() ? null : query(list);
    }

    /** The number in front of what was typed in the search box ("64 dia"), or 0. */
    public static int amount(String typed) {
        return want(typed).amount;
    }

    /** What was typed without the number ("dia"). */
    public static String withoutAmount(String typed) {
        Want w = want(typed);
        return w.amount > 0 ? w.text : typed;
    }

    /** What a saved list looks like in the search screen: "all diamond, #logs" becomes "Diamond, #logs". */
    public static String title(String query) {
        StringBuilder sb = new StringBuilder();
        for (String part : split(query.startsWith("all ") ? query.substring(4) : query)) {
            sb.append(sb.length() > 0 ? ", " : "").append(part.startsWith("#") ? part : ItemNames.prettyName(part.replace(' ', '_')));
        }
        return sb.toString();
    }

    /** The same rules checked on every version: returns what's wrong (nothing = all good). */
    public static List<String> selfTest() {
        List<String> bad = new ArrayList<String>();
        Names names = new Names() {
            @Override
            public boolean isItem(String words) {
                return words.equals("golden carrot") || words.equals("diamond") || words.equals("oak planks");
            }
        };
        same(bad, "commas, amounts and a range", "[diamond, 64 oak planks, #logs] 32", show(parse("diamond, 64 oak planks,#logs 32", names)));
        same(bad, "a range after the last comma", "[diamond, emerald] 24", show(parse("diamond, emerald, 24", names)));
        same(bad, "no range", "[diamond, 5 emerald] -1", show(parse("diamond, emerald x5", names)));
        same(bad, "words without commas", "[diamond, 3 emerald, #logs] 16", show(parse("diamond 3x emerald #logs 16", names)));
        same(bad, "one item with a space", "[golden carrot] -1", show(parse("golden carrot", names)));
        same(bad, "one item with an amount", "[64 golden carrot] -1", show(parse("64 golden carrot", names)));
        same(bad, "the same item twice counts once", "[diamond] -1", show(parse("diamond, Diamond", names)));
        same(bad, "nothing", "[] -1", show(parse(" , ,", names)));
        same(bad, "commas inside brackets", "[sword[a=1,b=2], diamond] -1", show(parse("sword[a=1,b=2], diamond", names)));
        Parsed many = parse("a,b,c,d,e,f,g,h,i,j", names);
        same(bad, "at most " + MAX, "9 true", many.wants.size() + " " + many.tooMany);
        Results r = new Results(2);
        r.add(0, 1, 2, 3, "minecraft:chest", 5, 4.0);
        r.add(0, 9, 2, 3, "minecraft:barrel", 7, 9.0);
        r.add(1, 9, 2, 3, "minecraft:barrel", 1, 9.0);
        same(bad, "the container with the most entries comes first", "9 2 8", r.best().get(0).x + " " + r.best().get(0).kinds() + " " + r.best().get(0).total());
        same(bad, "totals and nearest", "2 12 1 1", r.best().size() + " " + r.stored(0) + " " + r.stored(1) + " " + r.nearest(0).x);
        same(bad, "what's missing", "40 nearby, you have 10, 14 of 64 missing", status(64, 40, 10));
        same(bad, "enough", "60 nearby, you have 10, enough for 64", status(64, 60, 10));
        same(bad, "no amount", "none nearby, you have 3", status(0, 0, 3));
        same(bad, "enough or not", "true false true false", enough(64, 60, 4) + " " + enough(64, 60, 3) + " " + enough(0, 1, 0) + " " + enough(0, 0, 9));
        same(bad, "HUD lines", "[Diamond x12, Oak Planks 40/64]", hudLines(hud("Diamond", 12, 0) + ";" + hud("Oak Planks", 40, 64) + ";broken").toString());
        same(bad, "title of a saved list", "Diamond, 64 Oak Planks, #logs", title("all diamond, 64 oak_planks, #logs"));
        List<String> list = new ArrayList<String>();
        toggle(list, "minecraft:diamond", 0);
        toggle(list, "#minecraft:logs", 5);
        toggle(list, "name \"ore box\"", 0);
        toggle(list, "#minecraft:logs", 64);
        same(bad, "putting a list together", "all diamond, ore box, 64 #logs", query(list));
        toggle(list, "minecraft:diamond", 0);
        same(bad, "taking one out again", "all ore box, 64 #logs", query(list));
        toggle(list, "all diamond, 3 emerald", 0);
        same(bad, "opening a saved list", "[diamond, 3 emerald]", list.toString());
        for (int i = 0; i < 20; i++) {
            toggle(list, "test:item_" + i, 0);
        }
        same(bad, "a full list", MAX + " false", list.size() + " " + toggle(list, "minecraft:dirt", 0));
        same(bad, "one name with a space stays one", "[ore box] 32", show(parse(query(Collections.singletonList("ore box")).substring(4) + " 32", names)));
        same(bad, "amount in the search box", "64 dia 0 dia", amount("64 dia") + " " + withoutAmount("64 dia") + " " + amount("dia") + " " + withoutAmount("dia"));
        List<Stack> bar = new ArrayList<Stack>();
        same(bad, "refill: nothing carried", "null", String.valueOf(refill(bar)));
        bar.add(new Stack("minecraft:torch", 10, 64, true));
        bar.add(new Stack("minecraft:diamond_sword", 1, 1, true));
        bar.add(new Stack("minecraft:cobblestone", 64, 64, true));
        bar.add(new Stack("minecraft:cobblestone", 5, 64, true));
        bar.add(new Stack("minecraft:bread", 3, 64, true));
        bar.add(new Stack("minecraft:bread", 64, 64, false));
        bar.add(new Stack("minecraft:dirt", 2, 64, false));
        same(bad, "refill: low stacks only", "all 64 torch, 128 cobblestone", refill(bar));
        same(bad, "refill: one thing", "[64 torch] 24", show(parse(refill(bar.subList(0, 2)).substring(4) + " 24", names)));
        bar.add(new Stack("minecraft:torch", 54, 64, false));
        bar.add(new Stack("minecraft:cobblestone", 59, 64, false));
        same(bad, "refill: enough in the inventory", "null", String.valueOf(refill(bar)));
        return bad;
    }

    private static String show(Parsed p) {
        return p.wants + " " + p.range;
    }

    private static void same(List<String> bad, String what, String expected, String got) {
        if (!expected.equals(got)) {
            bad.add("list: " + what + ": expected " + expected + ", got " + got);
        }
    }
}
