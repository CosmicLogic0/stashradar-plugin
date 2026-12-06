package com.cosmiclogic.stashradar.paper;

import org.bukkit.Color;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.entity.Player;

import java.lang.reflect.Method;
import java.util.Collections;
import java.util.List;

/**
 * Outlines with a chosen particle type, size and spacing (1.2.0). The default look still goes through LogicLib's
 * LogicParticles.box, exactly like 1.1.x; this is only used when a player or the owner picks something else.
 * (Library Request LR-018 asks LogicLib Plugin for these options; until then they live here.)
 */
final class Outline {

    private Outline() {
    }

    private static Particle find(String... names) {
        for (String n : names) {
            try {
                return Particle.valueOf(n);
            } catch (IllegalArgumentException ignored) {
                // not on this version
            }
        }
        return null;
    }

    private static final Particle DUST = find("DUST", "REDSTONE");

    /** Bukkit particle for a type; null = this version doesn't have it (dust is used). */
    static Particle particle(String type) {
        switch (type) {
            case "end_rod": return find("END_ROD");
            case "flame": return find("FLAME");
            case "soul_fire_flame": return find("SOUL_FIRE_FLAME");
            case "happy_villager": return find("HAPPY_VILLAGER", "VILLAGER_HAPPY");
            case "crit": return find("CRIT");
            case "glow": return find("GLOW");
            case "electric_spark": return find("ELECTRIC_SPARK");
            default: return null;
        }
    }

    /** The type really used on this server ("glow" on 1.16 becomes "dust"). */
    static String available(String type) {
        return "dust".equals(type) || particle(type) == null ? "dust" : type;
    }

    /** Draws the 12 edges of one block; returns how many particles were sent. */
    static int box(Player player, int x, int y, int z, Settings.Look look, boolean far, int budget) {
        boolean lines = "lines".equals(look.style);
        double step = lines ? Settings.LINE_SPACING : look.spacing;
        float size = (float) (lines ? Settings.LINE_SIZE : look.size);
        String type = available(look.particle);
        Particle p = "dust".equals(type) ? DUST : particle(type);
        if (p == null) {
            return 0;
        }
        Object data = null;
        if ("dust".equals(type) && hasDustOptions()) {
            data = new Particle.DustOptions(Color.fromRGB(look.outline & 0xFFFFFF), size);
        }
        int per = Math.max(1, (int) Math.round(1.0 / Math.max(0.01, step)));
        double[][] c = {{x, z}, {x + 1, z}, {x + 1, z + 1}, {x, z + 1}};
        int sent = 0;
        for (int e = 0; e < 4; e++) {
            double[] a = c[e], b = c[(e + 1) % 4];
            for (int i = 0; i <= per && sent < budget; i++) {
                double t = (double) i / per;
                double px = a[0] + (b[0] - a[0]) * t, pz = a[1] + (b[1] - a[1]) * t;
                sent += send(player, p, type, data, look.outline, px, y, pz, far);
                sent += send(player, p, type, data, look.outline, px, y + 1, pz, far);
                sent += send(player, p, type, data, look.outline, a[0], y + t, a[1], far);
            }
        }
        return sent;
    }

    private static int send(Player player, Particle p, String type, Object data, int rgb, double x, double y, double z, boolean far) {
        try {
            if ("dust".equals(type) && data == null) {
                // 1.12: legacy colored redstone (offsets are the color, count 0)
                double r = Math.max(0.001, ((rgb >> 16) & 0xFF) / 255.0), g = ((rgb >> 8) & 0xFF) / 255.0, b = (rgb & 0xFF) / 255.0;
                if (!(far && spawnFar(player, p, x, y, z, 0, r, g, b, 1, null))) {
                    player.spawnParticle(p, x, y, z, 0, r, g, b, 1);
                }
                return 1;
            }
            if (!(far && spawnFar(player, p, x, y, z, 1, 0, 0, 0, 0, data))) {
                if (data != null) {
                    player.spawnParticle(p, x, y, z, 1, 0, 0, 0, 0, data);
                } else {
                    player.spawnParticle(p, x, y, z, 1, 0, 0, 0, 0);
                }
            }
            return 1;
        } catch (Throwable t) {
            return 0;   // never break a search over a particle
        }
    }

    private static Boolean dustOptions;

    private static boolean hasDustOptions() {
        if (dustOptions == null) {
            try {
                Class.forName("org.bukkit.Particle$DustOptions");
                dustOptions = Boolean.TRUE;
            } catch (ClassNotFoundException e) {
                dustOptions = Boolean.FALSE;
            }
        }
        return dustOptions;
    }

    // Paper's long-distance particle method, found by its parameter types (same approach as LogicLib Plugin).
    private static volatile boolean looked;
    private static Method far;

    private static boolean spawnFar(Player player, Particle p, double x, double y, double z, int count,
                                    double ox, double oy, double oz, double extra, Object data) {
        if (!looked) {
            for (Method m : World.class.getMethods()) {
                Class<?>[] t = m.getParameterTypes();
                if (m.getName().equals("spawnParticle") && t.length == 13 && t[0] == Particle.class && t[1] == List.class
                        && t[2] == Player.class && t[12] == boolean.class) {
                    far = m;
                }
            }
            looked = true;
        }
        if (far == null) {
            return false;
        }
        try {
            far.invoke(player.getWorld(), p, Collections.singletonList(player), null, x, y, z, count, ox, oy, oz, extra, data, true);
            return true;
        } catch (Throwable t) {
            return false;
        }
    }
}
