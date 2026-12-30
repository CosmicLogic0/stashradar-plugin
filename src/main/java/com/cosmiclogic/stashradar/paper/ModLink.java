package com.cosmiclogic.stashradar.paper;

import com.cosmiclogic.logiclib.paper.LogicVersion;
import net.md_5.bungee.api.chat.TranslatableComponent;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Players who also have the Stash Radar mod 1.5.0+ (1.5.0): their game sends the player's own look with
 * {@code /stashsync} when joining and after saving its settings, and gets the results as hidden data for its HUD.
 * Players without the mod never get that data.
 */
final class ModLink {

    /** Start of the hidden HUD data; the mod takes such a message out of the chat (same text as the mod's own server). */
    static final String HUD_KEY = "stashradar.hud|";
    /** 1.12.2 games have no command list, so the plugin shows up as a listener on this channel instead. */
    static final String CHANNEL = "stashradar:sync";

    private final Set<UUID> modded = new HashSet<UUID>();

    ModLink(JavaPlugin plugin) {
        if (!LogicVersion.current().isAtLeast(1, 13, 0)) {
            plugin.getServer().getMessenger().registerIncomingPluginChannel(plugin, CHANNEL, new PluginMessageListener() {
                @Override
                public void onPluginMessageReceived(String channel, Player player, byte[] message) {
                    // nothing is sent here, being registered is the whole message
                }
            });
        }
    }

    boolean has(UUID player) {
        return modded.contains(player);
    }

    void forget(UUID player) {
        modded.remove(player);
    }

    /**
     * Handles /stashsync: "-" = has the mod, no own look (keep what the player chose on this server), "reset" = back to
     * the server's look, else "key=value;key=value". Bad values are dropped.
     */
    void sync(UUID player, String data, PlayerLooks looks, boolean allowed) {
        modded.add(player);
        String d = data.trim();
        if (!allowed || d.isEmpty() || d.equals("-")) {
            return;
        }
        Map<String, String> look = d.equals("reset") ? new LinkedHashMap<String, String>() : decode(d);
        Settings.cleanLook(look);
        if (!look.equals(looks.get(player))) {
            looks.put(player, look);
        }
    }

    static Map<String, String> decode(String text) {
        Map<String, String> look = new LinkedHashMap<String, String>();
        for (String part : text.split(";")) {
            int eq = part.indexOf('=');
            if (eq > 0) {
                look.put(part.substring(0, eq).trim(), part.substring(eq + 1).trim());
            }
        }
        return look;
    }

    /** "stashradar.hud|v1|Diamond|13|12|x,y,z,n;...": at most the 16 nearest results. */
    static String hud(String what, List<ContainerSearch.Hit> hits, int seconds) {
        int total = 0;
        StringBuilder spots = new StringBuilder();
        for (int i = 0; i < hits.size(); i++) {
            ContainerSearch.Hit h = hits.get(i);
            total += h.count;
            if (i < 16) {
                spots.append(i > 0 ? ";" : "").append(h.x).append(',').append(h.y).append(',').append(h.z).append(',').append(h.count);
            }
        }
        return HUD_KEY + "v1|" + what.replace('|', '/') + "|" + total + "|" + seconds + "|" + spots;
    }

    /** Nothing is lit up anymore: the HUD goes away (mod 1.10.0; older ones ignore it). */
    void stop(Player player) {
        if (has(player.getUniqueId())) {
            try {
                player.spigot().sendMessage(new TranslatableComponent(HUD_KEY + "stop"));
            } catch (Throwable ignored) {
                // the HUD ends by itself a little later
            }
        }
    }

    /** For the mod's Storage screen, which asked for it (1.11.0). */
    void stock(Player player, List<String> pieces) {
        for (String piece : pieces) {
            try {
                player.spigot().sendMessage(new TranslatableComponent(HUD_KEY + piece));
            } catch (Throwable ignored) {
                return;   // the screen says that no answer came
            }
        }
    }

    void send(Player player, String what, List<ContainerSearch.Hit> hits, int seconds) {
        send(player, what, hits, seconds, "");
    }

    /** {@code list} is one part per entry of a list search (StashRadarLists.hud); older mods ignore it. */
    void send(Player player, String what, List<ContainerSearch.Hit> hits, int seconds, String list) {
        if (!has(player.getUniqueId())) {
            return;
        }
        try {
            player.spigot().sendMessage(new TranslatableComponent(hud(what, hits, seconds) + (list.isEmpty() ? "" : "|" + list)));
        } catch (Throwable ignored) {
            // the chat answer still works
        }
    }
}
