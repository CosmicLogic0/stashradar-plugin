package com.cosmiclogic.stashradar.paper;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.logging.Logger;

/** Each player's own look (1.2.0), kept in plugins/StashRadar/players.yml. A bad entry is skipped, never fatal. */
final class PlayerLooks {

    private final File file;
    private final Logger log;
    private final Map<UUID, Map<String, String>> looks = new LinkedHashMap<UUID, Map<String, String>>();

    PlayerLooks(File file, Logger log) {
        this.file = file;
        this.log = log;
        load();
    }

    Map<String, String> get(UUID player) {
        Map<String, String> m = looks.get(player);
        return m == null ? new LinkedHashMap<String, String>() : new LinkedHashMap<String, String>(m);
    }

    void put(UUID player, Map<String, String> look) {
        if (look.isEmpty()) {
            looks.remove(player);
        } else {
            looks.put(player, new LinkedHashMap<String, String>(look));
        }
        save();
    }

    int size() {
        return looks.size();
    }

    private void load() {
        looks.clear();
        if (!file.exists()) {
            return;
        }
        YamlConfiguration yml = YamlConfiguration.loadConfiguration(file);
        for (String key : yml.getKeys(false)) {
            try {
                ConfigurationSection sec = yml.getConfigurationSection(key);
                if (sec == null) {
                    continue;
                }
                Map<String, String> look = new LinkedHashMap<String, String>();
                for (String k : sec.getKeys(false)) {
                    look.put(k, String.valueOf(sec.get(k)));
                }
                List<String> bad = Settings.cleanLook(look);
                if (!bad.isEmpty()) {
                    log.warning(file.getName() + ": " + key + ": using the default for " + bad);
                }
                if (!look.isEmpty()) {
                    looks.put(UUID.fromString(key), look);
                }
            } catch (IllegalArgumentException e) {
                log.warning(file.getName() + ": skipped " + key + " (not a player id)");
            }
        }
    }

    private void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (Map.Entry<UUID, Map<String, String>> e : looks.entrySet()) {
            for (Map.Entry<String, String> kv : e.getValue().entrySet()) {
                yml.set(e.getKey() + "." + kv.getKey(), kv.getValue());
            }
        }
        try {
            file.getParentFile().mkdirs();
            yml.save(file);
        } catch (Exception e) {
            log.warning("couldn't save " + file.getName() + " (" + e + ")");
        }
    }
}
