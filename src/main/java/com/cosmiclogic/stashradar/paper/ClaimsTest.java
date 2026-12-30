package com.cosmiclogic.stashradar.paper;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.OfflinePlayer;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.plugin.Plugin;

import java.lang.reflect.Method;
import java.util.List;
import java.util.UUID;

/**
 * Self-test for {@link Claims}: makes a real claim or region around the test chests with the installed claim plugin,
 * then searches as its owner and as a stranger. Without a claim plugin only the "nothing changes" part runs.
 */
final class ClaimsTest {

    private ClaimsTest() {
    }

    /** {@code found} = how many diamond containers a search from {@code from} finds without claims. Returns the number of checks. */
    static int run(StashRadarPlugin plugin, Location from, Block chest, ContainerSearch.Options all, int found, List<String> problems) {
        OfflinePlayer owner = Bukkit.getOfflinePlayer(UUID.nameUUIDFromBytes("stashradar-test-owner".getBytes()));
        OfflinePlayer stranger = Bukkit.getOfflinePlayer(UUID.nameUUIDFromBytes("stashradar-test-stranger".getBytes()));
        List<String> active = Claims.active();
        int checks = 1;
        if (active.isEmpty()) {
            if (Claims.of(owner, plugin.getLogger()) != null) {
                problems.add("no claim plugin, but containers are checked anyway");
            }
            return checks;
        }
        int before = search(plugin, from, all, stranger);
        if (before != found) {
            problems.add(active + ": outside of claims a stranger should find " + found + " containers, got " + before);
        }
        for (String name : active) {
            Runnable undo = null;
            try {
                Plugin claims = Bukkit.getPluginManager().getPlugin(name);
                undo = name.equals("WorldGuard") ? region(claims, chest, owner.getUniqueId()) : claim(claims, chest, owner.getUniqueId());
                int o = search(plugin, from, all, owner), s = search(plugin, from, all, stranger);
                checks += 2;
                if (o != found) {
                    problems.add(name + ": the owner should find all " + found + " containers, got " + o);
                }
                if (s != found - 1) {
                    problems.add(name + ": a stranger should find " + (found - 1) + " containers (not the claimed chest), got " + s);
                }
            } catch (Throwable t) {
                Throwable c = t.getCause() == null ? t : t.getCause();
                problems.add(name + " claim test: " + c + " at " + (c.getStackTrace().length > 0 ? c.getStackTrace()[0] : "?"));
            } finally {
                if (undo != null) {
                    undo.run();
                }
            }
            checks++;
            int after = search(plugin, from, all, stranger);
            if (after != found) {
                problems.add(name + ": after removing the claim a stranger should find " + found + " again, got " + after);
            }
        }
        plugin.getLogger().info("Claims checked with " + active);
        return checks;
    }

    private static int search(StashRadarPlugin plugin, Location from, ContainerSearch.Options all, OfflinePlayer who) {
        return ContainerSearch.search(from, ContainerSearch.of(Material.DIAMOND), 8, all.openableBy(Claims.of(who, plugin.getLogger()))).size();
    }

    /** A GriefPrevention claim of just the chest's block. */
    private static Runnable claim(Plugin gp, Block b, UUID owner) throws Exception {
        final Object store = gp.getClass().getField("dataStore").get(gp);
        final Class<?> type = Class.forName("me.ryanhamshire.GriefPrevention.Claim", true, gp.getClass().getClassLoader());
        Method create = store.getClass().getMethod("createClaim", World.class, int.class, int.class, int.class, int.class,
                int.class, int.class, UUID.class, type, Long.class, org.bukkit.entity.Player.class);
        Object result = create.invoke(store, b.getWorld(), b.getX(), b.getX(), b.getY(), b.getY(), b.getZ(), b.getZ(), owner, null, null, null);
        if (!result.getClass().getField("succeeded").getBoolean(result)) {
            throw new IllegalStateException("GriefPrevention didn't make the claim");
        }
        final Object claim = result.getClass().getField("claim").get(result);
        return new Runnable() {
            @Override
            public void run() {
                try {
                    store.getClass().getMethod("deleteClaim", type).invoke(store, claim);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
        };
    }

    /** A WorldGuard 7 region of just the chest's block. */
    private static Runnable region(Plugin wg, Block b, UUID owner) throws Exception {
        ClassLoader in = wg.getClass().getClassLoader();
        Class<?> vector = Class.forName("com.sk89q.worldedit.math.BlockVector3", true, in);
        Class<?> regionType = Class.forName("com.sk89q.worldguard.protection.regions.ProtectedRegion", true, in);
        Object at = vector.getMethod("at", int.class, int.class, int.class).invoke(null, b.getX(), b.getY(), b.getZ());
        Object region = Class.forName("com.sk89q.worldguard.protection.regions.ProtectedCuboidRegion", true, in)
                .getConstructor(String.class, vector, vector).newInstance("stashradar_test", at, at);
        Object owners = regionType.getMethod("getOwners").invoke(region);
        owners.getClass().getMethod("addPlayer", UUID.class).invoke(owners, owner);
        Object world = Class.forName("com.sk89q.worldedit.bukkit.BukkitAdapter", true, in).getMethod("adapt", World.class).invoke(null, b.getWorld());
        Class<?> guardType = Class.forName("com.sk89q.worldguard.WorldGuard", true, in);
        Object platform = guardType.getMethod("getPlatform").invoke(guardType.getMethod("getInstance").invoke(null));
        Class<?> platformType = Class.forName("com.sk89q.worldguard.internal.platform.WorldGuardPlatform", true, in);
        Object container = platformType.getMethod("getRegionContainer").invoke(platform);
        final Object manager = Class.forName("com.sk89q.worldguard.protection.regions.RegionContainer", true, in)
                .getMethod("get", Class.forName("com.sk89q.worldedit.world.World", true, in)).invoke(container, world);
        // WorldGuard remembers answers for two ticks; this test asks before and after in the same tick.
        java.lang.reflect.Field field = Class.forName("com.sk89q.worldguard.protection.regions.RegionContainer", true, in).getDeclaredField("cache");
        field.setAccessible(true);
        final Object cache = field.get(container);
        manager.getClass().getMethod("addRegion", regionType).invoke(manager, region);
        cache.getClass().getMethod("invalidateAll").invoke(cache);
        return new Runnable() {
            @Override
            public void run() {
                try {
                    manager.getClass().getMethod("removeRegion", String.class).invoke(manager, "stashradar_test");
                    cache.getClass().getMethod("invalidateAll").invoke(cache);
                } catch (Exception e) {
                    throw new IllegalStateException(e);
                }
            }
        };
    }
}
