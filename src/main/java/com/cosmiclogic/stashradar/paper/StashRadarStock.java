package com.cosmiclogic.stashradar.paper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Everything stored nearby (1.11.0, "/find list"): one line per item with how many there are and in how many places,
 * plus how much room is left. Also reads what follows "/find list", cuts the list into pages and packs it for the
 * mod's Storage screen. Plain Java, shared by every version (Stash Radar Plugin has this copy).
 */
public final class StashRadarStock {

    /** Lines on one page of the chat answer. */
    public static final int PER_PAGE = 10;
    /** How long a list can be paged through before the containers are read again. */
    public static final long KEEP_MILLIS = 120_000L;
    /** Longest piece sent to the Storage screen in one message. */
    static final int PIECE = 6000;
    /** What the messages for the Storage screen start with (after the HUD key). */
    public static final String DATA = "list|";

    /** Ways to sort the list. */
    public enum Sort {
        COUNT("count"), NAME("name"), PLACES("places");

        /** What is typed after "by:". */
        public final String word;

        Sort(String word) {
            this.word = word;
        }

        public Sort next() {
            return values()[(ordinal() + 1) % values().length];
        }
    }

    /** One item. */
    public static final class Kind {
        public final String id;
        public String name;
        public long count;
        public int places;
        private String lastPlace;

        Kind(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    private final Map<String, Kind> kinds = new LinkedHashMap<String, Kind>();
    /** How far was looked. */
    public final int range;
    public final long madeAt;
    /** Containers read (empty ones too), and their slots. */
    public int containers;
    public int slots;
    public int free;

    public StashRadarStock(int range, long now) {
        this.range = range;
        this.madeAt = now;
    }

    /** A container that was read, whatever is in it. */
    public void container(int slots, int free) {
        containers++;
        this.slots += slots;
        this.free += free;
    }

    /** Adds a stack. One place's stacks have to be added one after the other. */
    public void add(String id, String name, long count, String place) {
        if (count <= 0) {
            return;
        }
        Kind k = kinds.get(id);
        if (k == null) {
            k = new Kind(id, name);
            kinds.put(id, k);
        }
        k.count += count;
        if (!place.equals(k.lastPlace)) {
            k.lastPlace = place;
            k.places++;
        }
    }

    public int size() {
        return kinds.size();
    }

    public long total() {
        long n = 0;
        for (Kind k : kinds.values()) {
            n += k.count;
        }
        return n;
    }

    public Kind get(String id) {
        return kinds.get(id);
    }

    public boolean isOld(long now) {
        return now - madeAt > KEEP_MILLIS || now < madeAt;
    }

    /** The items whose name or id contains the text ("" = all), sorted. */
    public List<Kind> list(String filter, final Sort sort) {
        String q = filter.trim().toLowerCase(Locale.ROOT);
        List<Kind> out = new ArrayList<Kind>();
        for (Kind k : kinds.values()) {
            if (q.isEmpty() || k.name.toLowerCase(Locale.ROOT).contains(q) || k.id.contains(q.replace(' ', '_'))) {
                out.add(k);
            }
        }
        Collections.sort(out, new Comparator<Kind>() {
            @Override
            public int compare(Kind a, Kind b) {
                int c = sort == Sort.COUNT ? Long.compare(b.count, a.count) : sort == Sort.PLACES ? b.places - a.places : 0;
                if (c == 0 && sort == Sort.PLACES) {
                    c = Long.compare(b.count, a.count);
                }
                return c != 0 ? c : a.name.compareToIgnoreCase(b.name) != 0 ? a.name.compareToIgnoreCase(b.name) : a.id.compareTo(b.id);
            }
        });
        return out;
    }

    // ---- words ----

    /** 12345 as "12,345". */
    public static String number(long n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    /** "12,345 items of 57 kinds in 14 containers". */
    public String summary() {
        return number(total()) + (total() == 1 ? " item" : " items") + " of " + size() + (size() == 1 ? " kind" : " kinds")
                + ", " + containers + (containers == 1 ? " container" : " containers") + " checked";
    }

    /** "120 of 378 slots are free (32%)", or "" when no container was read. */
    public String room() {
        return slots == 0 ? "" : number(free) + " of " + number(slots) + " slots are free (" + percent() + "%)";
    }

    /** Free slots in percent; 0 only when there is really no room, 100 only when everything is empty. */
    public int percent() {
        int p = slots == 0 ? 0 : (int) Math.round(100.0 * free / slots);
        return free > 0 && p == 0 ? 1 : free < slots && p == 100 ? 99 : p;
    }

    /** "in 3 places". */
    public static String places(int n) {
        return n == 1 ? "in 1 place" : "in " + n + " places";
    }

    // ---- pages ----

    public static int pages(int lines) {
        return Math.max(1, (lines + PER_PAGE - 1) / PER_PAGE);
    }

    /** The lines of one page (1 is the first; a number that's too high is the last page). */
    public static List<Kind> page(List<Kind> all, int page) {
        int p = Math.max(1, Math.min(page, pages(all.size())));
        return all.subList((p - 1) * PER_PAGE, Math.min(all.size(), p * PER_PAGE));
    }

    // ---- what was typed ----

    /** "/find list oak by:name r32 2". */
    public static final class Ask {
        public String text = "";
        public Sort sort = Sort.COUNT;
        /** 0 = not given. */
        public int page;
        /** -1 = not given. */
        public int range = -1;
        /** The Storage screen asks: answer with data. */
        public boolean data;

        /** The command for another page or another order. */
        public String command(int newPage, Sort newSort) {
            return "/find list " + (text.isEmpty() ? "" : text + " ") + (newSort == Sort.COUNT ? "" : "by:" + newSort.word + " ")
                    + (range > 0 ? "r" + range + " " : "") + newPage;
        }
    }

    public static Ask ask(String typed) {
        Ask a = new Ask();
        StringBuilder text = new StringBuilder();
        String[] words = typed.trim().split("\\s+");
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            String low = w.toLowerCase(Locale.ROOT);
            if (low.matches("r\\d{1,3}")) {
                a.range = Math.max(1, Math.min(256, Integer.parseInt(low.substring(1))));
            } else if (low.startsWith("by:")) {
                for (Sort s : Sort.values()) {
                    a.sort = low.substring(3).equals(s.word) ? s : a.sort;
                }
            } else if (i == words.length - 1 && low.matches("\\d{1,4}")) {
                a.page = Math.max(1, Integer.parseInt(low));
            } else if (i == 0 && low.equals("data:")) {
                a.data = true;
            } else if (!w.isEmpty()) {
                text.append(text.length() > 0 ? " " : "").append(w.replace("\"", ""));
            }
        }
        a.text = text.toString().trim();
        return a;
    }

    // ---- for the Storage screen ----

    /** The list as messages: "list|1|2|24|14|378|120|dirt,64,2;diamond,5,1" (piece, pieces, range, containers, slots, free, items). */
    public List<String> encode() {
        List<String> pieces = new ArrayList<String>();
        StringBuilder sb = new StringBuilder();
        for (Kind k : kinds.values()) {
            if (sb.length() > PIECE) {
                pieces.add(sb.toString());
                sb.setLength(0);
            }
            sb.append(sb.length() > 0 ? ";" : "").append(StashRadarLists.shorten(k.id)).append(',').append(k.count).append(',').append(k.places);
        }
        pieces.add(sb.toString());
        List<String> out = new ArrayList<String>();
        for (int i = 0; i < pieces.size(); i++) {
            out.add(DATA + (i + 1) + "|" + pieces.size() + "|" + range + "|" + containers + "|" + slots + "|" + free + "|" + pieces.get(i));
        }
        return out;
    }

    /** The answer when the player has to wait before the containers can be read again. */
    public static String waitData(long seconds) {
        return DATA + "wait|" + seconds;
    }

    /** Finds the name an item has on this computer. */
    public interface Namer {
        String name(String id);
    }

    /** Puts the messages together again. */
    public static final class Reader {
        private StashRadarStock making;
        private int nextPiece = 1;
        /** The last complete list, or null. */
        public StashRadarStock stock;
        /** Seconds to wait, when that was the answer; 0 otherwise. */
        public int wait;

        /** True when the list is complete now (or the answer is to wait). */
        public boolean accept(String data, Namer names, long now) {
            String[] p = data.split("\\|", -1);
            if (p.length == 3 && p[1].equals("wait")) {
                wait = Math.max(1, Integer.parseInt(p[2]));
                return true;
            }
            int piece = Integer.parseInt(p[1]);
            int pieces = Integer.parseInt(p[2]);
            if (piece == 1) {
                making = new StashRadarStock(Integer.parseInt(p[3]), now);
                making.containers = Integer.parseInt(p[4]);
                making.slots = Integer.parseInt(p[5]);
                making.free = Integer.parseInt(p[6]);
            } else if (making == null || piece != nextPiece) {
                making = null;   // a piece is missing
                return false;
            }
            nextPiece = piece + 1;
            for (String item : p[7].split(";")) {
                String[] n = item.split(",");
                if (n.length == 3) {
                    String id = n[0].indexOf(':') < 0 ? "minecraft:" + n[0] : n[0];
                    Kind k = new Kind(id, names.name(id));
                    k.count = Long.parseLong(n[1]);
                    k.places = Integer.parseInt(n[2]);
                    making.kinds.put(id, k);
                }
            }
            if (piece < pieces) {
                return false;
            }
            stock = making;
            making = null;
            wait = 0;
            return true;
        }
    }

    // ---- the last list of every player, so turning a page doesn't read the containers again ----

    public static final class Memory<K> {
        private final Map<K, StashRadarStock> last = new LinkedHashMap<K, StashRadarStock>();

        /** The player's last list if it's recent and just as far, or null. */
        public synchronized StashRadarStock get(K player, int range, long now) {
            StashRadarStock s = last.get(player);
            return s == null || s.isOld(now) || s.range != range ? null : s;
        }

        public synchronized void put(K player, StashRadarStock stock, long now) {
            Set<K> old = new HashSet<K>();
            for (Map.Entry<K, StashRadarStock> e : last.entrySet()) {
                if (e.getValue().isOld(now)) {
                    old.add(e.getKey());
                }
            }
            last.keySet().removeAll(old);
            last.put(player, stock);
        }
    }

    /** The same rules checked on every version: returns what's wrong (nothing = all good). */
    public static List<String> selfTest() {
        List<String> bad = new ArrayList<String>();
        StashRadarStock s = new StashRadarStock(24, 1000);
        same(bad, "nothing", "0 items of 0 kinds, 0 containers checked []", s.summary() + " [" + s.room() + "]");
        s.container(27, 25);
        s.add("minecraft:dirt", "Dirt", 64, "a");
        s.add("minecraft:dirt", "Dirt", 6, "a");
        s.add("minecraft:diamond", "Diamond", 5, "a");
        s.container(27, 0);
        s.add("minecraft:dirt", "Dirt", 1200, "b");
        s.add("test:apple_pie", "Apple Pie", 5, "b");
        s.add("minecraft:diamond", "Diamond", 0, "b");
        same(bad, "summary", "1,280 items of 3 kinds, 2 containers checked", s.summary());
        same(bad, "room", "25 of 54 slots are free (46%)", s.room());
        same(bad, "most first", "Dirt 1270 2, Apple Pie 5 1, Diamond 5 1, ", show(s.list("", Sort.COUNT)));
        same(bad, "by name", "Apple Pie 5 1, Diamond 5 1, Dirt 1270 2, ", show(s.list("", Sort.NAME)));
        same(bad, "by places", "Dirt 1270 2, Apple Pie 5 1, Diamond 5 1, ", show(s.list("", Sort.PLACES)));
        same(bad, "filtered by name", "Apple Pie 5 1, ", show(s.list(" apple P", Sort.COUNT)));
        same(bad, "filtered by id", "Apple Pie 5 1, ", show(s.list("test:", Sort.COUNT)));
        same(bad, "order goes round", "NAME PLACES COUNT", Sort.COUNT.next() + " " + Sort.NAME.next() + " " + Sort.PLACES.next());
        same(bad, "places in words", "in 1 place in 2 places", places(1) + " " + places(2));
        StashRadarStock full = new StashRadarStock(8, 0);
        full.container(1000, 1);
        same(bad, "one free slot isn't 0%", "1", full.percent() + "");
        full.free = 999;
        same(bad, "one used slot isn't 100%", "99", full.percent() + "");

        Ask a = ask("oak planks by:name r32 2");
        same(bad, "asking", "oak planks NAME 32 2 false", a.text + " " + a.sort + " " + a.range + " " + a.page + " " + a.data);
        same(bad, "the next page", "/find list oak planks by:name r32 3", a.command(3, a.sort));
        a = ask("");
        same(bad, "asking for all", "[] COUNT -1 0", "[" + a.text + "] " + a.sort + " " + a.range + " " + a.page);
        same(bad, "another order", "/find list by:places 1", a.command(1, Sort.PLACES));
        a = ask("data: r48");
        same(bad, "the screen asks", "[] 48 true", "[" + a.text + "] " + a.range + " " + a.data);

        StashRadarStock big = new StashRadarStock(64, 5);
        big.container(54, 3);
        for (int i = 0; i < 905; i++) {
            big.add("test:a_rather_long_item_name_" + i, "Item " + i, i + 1, "x");
        }
        List<Kind> all = big.list("", Sort.COUNT);
        same(bad, "pages", "1 1 2 91", pages(0) + " " + pages(10) + " " + pages(11) + " " + pages(all.size()));
        same(bad, "last page", "5 1", page(all, 500).size() + " " + page(all, 91).get(4).count);
        same(bad, "first page", "10 905", page(all, 0).size() + " " + page(all, 1).get(0).count);
        Reader r = new Reader();
        Namer namer = new Namer() {
            @Override
            public String name(String id) {
                return "N " + id;
            }
        };
        List<String> pieces = big.encode();
        boolean done = false;
        int longest = 0;
        for (String piece : pieces) {
            same(bad, "not complete too early", "false", done + "");
            done = r.accept(piece, namer, 7);
            longest = Math.max(longest, piece.length());
        }
        same(bad, "sent and read again", "true true true", done + " " + (pieces.size() > 3) + " " + (longest < PIECE + 300));
        same(bad, "the same list", "64 54 3 1 905 " + big.total(), r.stock.range + " " + r.stock.slots + " " + r.stock.free + " " + r.stock.containers
                + " " + r.stock.size() + " " + r.stock.total());
        r.accept(s.encode().get(0), namer, 7);
        same(bad, "short ids", "N minecraft:dirt 1270", r.stock.get("minecraft:dirt").name + " " + r.stock.get("minecraft:dirt").count);
        r.accept(pieces.get(0), namer, 7);
        same(bad, "a missing piece", "false 3", r.accept(pieces.get(2), namer, 7) + " " + r.stock.size());
        same(bad, "wait", "true 4", r.accept(waitData(4), namer, 7) + " " + r.wait);
        r.accept(new StashRadarStock(8, 0).encode().get(0), namer, 7);
        same(bad, "an empty list", "0 8 0", r.stock.size() + " " + r.stock.range + " " + r.wait);

        Memory<String> m = new Memory<String>();
        m.put("me", s, 1000);
        same(bad, "remembered", "true false false false", (m.get("me", 24, 2000) == s) + " " + (m.get("me", 32, 2000) != null) + " "
                + (m.get("you", 24, 2000) != null) + " " + (m.get("me", 24, 1001 + KEEP_MILLIS) != null));
        return bad;
    }

    private static String show(List<Kind> list) {
        StringBuilder sb = new StringBuilder();
        for (Kind k : list) {
            sb.append(k.name).append(' ').append(k.count).append(' ').append(k.places).append(", ");
        }
        return sb.toString();
    }

    private static void same(List<String> bad, String what, String expected, String got) {
        if (!expected.equals(got)) {
            bad.add("stored nearby: " + what + ": expected " + expected + ", got " + got);
        }
    }
}
