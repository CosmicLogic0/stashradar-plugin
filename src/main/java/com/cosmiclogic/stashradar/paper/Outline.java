package com.cosmiclogic.stashradar.paper;

import com.cosmiclogic.logiclib.paper.LogicParticles;
import org.bukkit.Color;
import org.bukkit.entity.Player;

/**
 * Outlines with a chosen particle type, size and spacing (1.2.0). The default look still goes through LogicLib's
 * LogicParticles.box, exactly like 1.1.x; this is only used when a player or the owner picks something else.
 * The particles themselves are LogicLib's too since 1.6.0; the budget over all outlines of a player is kept here.
 */
final class Outline {

    private Outline() {
    }

    /** The type really used on this server ("glow" on 1.16 becomes "dust"). */
    static String available(String type) {
        return LogicParticles.hasType(type) ? type : "dust";
    }

    /** Draws the 12 edges of one block; returns how many particles were sent. */
    static int box(Player player, int x, int y, int z, Settings.Look look, boolean far, int budget) {
        boolean lines = "lines".equals(look.style);
        double step = lines ? Settings.LINE_SPACING : look.spacing;
        double size = lines ? Settings.LINE_SIZE : look.size;
        String type = available(look.particle);
        Color color = Color.fromRGB(look.outline & 0xFFFFFF);
        int per = Math.max(1, (int) Math.round(1.0 / Math.max(0.01, step)));
        double[][] c = {{x, z}, {x + 1, z}, {x + 1, z + 1}, {x, z + 1}};
        int sent = 0;
        for (int e = 0; e < 4; e++) {
            double[] a = c[e], b = c[(e + 1) % 4];
            for (int i = 0; i <= per && sent < budget; i++) {
                double t = (double) i / per;
                double px = a[0] + (b[0] - a[0]) * t, pz = a[1] + (b[1] - a[1]) * t;
                sent += send(player, type, color, size, px, y, pz, far);
                sent += send(player, type, color, size, px, y + 1, pz, far);
                sent += send(player, type, color, size, a[0], y + t, a[1], far);
            }
        }
        return sent;
    }

    private static int send(Player player, String type, Color color, double size, double x, double y, double z, boolean far) {
        return LogicParticles.point(player, type, x, y, z, color, size, far) ? 1 : 0;
    }
}
