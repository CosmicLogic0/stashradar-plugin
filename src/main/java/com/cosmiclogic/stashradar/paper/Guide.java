package com.cosmiclogic.stashradar.paper;

import com.cosmiclogic.stashradar.paper.StashRadarRoute.Stop;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitRunnable;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * "/find next" (1.10.0): from one result to the next. Only that container stays lit, the line above the hotbar points the
 * way, and once it's empty it goes on by itself. After any search, containers that were emptied stop glowing.
 */
final class Guide {

    private static final class Walk {
        final WeakReference<World> world;
        final StashRadarRoute route;
        final ContainerSearch.Matcher match;
        /** "/find place" (1.13.0): how many are left to put in. Null after a search. */
        Left left;
        int ticks;

        Walk(World world, StashRadarRoute route, ContainerSearch.Matcher match) {
            this.world = new WeakReference<World>(world);
            this.route = route;
            this.match = match;
        }
    }

    /** How many things still have to be put into a container; -1 if that can't be seen. */
    interface Left {
        int at(Stop stop);
    }

    private final StashRadarPlugin plugin;
    private final Map<UUID, Walk> walks = new HashMap<UUID, Walk>();

    Guide(final StashRadarPlugin plugin) {
        this.plugin = plugin;
        new BukkitRunnable() {
            @Override
            public void run() {
                for (UUID id : new ArrayList<UUID>(walks.keySet())) {
                    Player player = plugin.highlighter().secondsLeft(id) > 0 ? plugin.getServer().getPlayer(id) : null;
                    if (player != null) {
                        tick(player);
                    }
                }
            }
        }.runTaskTimer(plugin, 5L, 5L);
    }

    /** Remembers what a search found, nearest first. */
    void remember(Player player, String what, List<ContainerSearch.Hit> hits, ContainerSearch.Matcher match) {
        long now = System.currentTimeMillis();
        for (Iterator<Walk> it = walks.values().iterator(); it.hasNext(); ) {
            if (now - it.next().route.madeMillis > StashRadarRoute.KEEP_MILLIS) {
                it.remove();
            }
        }
        List<Stop> stops = new ArrayList<Stop>();
        for (ContainerSearch.Hit h : hits) {
            stops.add(new Stop(h.x, h.y, h.z, h.blockType, h.count));
        }
        walks.put(player.getUniqueId(), new Walk(player.getWorld(), new StashRadarRoute(what, stops, now), match));
    }

    /** Remembers where the player's things belong (1.13.0): the stops count what is left to put in. */
    void rememberPlaces(Player player, List<Stop> stops, Left left) {
        remember(player, "", Collections.<ContainerSearch.Hit>emptyList(), null);   // forgets old ones
        StashRadarRoute route = new StashRadarRoute("to put away", stops, System.currentTimeMillis());
        route.putting = true;
        Walk w = new Walk(player.getWorld(), route, null);
        w.left = left;
        walks.put(player.getUniqueId(), w);
    }

    void forget(UUID player) {
        walks.remove(player);
    }

    /** "/find next" */
    void next(Player player) {
        Walk w = walks.get(player.getUniqueId());
        if (w == null || System.currentTimeMillis() - w.route.madeMillis > StashRadarRoute.KEEP_MILLIS) {
            plugin.msg(player, "next-none", "&7Search for something first, then &f/find next &7takes you from one container to the next.");
        } else if (!player.getWorld().equals(w.world.get())) {
            plugin.msg(player, "next-world", "&7Your last search was in another world.");
        } else {
            go(player, w, plugin.highlighter().secondsLeft(player.getUniqueId()) > 0, false);
        }
    }

    /** "/find stop": nothing glows anymore. */
    void stop(Player player) {
        UUID id = player.getUniqueId();
        boolean lit = plugin.highlighter().secondsLeft(id) > 0;
        plugin.highlighter().stop(id);
        forget(id);
        plugin.modLink().stop(player);
        plugin.msg(player, lit ? "stopped" : "stopped-none", lit ? "&7Highlight turned off." : "&7Nothing is lit up right now.");
    }

    /** Lights up the next stop and says where it is, or that there are none left. */
    private void go(Player player, Walk w, boolean lit, boolean wasEmpty) {
        UUID id = player.getUniqueId();
        Settings.Look look = plugin.look(player);
        Location at = player.getLocation().add(0, 1, 0);
        Stop stop;
        while ((stop = w.route.next(at.getX(), at.getY(), at.getZ(), lit)) != null) {
            int now = count(w, stop);
            if (now != 0) {
                stop.count = now > 0 ? now : stop.count;   // -1: that chunk isn't loaded, so nobody can have taken it
                break;
            }
            stop.count = 0;
            lit = true;
        }
        if (stop == null) {
            plugin.highlighter().stop(id);
            plugin.modLink().stop(player);
            boolean empty = w.route.full().isEmpty();
            plugin.accented(player, plugin.accent(look), empty ? w.route.putting ? "next-put-away" : "next-empty" : "next-last",
                    empty ? "&7" + w.route.done() : "&7That was the last one. &f/find next &7starts over.");
            return;
        }
        ContainerSearch.Hit hit = hit(w, stop, stop.distance(at.getX(), at.getY(), at.getZ()));
        look.seconds = seconds(look.seconds, plugin.getConfig().getInt("max-highlight-seconds", 60));
        plugin.light(player, Collections.singletonList(hit), look);
        plugin.modLink().send(player, w.route.what, Collections.singletonList(hit), look.seconds);
        StashRadarPlugin.sound(player, look, true);
        if (look.chatResults || !look.guideBar) {
            plugin.accented(player, plugin.accent(look), "next", "{empty}&aNext: &f{stop}&7, {distance} blocks {direction}{more}",
                    "{empty}", wasEmpty ? "&7" + w.route.finished() : "", "{stop}", w.route.stopText(),
                    "{distance}", String.valueOf(Math.round(hit.distance)), "{direction}", StashRadarPlugin.direction(at, hit), "{more}", w.route.more());
            if (w.route.left() > 0) {
                button(player, "&b[Next]");
            }
        }
        bar(player, w, look);
    }

    /** A single stop stays lit at least 30 seconds, but never longer than the owner allows. */
    static int seconds(int look, int max) {
        return Math.min(Math.max(look, StashRadarRoute.LIT_SECONDS), Math.max(look, max));
    }

    /** "[Take me there]" under the results. */
    static void button(Player player, String text) {
        player.spigot().sendMessage(PlayerFavorites.click(" " + text, "/find next"));
    }

    /** Four times a second while something is lit up for this player. */
    private void tick(Player player) {
        UUID id = player.getUniqueId();
        Walk w = walks.get(id);
        if (w == null || !player.getWorld().equals(w.world.get())) {
            return;
        }
        Location at = player.getLocation().add(0, 1, 0);
        w.route.walk(at.getX(), at.getY(), at.getZ());
        Settings.Look look = plugin.look(player);
        if (++w.ticks % 2 == 0) {
            boolean changed = false;
            for (Stop stop : w.route.near(at.getX(), at.getY(), at.getZ())) {
                int now = count(w, stop);
                if (now < 0 || now == stop.count) {
                    continue;
                }
                stop.count = now;
                changed = true;
                if (now == 0) {
                    plugin.highlighter().remove(id, stop.x, stop.y, stop.z);
                    if (stop == w.route.target()) {
                        if (look.autoNext) {
                            go(player, w, true, true);
                        } else {
                            plugin.highlighter().stop(id);
                            plugin.modLink().stop(player);
                        }
                        return;
                    }
                }
            }
            if (changed && w.route.target() == null) {
                int seconds = plugin.highlighter().secondsLeft(id);
                if (seconds > 0) {
                    List<ContainerSearch.Hit> hits = new ArrayList<ContainerSearch.Hit>();
                    for (Stop s : w.route.full()) {
                        hits.add(hit(w, s, 0));
                    }
                    plugin.modLink().send(player, w.route.what, hits, seconds);
                } else {
                    plugin.modLink().stop(player);
                }
            }
        }
        bar(player, w, look);
    }

    private void bar(Player player, Walk w, Settings.Look look) {
        if (!look.guideBar || w.route.target() == null) {
            return;
        }
        Location at = player.getLocation();
        String line = plugin.accent(look) + w.route.bar(at.getX(), at.getY() + 1, at.getZ(), at.getYaw()).replace("&", "");
        try {
            player.spigot().sendMessage(net.md_5.bungee.api.ChatMessageType.ACTION_BAR,
                    net.md_5.bungee.api.chat.TextComponent.fromLegacyText(com.cosmiclogic.logiclib.paper.LogicText.color(line)));
        } catch (Throwable ignored) {
            // the highlight and the chat line still show the way
        }
    }

    private static ContainerSearch.Hit hit(Walk w, Stop s, double distance) {
        return new ContainerSearch.Hit(w.world.get(), s.x, s.y, s.z, s.where, s.count, distance);
    }

    /** How many are there right now; -1 if that can't be seen. */
    private int count(Walk w, Stop stop) {
        if (w.left != null) {
            return w.left.at(stop);
        }
        World world = w.world.get();
        return world == null ? -1 : ContainerSearch.countAt(world, stop.x, stop.y, stop.z, stop.where, w.match,
                plugin.getConfig().getBoolean("search-inside-shulker-items", true));
    }
}
