package com.cosmiclogic.stashradar.paper;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Asks the server's claim plugin if a player may open a container (1.6.0), so /find doesn't show what's inside other
 * players' claims. Supports GriefPrevention and WorldGuard, found while running: neither is needed.
 * Only the plugins' own "may this player do this" checks are used, which are silent and don't touch the block.
 */
final class Claims {

    private static final Set<String> warned = new HashSet<String>();

    private Claims() {
    }

    /** Names of the supported claim plugins that run on this server. */
    static List<String> active() {
        List<String> names = new ArrayList<String>();
        for (String name : new String[]{"GriefPrevention", "WorldGuard"}) {
            if (running(name) != null) {
                names.add(name);
            }
        }
        return names;
    }

    /** For one search: which containers this player may open. Null when no claim plugin runs (nothing to ask). */
    static ContainerSearch.Access of(final OfflinePlayer who, final Logger log) {
        final Plugin grief = running("GriefPrevention"), guard = running("WorldGuard");
        if (grief == null && guard == null) {
            return null;
        }
        return new ContainerSearch.Access() {
            @Override
            public boolean canOpen(Block block) {
                return (grief == null || ask(grief, who, block, log)) && (guard == null || ask(guard, who, block, log));
            }
        };
    }

    private static Plugin running(String name) {
        Plugin p = Bukkit.getPluginManager().getPlugin(name);
        return p != null && p.isEnabled() ? p : null;
    }

    private static boolean ask(Plugin plugin, OfflinePlayer who, Block block, Logger log) {
        try {
            return "WorldGuard".equals(plugin.getName()) ? worldGuard(plugin, who, block) : griefPrevention(plugin, who, block);
        } catch (Throwable t) {
            // A version that works differently: search like before 1.6.0 and say so once.
            if (warned.add(plugin.getName())) {
                log.log(Level.WARNING, "Can't ask " + plugin.getName() + " " + plugin.getDescription().getVersion()
                        + " who may open a container, so containers in its claims are searched too.", t);
            }
            return true;
        }
    }

    private static boolean worldGuard(Plugin plugin, OfflinePlayer who, Block block) throws Exception {
        // The same check WorldGuard does for a real click: region members, the chest-access flag and its bypass permission.
        Object query = plugin.getClass().getMethod("createProtectionQuery").invoke(plugin);
        return (Boolean) query.getClass().getMethod("testBlockInteract", Object.class, Block.class).invoke(query, who, block);
    }

    private static boolean griefPrevention(Plugin plugin, OfflinePlayer who, Block block) throws Exception {
        Object store = plugin.getClass().getField("dataStore").get(plugin);
        Class<?> claimType = load(plugin, "Claim");
        Object claim = store.getClass().getMethod("getClaimAt", Location.class, boolean.class, claimType)
                .invoke(store, block.getLocation(), false, null);
        if (claim == null) {
            return true;
        }
        Method check;
        Object level;
        boolean online = who instanceof Player;
        try {
            Class<?> levels = load(plugin, "ClaimPermission");
            check = claimType.getMethod("checkPermission", online ? Player.class : UUID.class, levels, Event.class);
            level = containerTrust(levels);
        } catch (ReflectiveOperationException e) {
            // GriefPrevention before 16.18
            return claimType.getMethod("allowContainers", Player.class).invoke(claim, who) == null;
        }
        return check.invoke(claim, online ? who : who.getUniqueId(), level, null) == null;
    }

    private static Class<?> load(Plugin plugin, String name) throws ClassNotFoundException {
        return Class.forName("me.ryanhamshire.GriefPrevention." + name, true, plugin.getClass().getClassLoader());
    }

    /** "Container" in new GriefPrevention versions, "Inventory" before that. */
    private static Object containerTrust(Class<?> levels) throws NoSuchFieldException {
        for (Object o : levels.getEnumConstants()) {
            String n = ((Enum<?>) o).name();
            if (n.equals("Container") || n.equals("Inventory")) {
                return o;
            }
        }
        throw new NoSuchFieldException("container trust");
    }
}
