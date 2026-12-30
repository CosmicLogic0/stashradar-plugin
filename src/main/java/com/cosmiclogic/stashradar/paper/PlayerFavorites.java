package com.cosmiclogic.stashradar.paper;

import com.cosmiclogic.logiclib.paper.LogicText;
import net.md_5.bungee.api.chat.BaseComponent;
import net.md_5.bungee.api.chat.ClickEvent;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

/**
 * Pinned searches (1.4.0), per player in plugins/StashRadar/favorites.yml. A favorite is what follows "/find ":
 * "diamond", "#logs 24" or "name ore box".
 */
final class PlayerFavorites {

    static final int MAX_LENGTH = 200;

    private final File file;
    private final Logger log;
    private final Map<UUID, List<String>> all = new LinkedHashMap<UUID, List<String>>();

    PlayerFavorites(File file, Logger log) {
        this.file = file;
        this.log = log;
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        for (String key : yml.getKeys(false)) {
            try {
                List<String> list = new ArrayList<String>();
                for (String q : yml.getStringList(key)) {
                    String c = clean(q);
                    if (c != null && !list.contains(c)) {
                        list.add(c);
                    }
                }
                if (!list.isEmpty()) {
                    all.put(UUID.fromString(key), list);
                }
            } catch (IllegalArgumentException e) {
                log.warning(file.getName() + ": skipped " + key + " (not a player id)");
            }
        }
    }

    /** One line, single spaces, not too long; null if there's nothing left. */
    static String clean(String query) {
        String q = query == null ? "" : query.trim().replaceAll("[\\s\\p{Cntrl}\u00a7]+", " ").trim();
        return q.isEmpty() || q.length() > MAX_LENGTH ? null : q;
    }

    /** In the order they were pinned. */
    List<String> get(UUID player) {
        List<String> list = all.get(player);
        return list == null ? new ArrayList<String>() : new ArrayList<String>(list);
    }

    /** False if it's already there, the list is full, or it isn't a search. */
    boolean add(UUID player, String query, int max) {
        String q = clean(query);
        List<String> list = get(player);
        if (q == null || list.contains(q) || list.size() >= max) {
            return false;
        }
        list.add(q);
        all.put(player, list);
        save();
        return true;
    }

    /** Removes by number (1 = first) or by the search itself; returns what was removed, or null. */
    String remove(UUID player, String which) {
        List<String> list = get(player);
        String q = pick(list, which);
        if (q == null) {
            return null;
        }
        list.remove(q);
        if (list.isEmpty()) {
            all.remove(player);
        } else {
            all.put(player, list);
        }
        save();
        return q;
    }

    static String pick(List<String> list, String which) {
        String w = clean(which);
        if (w != null && w.matches("\\d{1,4}")) {
            int n = Integer.parseInt(w);
            return n >= 1 && n <= list.size() ? list.get(n - 1) : null;
        }
        return w != null && list.contains(w) ? w : null;
    }

    private void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (Map.Entry<UUID, List<String>> e : all.entrySet()) {
            yml.set(e.getKey().toString(), e.getValue());
        }
        try {
            file.getParentFile().mkdirs();
            yml.save(file);
        } catch (Exception e) {
            log.warning("couldn't save " + file.getName() + " (" + e + ")");
        }
    }

    // ---------------------------------------------------------------- clickable chat

    /** " ★ diamond  [x]": the name runs the search, the x removes it. */
    static BaseComponent[] line(String query) {
        List<BaseComponent> out = new ArrayList<BaseComponent>();
        button(out, " &e\u2605 &f&n" + query, "/find " + query);
        out.addAll(Arrays.asList(TextComponent.fromLegacyText("  ")));
        button(out, "&8[&cx&8]", "/find favorites remove " + query);
        return out.toArray(new BaseComponent[0]);
    }

    /** " Last search: diamond  [save]". */
    static BaseComponent[] saveLine(String query) {
        List<BaseComponent> out = new ArrayList<BaseComponent>();
        out.addAll(Arrays.asList(TextComponent.fromLegacyText(LogicText.color(" &7Last search: &f" + query + "  "))));
        button(out, "&8[&e\u2606 &fsave&8]", "/find favorites add " + query);
        return out.toArray(new BaseComponent[0]);
    }

    /** Text that runs a command when clicked. */
    static BaseComponent[] click(String text, String command) {
        List<BaseComponent> out = new ArrayList<BaseComponent>();
        button(out, text, command);
        return out.toArray(new BaseComponent[0]);
    }

    private static void button(List<BaseComponent> out, String text, String command) {
        for (BaseComponent c : TextComponent.fromLegacyText(LogicText.color(text))) {
            c.setClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, command));
            out.add(c);
        }
    }
}
