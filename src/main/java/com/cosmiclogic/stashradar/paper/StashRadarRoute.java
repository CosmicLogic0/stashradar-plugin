package com.cosmiclogic.stashradar.paper;

import java.util.ArrayList;
import java.util.List;

/**
 * "/find next" (1.10.0): the results of the last search as stops, visited one after another, always the nearest one that
 * is left. Plain Java without any game classes, so the mod, Forge 1.12.2 and the Paper plugin walk the same way.
 */
public final class StashRadarRoute {

    /** This close (blocks) counts as having been there. */
    public static final double ARRIVED = 4.0;
    /** Only containers this close can have been emptied by the player: these are counted again. */
    public static final double REACH = 8.0;
    /** How long the results of a search can be walked. */
    public static final long KEEP_MILLIS = 15 * 60_000L;
    /** A single stop stays lit at least this long (seconds), if the server allows it: walking takes a while. */
    public static final int LIT_SECONDS = 30;

    /** One container, item frame or pile on the ground. */
    public static final class Stop {
        public final int x;
        public final int y;
        public final int z;
        /** The block type, "ITEM_FRAME" or the ground (see where()). */
        public final String where;
        public int count;
        /** What belongs here (1.13.0, "/find place"), or null: the same as everywhere else on the route. */
        public String what;
        boolean seen;

        public Stop(int x, int y, int z, String where, int count) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.where = where;
            this.count = count;
        }

        public double distance(double px, double py, double pz) {
            double dx = x + 0.5 - px, dy = y + 0.5 - py, dz = z + 0.5 - pz;
            return Math.sqrt(dx * dx + dy * dy + dz * dz);
        }
    }

    /** What was searched for, e.g. "Diamond". */
    public final String what;
    public final long madeMillis;
    private final List<Stop> stops;
    private Stop target;
    private boolean arrived;
    /** The player puts things away (1.13.0) instead of taking them out; the counts say how many are left to put in. */
    public boolean putting;

    public StashRadarRoute(String what, List<Stop> stops, long nowMillis) {
        this.what = what;
        this.stops = new ArrayList<Stop>(stops);
        this.madeMillis = nowMillis;
    }

    /** Where the player is being sent, or null while all results are shown. */
    public Stop target() {
        return target;
    }

    /** Everything that still has something in it. */
    public List<Stop> full() {
        List<Stop> out = new ArrayList<Stop>();
        for (Stop s : stops) {
            if (s.count > 0) {
                out.add(s);
            }
        }
        return out;
    }

    /** The items in all of them. */
    public int total() {
        int n = 0;
        for (Stop s : stops) {
            n += s.count;
        }
        return n;
    }

    /** How many stops come after this one. */
    public int left() {
        int n = 0;
        for (Stop s : stops) {
            n += s != target && !s.seen && s.count > 0 ? 1 : 0;
        }
        return n;
    }

    /**
     * Moves on to the nearest stop that is left, or returns null after the last one (the next call starts over). If the
     * light went out before the player got there, it's the same stop again.
     *
     * @param lit whether the current stop is still highlighted
     */
    public Stop next(double px, double py, double pz, boolean lit) {
        if (target != null && target.count > 0 && !arrived && !lit) {
            return target;
        }
        if (target != null) {
            target.seen = true;
        }
        Stop best = null;
        for (Stop s : stops) {
            if (!s.seen && s.count > 0 && (best == null || s.distance(px, py, pz) < best.distance(px, py, pz))) {
                best = s;
            }
        }
        target = best;
        arrived = false;
        if (best == null) {
            for (Stop s : stops) {
                s.seen = false;
            }
        }
        return best;
    }

    /** Called while the player walks. */
    public void walk(double px, double py, double pz) {
        arrived |= target != null && target.distance(px, py, pz) <= ARRIVED;
    }

    /** The stops the player can reach right now. */
    public List<Stop> near(double px, double py, double pz) {
        List<Stop> out = new ArrayList<Stop>();
        for (Stop s : stops) {
            if (s.count > 0 && s.distance(px, py, pz) <= REACH) {
                out.add(s);
            }
        }
        return out;
    }

    /** An arrow for where to go, as seen by a player looking at {@code yaw} (Minecraft's: 0 = south, 90 = west). */
    public static String arrow(double dx, double dz, float yaw) {
        double angle = Math.toDegrees(Math.atan2(-dx, dz)) - yaw;
        int i = (int) (Math.round(angle / 45.0) % 8 + 8) % 8;
        return "\u2191\u2197\u2192\u2198\u2193\u2199\u2190\u2196".substring(i, i + 1);
    }

    /** The line above the hotbar: "\u2197 14 blocks, 5 up: 12 Diamond in Chest (2 more)" or "Here: 12 Diamond in Chest". */
    public String bar(double px, double py, double pz, float yaw) {
        if (target == null) {
            return "";
        }
        double dx = target.x + 0.5 - px, dy = target.y + 0.5 - py, dz = target.z + 0.5 - pz;
        double flat = Math.sqrt(dx * dx + dz * dz);
        String line;
        if (target.distance(px, py, pz) <= ARRIVED) {
            line = "Here: ";
        } else {
            long up = Math.round(dy);
            long far = Math.round(flat);
            String height = up >= 3 ? up + " up" : up <= -3 ? -up + " down" : "";
            line = (flat < 1.5 ? (up > 0 ? "\u2b06 " : "\u2b07 ") : arrow(dx, dz, yaw) + " " + far + (far == 1 ? " block" : " blocks") + (height.isEmpty() ? "" : ", "))
                    + height + ": ";
        }
        return line + stopText() + more();
    }

    /** "12 Diamond in Chest". List searches count several items: "76 items in Chest". */
    public String stopText() {
        return target == null ? "" : (putting ? "put " : "") + target.count + " " + (target.what != null ? target.what : what.matches("\\d+ of \\d+ items") ? "items" : what) + " " + where(target.where);
    }

    static String where(String blockType) {
        return ContainerSearch.GROUND.equals(blockType) ? "on the ground" : "in " + ItemNames.prettyName(blockType);
    }

    /** " (2 more)", " (last one)". */
    public String more() {
        int left = left();
        return left == 0 ? " (last one)" : " (" + left + " more)";
    }

    /** Said when a stop is finished and the next one lights up by itself. */
    public String finished() {
        return putting ? "Done there. " : "That one is empty. ";
    }

    /** Said after the last stop. */
    public String done() {
        return full().isEmpty() ? putting ? "Everything is put away." : "All of them are empty now." : "That was the last one. /find next starts over.";
    }

    // ------------------------------------------------------------------ self-test, run on every version

    /** Returns what is wrong; empty = fine. */
    public static List<String> selfTest() {
        List<String> bad = new ArrayList<String>();
        List<Stop> stops = new ArrayList<Stop>();
        stops.add(new Stop(10, 64, 0, "CHEST", 5));
        stops.add(new Stop(20, 64, 0, "BARREL", 7));
        stops.add(new Stop(-4, 64, 0, ContainerSearch.GROUND, 2));
        StashRadarRoute r = new StashRadarRoute("Diamond", stops, 0);
        is(bad, "nothing lit up yet", "", r.bar(0, 64, 0, 0));
        is(bad, "nearest first", -4, r.next(0, 64, 0, false).x);
        is(bad, "two more", 2, r.left());
        is(bad, "light went out on the way: same stop", -4, r.next(0, 64, 0, false).x);
        is(bad, "skipped while lit", 10, r.next(0, 64, 0, true).x);
        // from 0.5: ten blocks east (x+) of someone who looks south (yaw 0) is to their left
        is(bad, "bar", "\u2190 10 blocks: 5 Diamond in Chest (1 more)", r.bar(0.5, 64.5, 0.5, 0));
        is(bad, "bar turned", "\u2191 10 blocks: 5 Diamond in Chest (1 more)", r.bar(0.5, 64.5, 0.5, -90));
        is(bad, "bar turned far", "\u2191 10 blocks: 5 Diamond in Chest (1 more)", r.bar(0.5, 64.5, 0.5, 630));
        is(bad, "bar below it", "\u2190 10 blocks, 12 up: 5 Diamond in Chest (1 more)", r.bar(0.5, 52.5, 0.5, 0));
        is(bad, "bar straight up", "\u2b06 12 up: 5 Diamond in Chest (1 more)", r.bar(10.5, 52.5, 0.5, 0));
        is(bad, "bar there", "Here: 5 Diamond in Chest (1 more)", r.bar(9, 64, 0, 0));
        r.walk(9, 64, 0);
        is(bad, "been there: the light may be out", 20, r.next(9, 64, 0, false).x);
        is(bad, "last one", "\u2190 10 blocks: 7 Diamond in Barrel (last one)", r.bar(10.5, 64.5, 0.5, 0));
        is(bad, "in reach", 2, r.near(15, 64, 0).size());
        is(bad, "after the last one", null, r.next(15, 64, 0, true));
        is(bad, "said at the end", "That was the last one. /find next starts over.", r.done());
        stops.get(1).count = 0;
        is(bad, "starts over without the empty one", 10, r.next(15, 64, 0, false).x);
        is(bad, "left after that", 1, r.left());
        is(bad, "total", 7, r.total());
        stops.get(0).count = 0;
        is(bad, "emptied: goes on by itself", -4, r.next(10, 64, 0, true).x);
        stops.get(2).count = 0;
        is(bad, "nothing left", null, r.next(10, 64, 0, true));
        is(bad, "all empty", "All of them are empty now.", r.done());
        String arrows = "";
        for (int yaw = 0; yaw < 360; yaw += 45) {
            arrows += arrow(0, 10, yaw);   // something south, while turning clockwise: it moves counterclockwise
        }
        is(bad, "arrows", "\u2191\u2196\u2190\u2199\u2193\u2198\u2192\u2197", arrows);
        StashRadarRoute list = new StashRadarRoute("3 of 4 items", java.util.Collections.singletonList(new Stop(0, 0, 0, "CHEST", 76)), 0);
        list.next(0, 0, 0, false);
        is(bad, "after a list search", "76 items in Chest", list.stopText());
        Stop home = new Stop(0, 0, 0, "CHEST", 64);
        home.what = "Dirt";
        StashRadarRoute put = new StashRadarRoute("items to put away", java.util.Collections.singletonList(home), 0);
        put.putting = true;
        put.next(0, 0, 0, false);
        is(bad, "putting things away", "Here: put 64 Dirt in Chest (last one)", put.bar(0, 0, 0, 0));
        home.count = 0;
        is(bad, "all put away", "Done there. Everything is put away.", put.finished() + put.done());
        return bad;
    }

    private static void is(List<String> bad, String what, Object want, Object got) {
        if (want == null ? got != null : !want.equals(got)) {
            bad.add("route: " + what + ": " + got + " instead of " + want);
        }
    }
}
