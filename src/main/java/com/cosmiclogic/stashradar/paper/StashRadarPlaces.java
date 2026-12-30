package com.cosmiclogic.stashradar.paper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * "Where does this go?" (1.13.0, "/find place"): works out which container each thing you carry belongs in: the one that
 * already has the most of it and still has room, else one with the same sort of things (other planks for planks). Plain
 * Java, shared by every version (this is a copy of the one in the mod).
 */
public final class StashRadarPlaces {

    /** Names listed in one line before "and 3 more". */
    private static final int NAMED = 4;

    /** Something to put away. The key tells things apart (id and name, so two kinds of potions are two things). */
    public static final class Thing {
        public final String key;
        public final String name;
        public final int perStack;
        public int count;

        public Thing(String key, String name, int count, int perStack) {
            this.key = key;
            this.name = name;
            this.count = count;
            this.perStack = Math.max(1, perStack);
        }

        @Override
        public String toString() {
            return count + " " + name;
        }
    }

    /** A container and what is in it. */
    public static final class Box {
        public final int x;
        public final int y;
        public final int z;
        public final String where;
        public final double distance;
        /** Empty slots; goes down while the plan is made. */
        public int free;
        private final Map<String, Integer> has = new LinkedHashMap<String, Integer>();
        private final Map<String, Integer> room = new LinkedHashMap<String, Integer>();
        private final Map<String, Integer> sorts = new LinkedHashMap<String, Integer>();

        public Box(int x, int y, int z, String where, double distance) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.where = where;
            this.distance = distance;
        }

        /** One of its stacks. */
        public void add(String key, String name, int count, int perStack) {
            has.put(key, has(key) + count);
            room.put(key, get(room, key) + Math.max(0, perStack - count));
            String sort = sort(name);
            sorts.put(sort, get(sorts, sort) + count);
        }

        public int has(String key) {
            return get(has, key);
        }

        /** How many more of this fit. */
        public int room(Thing t) {
            // a shulker box can't go into a shulker box
            boolean nested = where.toLowerCase(Locale.ROOT).endsWith("shulker_box") && t.key.toLowerCase(Locale.ROOT).contains("shulker_box");
            return nested ? 0 : get(room, t.key) + free * t.perStack;
        }

        private void take(Thing t, int n) {
            int inStacks = Math.min(n, get(room, t.key));
            int slots = (n - inStacks + t.perStack - 1) / t.perStack;
            free -= slots;
            room.put(t.key, get(room, t.key) - inStacks + slots * t.perStack - (n - inStacks));
        }

        private static int get(Map<String, Integer> map, String key) {
            Integer n = map.get(key);
            return n == null ? 0 : n;
        }
    }

    /** Some of one thing, into one container. */
    public static final class Put {
        public final Thing thing;
        public final int count;
        /** How many were in there before. */
        public final int had;
        /** How many more would fit after this. */
        public final int roomAfter;

        Put(Thing thing, int count, int had, int roomAfter) {
            this.thing = thing;
            this.count = count;
            this.had = had;
            this.roomAfter = roomAfter;
        }
    }

    /** Everything that goes into one container. */
    public static final class Drop {
        public final Box box;
        public final List<Put> puts = new ArrayList<Put>();

        Drop(Box box) {
            this.box = box;
        }

        public int total() {
            int n = 0;
            for (Put p : puts) {
                n += p.count;
            }
            return n;
        }

        /** "Cobblestone", or "items" for several. */
        public String what() {
            return puts.size() == 1 ? puts.get(0).thing.name : "items";
        }

        /** "64 Cobblestone, 32 Dirt". */
        public String text() {
            List<String> all = new ArrayList<String>();
            for (Put p : puts) {
                all.add(p.count + " " + p.thing.name);
            }
            return join(all);
        }

        /** How many of its things still have to be put in, given what the container has now and what the player still carries. */
        public int left(Counter inBox, Counter carried) {
            int n = 0;
            for (Put p : puts) {
                int now = inBox.count(p.thing.key);
                if (now < 0) {
                    return -1;   // that chunk isn't loaded
                }
                n += Math.min(Math.max(0, p.count - Math.max(0, now - p.had)), carried.count(p.thing.key));
            }
            return n;
        }
    }

    /** Counts the things with a key. */
    public interface Counter {
        int count(String key);
    }

    /** Where to go, nearest first. */
    public final List<Drop> drops = new ArrayList<Drop>();
    /** Things nobody stored anything like. */
    public final List<Thing> homeless = new ArrayList<Thing>();
    /** Things whose containers are full: the count is what doesn't fit. */
    public final List<Thing> full = new ArrayList<Thing>();
    /** The container with the most empty slots once everything is put away, or null if there is no room at all. */
    public Box roomiest;
    private final int asked;

    private StashRadarPlaces(int asked) {
        this.asked = asked;
    }

    /** The sort of thing a name says it is: its last word ("Oak Planks" are planks), or the word before "of" ("Potion of Healing"). */
    public static String sort(String name) {
        String n = name.trim().toLowerCase(Locale.ROOT);
        int of = n.indexOf(" of ");
        n = of > 0 ? n.substring(0, of) : n;
        n = n.substring(n.lastIndexOf(' ') + 1);
        return n.equals("block") ? "" : n;   // blocks of iron and blocks of coal have nothing in common
    }

    /** Puts the same things together: 3 stacks of dirt are 192 dirt. */
    public static void collect(List<Thing> into, String key, String name, int count, int perStack) {
        for (Thing t : into) {
            if (t.key.equals(key)) {
                t.count += count;
                return;
            }
        }
        into.add(new Thing(key, name, count, perStack));
    }

    public static StashRadarPlaces plan(List<Thing> things, List<Box> boxes) {
        StashRadarPlaces plan = new StashRadarPlaces(things.size());
        List<Thing> rest = new ArrayList<Thing>();
        for (final Thing t : things) {
            List<Box> homes = new ArrayList<Box>();
            for (Box b : boxes) {
                if (b.has(t.key) > 0) {
                    homes.add(b);
                }
            }
            Collections.sort(homes, new Comparator<Box>() {
                @Override
                public int compare(Box a, Box b) {
                    return a.has(t.key) != b.has(t.key) ? b.has(t.key) - a.has(t.key) : Double.compare(a.distance, b.distance);
                }
            });
            int left = plan.fill(t, homes, t.count);
            if (homes.isEmpty()) {
                rest.add(t);
            } else if (left > 0) {
                rest.add(new Thing(t.key, t.name, left, t.perStack));
                plan.full.add(rest.get(rest.size() - 1));
            }
        }
        // Things without a home, or whose homes are full, come after: they must not take the room of the others.
        for (Thing t : rest) {
            final String sort = sort(t.name);
            List<Box> alike = new ArrayList<Box>();
            for (Box b : boxes) {
                if (!sort.isEmpty() && Box.get(b.sorts, sort) > 0 && b.has(t.key) == 0) {
                    alike.add(b);
                }
            }
            Collections.sort(alike, new Comparator<Box>() {
                @Override
                public int compare(Box a, Box b) {
                    int na = Box.get(a.sorts, sort), nb = Box.get(b.sorts, sort);
                    return na != nb ? nb - na : Double.compare(a.distance, b.distance);
                }
            });
            int left = plan.fill(t, alike, t.count);
            boolean wasFull = plan.full.remove(t);
            if (left > 0) {
                (wasFull || !alike.isEmpty() ? plan.full : plan.homeless).add(new Thing(t.key, t.name, left, t.perStack));
            }
        }
        Collections.sort(plan.drops, new Comparator<Drop>() {
            @Override
            public int compare(Drop a, Drop b) {
                return Double.compare(a.box.distance, b.box.distance);
            }
        });
        for (Box b : boxes) {
            if (b.free > 0 && (plan.roomiest == null || b.free > plan.roomiest.free || b.free == plan.roomiest.free && b.distance < plan.roomiest.distance)) {
                plan.roomiest = b;
            }
        }
        return plan;
    }

    /** Fills these containers in this order; returns how many are left over. */
    private int fill(Thing t, List<Box> boxes, int count) {
        for (Box b : boxes) {
            int n = Math.min(count, b.room(t));
            if (n <= 0) {
                continue;
            }
            Drop drop = null;
            for (Drop d : drops) {
                drop = d.box == b ? d : drop;
            }
            if (drop == null) {
                drop = new Drop(b);
                drops.add(drop);
            }
            b.take(t, n);
            drop.puts.add(new Put(t, n, b.has(t.key), b.room(t)));
            count -= n;
            if (count == 0) {
                break;
            }
        }
        return count;
    }

    public int total() {
        int n = 0;
        for (Drop d : drops) {
            n += d.total();
        }
        return n;
    }

    // ---- what is said ----

    /** How this version names a container and its place. */
    public interface Words {
        /** "in Chest" */
        String in(Box box);

        /** "at 1, 64, 5 (12 blocks north)" */
        String at(Box box);
    }

    /** The answer in chat, the first line without the name of the mod. {@code listed} = the most containers in it. */
    public List<String> lines(Words words, int range, int listed) {
        List<String> out = new ArrayList<String>();
        if (drops.isEmpty()) {
            out.add(full.isEmpty() ? "Nothing like " + names(homeless) + " is stored within " + range + " blocks."
                    : "No room for " + names(full) + ": the containers with it are full.");
        } else {
            out.add((asked == 1 ? drops.get(0).puts.get(0).thing.name + " goes in " : "Your things go in ")
                    + drops.size() + (drops.size() == 1 ? " container:" : " containers:"));
            for (Drop d : drops.subList(0, Math.min(listed, drops.size()))) {
                out.add(" " + d.text() + " " + words.in(d.box) + " " + words.at(d.box));
                if (asked == 1) {
                    Put p = d.puts.get(0);
                    out.add("   " + (p.had > 0 ? StashRadarStock.number(p.had) + " there already" : "None there yet, but other " + sort(p.thing.name))
                            + ", " + (p.roomAfter > 0 ? "room for " + StashRadarStock.number(p.roomAfter) + " more after that" : "full after that") + ".");
                }
            }
            if (drops.size() > listed) {
                out.add(" ...and " + (drops.size() - listed) + " more, all outlined.");
            }
            if (!full.isEmpty()) {
                out.add(" No room left for " + names(full) + ".");
            }
            if (!homeless.isEmpty()) {
                out.add(" Nothing like these is stored here: " + names(homeless) + ".");
            }
        }
        if (roomiest != null && !(full.isEmpty() && homeless.isEmpty())) {
            out.add(" Most room: " + words.in(roomiest) + " " + words.at(roomiest) + ", " + roomiest.free + (roomiest.free == 1 ? " free slot." : " free slots."));
        }
        return out;
    }

    private static String names(List<Thing> things) {
        List<String> all = new ArrayList<String>();
        for (Thing t : things) {
            all.add(t.name);
        }
        return join(all);
    }

    private static String join(List<String> all) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < all.size(); i++) {
            if (i == NAMED && all.size() > NAMED + 1) {
                return sb + " and " + (all.size() - i) + " more";
            }
            sb.append(i > 0 ? ", " : "").append(all.get(i));
        }
        return sb.toString();
    }

    // ---- what was typed ----

    /** "/find place", "/find place all r32", "/find place oak planks 16". */
    public static final class Ask {
        /** Everything in the inventory (not the hotbar). */
        public boolean all;
        /** An item's name or id, or "" for the one in the hand. */
        public String item = "";
        /** -1 = not given. */
        public int range = -1;
    }

    public static Ask ask(String typed) {
        Ask a = new Ask();
        String t = typed.trim();
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(^|.*\\s)r?(\\d{1,3})").matcher(t);
        if (m.matches()) {
            a.range = Math.max(1, Math.min(256, Integer.parseInt(m.group(2))));
            t = m.group(1).trim();
        }
        a.all = t.equalsIgnoreCase("all");
        a.item = a.all || t.equalsIgnoreCase("held") ? "" : t;
        return a;
    }

    // ------------------------------------------------------------------ self-test, run on every version

    private static Box box(int x, int free, Object... stacks) {
        Box b = new Box(x, 64, 0, "minecraft:chest", x);
        b.free = free;
        for (int i = 0; i < stacks.length; i += 2) {
            b.add((String) stacks[i], (String) stacks[i], (Integer) stacks[i + 1], 64);
        }
        return b;
    }

    private static List<Thing> things(Object... in) {
        List<Thing> out = new ArrayList<Thing>();
        for (int i = 0; i < in.length; i += 2) {
            collect(out, (String) in[i], (String) in[i], (Integer) in[i + 1], 64);
        }
        return out;
    }

    private static String show(StashRadarPlaces p) {
        StringBuilder sb = new StringBuilder();
        for (Drop d : p.drops) {
            sb.append(d.box.x).append(": ").append(d.text()).append("; ");
        }
        return sb + "full " + p.full + " homeless " + p.homeless + " room " + (p.roomiest == null ? "none" : p.roomiest.x + "/" + p.roomiest.free);
    }

    /** Returns what is wrong; empty = fine. */
    public static List<String> selfTest() {
        List<String> bad = new ArrayList<String>();
        is(bad, "sorts", "planks potion  dirt block", sort("Oak Planks") + " " + sort("Potion of Healing") + " " + sort("Block of Iron") + " " + sort("Dirt")
                + " " + (sort("Stone Block").isEmpty() ? "block" : "?"));
        List<Box> boxes = new ArrayList<Box>();
        boxes.add(box(2, 5, "Dirt", 10));
        boxes.add(box(8, 1, "Dirt", 64, "Dirt", 60, "Oak Planks", 3));
        is(bad, "most of it, then the next one", "2: 32 Dirt; 8: 68 Dirt; full [] homeless [] room 2/5", show(plan(things("Dirt", 64, "Dirt", 36), boxes)));
        boxes = new ArrayList<Box>();
        boxes.add(box(2, 0, "Dirt", 60));
        boxes.add(box(8, 3, "Oak Planks", 3));
        is(bad, "full, other planks, nothing alike", "2: 4 Dirt; 8: 70 Birch Planks; full [60 Dirt] homeless [5 Bone] room 8/1",
                show(plan(things("Dirt", 64, "Bone", 5, "Birch Planks", 70), boxes)));
        boxes = new ArrayList<Box>();
        boxes.add(box(8, 1, "Oak Planks", 64));
        is(bad, "those with a home first", "8: 64 Oak Planks; full [1 Birch Planks] homeless [] room none",
                show(plan(things("Birch Planks", 1, "Oak Planks", 64), boxes)));
        is(bad, "no containers", "full [] homeless [1 Dirt] room none", show(plan(things("Dirt", 1), new ArrayList<Box>())));
        Box shulker = new Box(1, 1, 1, "minecraft:red_shulker_box", 1);
        shulker.free = 9;
        is(bad, "no box in a box", "0 576", shulker.room(new Thing("minecraft:shulker_box|Shulker Box", "Shulker Box", 1, 1)) + " " + shulker.room(new Thing("Dirt", "Dirt", 1, 64)));

        Words words = new Words() {
            @Override
            public String in(Box box) {
                return "in Chest";
            }

            @Override
            public String at(Box box) {
                return "at " + box.x;
            }
        };
        boxes = new ArrayList<Box>();
        boxes.add(box(8, 1, "Dirt", 60, "Dirt", 1200));
        StashRadarPlaces one = plan(things("Dirt", 64), boxes);
        is(bad, "one thing", "[Dirt goes in 1 container:,  64 Dirt in Chest at 8,    1,260 there already, room for 4 more after that.]", one.lines(words, 16, 3).toString());
        boxes.set(0, box(8, 1, "Oak Planks", 60));
        is(bad, "only alike", "[Birch Planks goes in 1 container:,  64 Birch Planks in Chest at 8,    None there yet, but other planks, full after that.]",
                plan(things("Birch Planks", 64), boxes).lines(words, 16, 3).toString());
        boxes.set(0, box(8, 2, "Oak Planks", 60));
        is(bad, "nothing alike", "[Nothing like Bone is stored within 16 blocks.,  Most room: in Chest at 8, 2 free slots.]", plan(things("Bone", 64), boxes).lines(words, 16, 3).toString());
        boxes.set(0, box(8, 0, "Bone", 64));
        is(bad, "full", "[No room for Bone: the containers with it are full.]", plan(things("Bone", 64), boxes).lines(words, 16, 3).toString());
        boxes.clear();
        boxes.add(box(3, 1, "Dirt", 1));
        boxes.add(box(5, 1, "Bone", 1));
        is(bad, "several", "[Your things go in 2 containers:,  2 Dirt in Chest at 3,  ...and 1 more, all outlined.,  Nothing like these is stored here: a, b, c, d and 2 more.,"
                + "  Most room: in Chest at 3, 1 free slot.]", plan(things("Dirt", 2, "Bone", 2, "a", 1, "b", 1, "c", 1, "d", 1, "e", 1, "f", 1), boxes).lines(words, 16, 1).toString());

        final int[] now = {1260, 64};
        Counter inBox = new Counter() {
            @Override
            public int count(String key) {
                return now[0];
            }
        };
        Counter carried = new Counter() {
            @Override
            public int count(String key) {
                return now[1];
            }
        };
        Drop d = one.drops.get(0);
        String left = d.left(inBox, carried) + " ";
        now[0] = 1300;
        now[1] = 24;
        left += d.left(inBox, carried) + " ";
        now[0] = 1200;
        left += d.left(inBox, carried) + " ";
        now[1] = 0;
        left += d.left(inBox, carried) + " ";
        now[0] = -1;
        is(bad, "still to put in", "64 24 24 0 -1", left + d.left(inBox, carried));

        String asked = "";
        for (String t : new String[]{"", "all", "ALL r32", "oak planks 16", "held 8", "12", "minecraft:dirt"}) {
            Ask a = ask(t);
            asked += a.all + "/" + a.item + "/" + a.range + " ";
        }
        is(bad, "asking", "false//-1 true//-1 true//32 false/oak planks/16 false//8 false//12 false/minecraft:dirt/-1 ", asked);
        return bad;
    }

    private static void is(List<String> bad, String what, String want, String got) {
        if (!want.equals(got)) {
            bad.add("where does this go: " + what + ": " + got + " instead of " + want);
        }
    }
}
