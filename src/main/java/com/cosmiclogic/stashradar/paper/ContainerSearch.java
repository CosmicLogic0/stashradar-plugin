package com.cosmiclogic.stashradar.paper;

import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Chest;
import org.bukkit.block.Lockable;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.inventory.meta.ItemMeta;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The actual search. Runs on the server thread and only looks at chunks that are already loaded,
 * reading the real container contents (nothing comes from the player's client).
 */
public final class ContainerSearch {

    /** One container that has the item. */
    public static final class Hit {
        public final World world;
        public final int x;
        public final int y;
        public final int z;
        public final String blockType;
        public final int count;
        public final double distance;

        Hit(World world, int x, int y, int z, String blockType, int count, double distance) {
            this.world = world;
            this.x = x;
            this.y = y;
            this.z = z;
            this.blockType = blockType;
            this.count = count;
            this.distance = distance;
        }
    }

    /** Which containers the searching player may open (1.6.0, see {@link Claims}). */
    public interface Access {
        boolean canOpen(Block block);
    }

    /** Settings for one search. */
    public static final class Options {
        public final List<String> containers;
        public final boolean insideShulkerItems;
        public final boolean includeLocked;
        public final boolean itemFrames;
        public final boolean dropped;
        /** Null = every container. */
        public final Access access;

        public Options(List<String> containers, boolean insideShulkerItems, boolean includeLocked, boolean itemFrames, boolean dropped) {
            this(containers, insideShulkerItems, includeLocked, itemFrames, dropped, null);
        }

        /** The same settings, but only containers this player may open. */
        Options openableBy(Access access) {
            return new Options(containers, insideShulkerItems, includeLocked, itemFrames, dropped, access);
        }

        private Options(List<String> containers, boolean insideShulkerItems, boolean includeLocked, boolean itemFrames, boolean dropped,
                        Access access) {
            List<String> upper = new ArrayList<String>();
            for (String c : containers) {
                upper.add(c.trim().toUpperCase(Locale.ROOT));
            }
            this.containers = upper;
            this.insideShulkerItems = insideShulkerItems;
            this.includeLocked = includeLocked;
            this.itemFrames = itemFrames;
            this.dropped = dropped;
            this.access = access;
        }
    }

    /** What we look for: one item, a tag ("#logs") or a name ("sword"). */
    public interface Matcher {
        boolean test(ItemStack stack);
    }

    public static Matcher of(final Material item) {
        return new Matcher() {
            @Override
            public boolean test(ItemStack stack) {
                return stack.getType() == item;
            }
        };
    }

    /** Items whose shown name (a custom name too) or id contains the text, ignoring case and colors. */
    public static Matcher named(String text) {
        final String q = text.trim().toLowerCase(Locale.ROOT);
        return new Matcher() {
            @Override
            public boolean test(ItemStack stack) {
                if (q.isEmpty()) {
                    return false;
                }
                if (ItemNames.pretty(stack.getType()).toLowerCase(Locale.ROOT).contains(q)
                        || stack.getType().name().toLowerCase(Locale.ROOT).contains(q.replace(' ', '_'))) {
                    return true;
                }
                try {
                    if (stack.hasItemMeta() && stack.getItemMeta().hasDisplayName()) {
                        return org.bukkit.ChatColor.stripColor(stack.getItemMeta().getDisplayName()).toLowerCase(Locale.ROOT).contains(q);
                    }
                } catch (Throwable ignored) {
                    // odd item data
                }
                return false;
            }
        };
    }

    /** How many matching items are in a player's own inventory-like container (the ender chest). */
    public static int count(Inventory inventory, Matcher match, boolean insideShulkerItems) {
        return inventory == null ? 0 : count(inventory.getContents(), match, insideShulkerItems, 0);
    }

    /** The "container" of items lying on the ground (1.3.0). */
    static final String GROUND = "DROPPED_ITEM";

    /** How many of the results are items on the ground. */
    static int onGround(List<Hit> hits) {
        int n = 0;
        for (Hit hit : hits) {
            n += GROUND.equals(hit.blockType) ? 1 : 0;
        }
        return n;
    }

    /** "2 containers", "1 spot on the ground" or "2 containers and 1 spot on the ground". */
    static String places(List<Hit> hits) {
        int ground = onGround(hits), containers = hits.size() - ground;
        String c = containers + (containers == 1 ? " container" : " containers");
        String g = ground + (ground == 1 ? " spot" : " spots") + " on the ground";
        return ground == 0 ? c : containers == 0 ? g : c + " and " + g;
    }

    private ContainerSearch() {
    }

    /** All containers, item frames and dropped items within {@code range} blocks of {@code center} with matching items, nearest first. */
    public static List<Hit> search(Location center, Matcher item, int range, Options options) {
        List<Hit> hits = new ArrayList<Hit>();
        World world = center.getWorld();
        if (world == null || item == null || range < 1) {
            return hits;
        }
        double cx = center.getX();
        double cy = center.getY();
        double cz = center.getZ();
        double rangeSq = (double) range * range;
        int minChunkX = floor(cx - range) >> 4;
        int maxChunkX = floor(cx + range) >> 4;
        int minChunkZ = floor(cz - range) >> 4;
        int maxChunkZ = floor(cz + range) >> 4;
        for (int chunkX = minChunkX; chunkX <= maxChunkX; chunkX++) {
            for (int chunkZ = minChunkZ; chunkZ <= maxChunkZ; chunkZ++) {
                if (!world.isChunkLoaded(chunkX, chunkZ)) {
                    continue;   // never load chunks just to search them
                }
                Chunk chunk = world.getChunkAt(chunkX, chunkZ);
                BlockState[] states;
                try {
                    states = chunk.getTileEntities();
                } catch (Throwable t) {
                    continue;
                }
                for (BlockState state : states) {
                    double dx = state.getX() + 0.5 - cx;
                    double dy = state.getY() + 0.5 - cy;
                    double dz = state.getZ() + 0.5 - cz;
                    double distSq = dx * dx + dy * dy + dz * dz;
                    if (distSq > rangeSq) {
                        continue;
                    }
                    String type = state.getType().name();
                    if (!isSearched(type, options.containers)) {
                        continue;
                    }
                    if (!options.includeLocked && isLocked(state)) {
                        continue;
                    }
                    Inventory inventory = inventoryOf(state);
                    if (inventory == null) {
                        continue;
                    }
                    int count = count(inventory.getContents(), item, options.insideShulkerItems, 0);
                    // Asked last, so the claim plugin is only bothered about containers that have the item.
                    if (count > 0 && (options.access == null || options.access.canOpen(state.getBlock()))) {
                        hits.add(new Hit(world, state.getX(), state.getY(), state.getZ(), type, count, Math.sqrt(distSq)));
                    }
                }
            }
        }
        if (options.itemFrames) {
            for (Entity entity : world.getNearbyEntities(center, range, range, range)) {
                if (!(entity instanceof ItemFrame) || !entity.isValid()) {
                    continue;
                }
                Location at = entity.getLocation();
                double dx = at.getX() - cx, dy = at.getY() - cy, dz = at.getZ() - cz;
                double distSq = dx * dx + dy * dy + dz * dz;
                ItemStack shown = ((ItemFrame) entity).getItem();
                int count = shown == null ? 0 : count(new ItemStack[]{shown}, item, options.insideShulkerItems, 0);
                if (count > 0 && distSq <= rangeSq) {
                    hits.add(new Hit(world, at.getBlockX(), at.getBlockY(), at.getBlockZ(), "ITEM_FRAME", count, Math.sqrt(distSq)));
                }
            }
        }
        if (options.dropped) {
            // Everything lying in the same block is one result (a broken chest leaves dozens of stacks).
            Map<String, Hit> piles = new LinkedHashMap<String, Hit>();
            for (Entity entity : world.getNearbyEntities(center, range, range, range)) {
                if (!(entity instanceof Item) || !entity.isValid()) {
                    continue;
                }
                Location at = entity.getLocation();
                double dx = at.getX() - cx, dy = at.getY() - cy, dz = at.getZ() - cz;
                ItemStack stack = ((Item) entity).getItemStack();
                int count = stack == null || dx * dx + dy * dy + dz * dz > rangeSq ? 0
                        : count(new ItemStack[]{stack}, item, options.insideShulkerItems, 0);
                if (count > 0) {
                    int x = at.getBlockX(), y = at.getBlockY(), z = at.getBlockZ();
                    double bx = x + 0.5 - cx, by = y + 0.5 - cy, bz = z + 0.5 - cz;
                    Hit before = piles.get(x + " " + y + " " + z);
                    piles.put(x + " " + y + " " + z, new Hit(world, x, y, z, GROUND, count + (before == null ? 0 : before.count),
                            Math.sqrt(bx * bx + by * by + bz * bz)));
                }
            }
            hits.addAll(piles.values());
        }
        Collections.sort(hits, new Comparator<Hit>() {
            @Override
            public int compare(Hit a, Hit b) {
                return Double.compare(a.distance, b.distance);
            }
        });
        return hits;
    }

    /** Everything stored within {@code range} blocks (1.11.0, "/find list"): every item, how many, in how many places, and the free slots. */
    static StashRadarStock stock(Location center, int range, Options options) {
        StashRadarStock stock = new StashRadarStock(range, System.currentTimeMillis());
        World world = center.getWorld();
        if (world == null) {
            return stock;
        }
        double cx = center.getX(), cy = center.getY(), cz = center.getZ();
        double rangeSq = (double) range * range;
        for (int chunkX = floor(cx - range) >> 4; chunkX <= floor(cx + range) >> 4; chunkX++) {
            for (int chunkZ = floor(cz - range) >> 4; chunkZ <= floor(cz + range) >> 4; chunkZ++) {
                if (!world.isChunkLoaded(chunkX, chunkZ)) {
                    continue;
                }
                BlockState[] states;
                try {
                    states = world.getChunkAt(chunkX, chunkZ).getTileEntities();
                } catch (Throwable t) {
                    continue;
                }
                for (BlockState state : states) {
                    double dx = state.getX() + 0.5 - cx, dy = state.getY() + 0.5 - cy, dz = state.getZ() + 0.5 - cz;
                    if (dx * dx + dy * dy + dz * dz > rangeSq || !isSearched(state.getType().name(), options.containers)
                            || !options.includeLocked && isLocked(state)) {
                        continue;
                    }
                    Inventory inventory = inventoryOf(state);
                    // Never a container the player couldn't open, not even its free slots.
                    if (inventory == null || options.access != null && !options.access.canOpen(state.getBlock())) {
                        continue;
                    }
                    ItemStack[] contents = inventory.getContents();
                    int free = 0;
                    for (ItemStack stack : contents) {
                        free += isEmpty(stack) ? 1 : 0;
                        add(stock, stack, "block " + state.getX() + " " + state.getY() + " " + state.getZ(), options.insideShulkerItems);
                    }
                    stock.container(contents.length, free);
                }
            }
        }
        if (options.itemFrames || options.dropped) {
            // Everything lying in the same block is one place, so the piles are put together first.
            Map<String, List<ItemStack>> places = new LinkedHashMap<String, List<ItemStack>>();
            for (Entity entity : world.getNearbyEntities(center, range, range, range)) {
                boolean frame = entity instanceof ItemFrame;
                if (!entity.isValid() || !(frame ? options.itemFrames : entity instanceof Item && options.dropped)) {
                    continue;
                }
                Location at = entity.getLocation();
                double dx = at.getX() - cx, dy = at.getY() - cy, dz = at.getZ() - cz;
                if (dx * dx + dy * dy + dz * dz > rangeSq) {
                    continue;
                }
                String place = frame ? "frame " + entity.getEntityId() : "ground " + at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ();
                if (!places.containsKey(place)) {
                    places.put(place, new ArrayList<ItemStack>());
                }
                places.get(place).add(frame ? ((ItemFrame) entity).getItem() : ((Item) entity).getItemStack());
            }
            for (Map.Entry<String, List<ItemStack>> e : places.entrySet()) {
                for (ItemStack stack : e.getValue()) {
                    add(stock, stack, e.getKey(), options.insideShulkerItems);
                }
            }
        }
        return stock;
    }

    /** Tells things apart for "/find place": potions and the like are one item with many names. */
    static String key(ItemStack stack) {
        return id(stack.getType()) + "|" + Pointed.name(stack);
    }

    static Matcher withKey(final String key) {
        return new Matcher() {
            @Override
            public boolean test(ItemStack stack) {
                return key(stack).equals(key);
            }
        };
    }

    /** The containers within {@code range} blocks with what's in them and their empty slots (1.13.0, "/find place"). */
    static List<StashRadarPlaces.Box> boxes(Location center, int range, Options options) {
        List<StashRadarPlaces.Box> out = new ArrayList<StashRadarPlaces.Box>();
        World world = center.getWorld();
        if (world == null) {
            return out;
        }
        double cx = center.getX(), cy = center.getY(), cz = center.getZ();
        double rangeSq = (double) range * range;
        for (int chunkX = floor(cx - range) >> 4; chunkX <= floor(cx + range) >> 4; chunkX++) {
            for (int chunkZ = floor(cz - range) >> 4; chunkZ <= floor(cz + range) >> 4; chunkZ++) {
                if (!world.isChunkLoaded(chunkX, chunkZ)) {
                    continue;
                }
                BlockState[] states;
                try {
                    states = world.getChunkAt(chunkX, chunkZ).getTileEntities();
                } catch (Throwable t) {
                    continue;
                }
                for (BlockState state : states) {
                    double dx = state.getX() + 0.5 - cx, dy = state.getY() + 0.5 - cy, dz = state.getZ() + 0.5 - cz;
                    double distSq = dx * dx + dy * dy + dz * dz;
                    if (distSq > rangeSq || !isSearched(state.getType().name(), options.containers)
                            || !options.includeLocked && isLocked(state)) {
                        continue;
                    }
                    Inventory inventory = inventoryOf(state);
                    // Never a container the player couldn't open.
                    if (inventory == null || options.access != null && !options.access.canOpen(state.getBlock())) {
                        continue;
                    }
                    StashRadarPlaces.Box box = new StashRadarPlaces.Box(state.getX(), state.getY(), state.getZ(), state.getType().name(), Math.sqrt(distSq));
                    for (ItemStack stack : inventory.getContents()) {
                        if (isEmpty(stack)) {
                            box.free++;
                        } else {
                            box.add(key(stack), Pointed.name(stack), stack.getAmount(), stack.getMaxStackSize());
                        }
                    }
                    out.add(box);
                }
            }
        }
        return out;
    }

    static boolean isEmpty(ItemStack stack) {
        return stack == null || stack.getType() == Material.AIR || stack.getAmount() <= 0;
    }

    private static void add(StashRadarStock stock, ItemStack stack, String place, boolean insideShulkerItems) {
        if (isEmpty(stack)) {
            return;
        }
        stock.add(id(stack.getType()), ItemNames.pretty(stack.getType()), stack.getAmount(), place);
        ItemStack[] inside = insideShulkerItems && stack.getType().name().endsWith("SHULKER_BOX") ? insideShulkerItem(stack) : null;
        if (inside != null) {
            for (ItemStack inner : inside) {
                if (!isEmpty(inner)) {
                    stock.add(id(inner.getType()), ItemNames.pretty(inner.getType()), (long) inner.getAmount() * stack.getAmount(), place);
                }
            }
        }
    }

    static String id(Material material) {
        return "minecraft:" + material.name().toLowerCase(Locale.ROOT);
    }

    /** How many are left at a place found before (1.10.0); 0 = it's gone or empty, -1 = that chunk isn't loaded. */
    static int countAt(World world, int x, int y, int z, String where, Matcher match, boolean insideShulkerItems) {
        if (!world.isChunkLoaded(x >> 4, z >> 4)) {
            return -1;
        }
        boolean ground = GROUND.equals(where);
        if (!ground && !"ITEM_FRAME".equals(where)) {
            Inventory inventory = inventoryOf(world.getBlockAt(x, y, z).getState());
            return count(inventory, match, insideShulkerItems);
        }
        int total = 0;
        for (Entity entity : world.getNearbyEntities(new Location(world, x + 0.5, y + 0.5, z + 0.5), 1.5, 1.5, 1.5)) {
            Location at = entity.getLocation();
            if (!entity.isValid() || at.getBlockX() != x || at.getBlockY() != y || at.getBlockZ() != z
                    || !(ground ? entity instanceof Item : entity instanceof ItemFrame)) {
                continue;
            }
            ItemStack stack = ground ? ((Item) entity).getItemStack() : ((ItemFrame) entity).getItem();
            total += stack == null ? 0 : count(new ItemStack[]{stack}, match, insideShulkerItems, 0);
        }
        return total;
    }

    static boolean isSearched(String blockType, List<String> containers) {
        for (String c : containers) {
            if (c.equals(blockType)) {
                return true;
            }
            if (c.equals("SHULKER_BOX") && blockType.endsWith("SHULKER_BOX")) {
                return true;
            }
            if (c.equals("COPPER_CHEST") && blockType.endsWith("COPPER_CHEST")) {
                return true;   // every oxidation stage and waxed kind (Minecraft 1.21.9+)
            }
        }
        return false;
    }

    private static boolean isLocked(BlockState state) {
        try {
            return state instanceof Lockable && ((Lockable) state).isLocked();
        } catch (Throwable t) {
            return false;
        }
    }

    /** For a double chest: only this half, so the two halves aren't counted twice. */
    private static Inventory inventoryOf(BlockState state) {
        try {
            if (state instanceof Chest) {
                return ((Chest) state).getBlockInventory();
            }
            if (state instanceof InventoryHolder) {
                return ((InventoryHolder) state).getInventory();
            }
        } catch (Throwable ignored) {
            // A block that changed while we looked at it: skip it.
        }
        return null;
    }

    /** How many matching items are in these stacks, including inside shulker box items (one level deep). */
    static int count(ItemStack[] contents, Matcher item, boolean insideShulkerItems, int depth) {
        int total = 0;
        if (contents == null) {
            return 0;
        }
        for (ItemStack stack : contents) {
            if (stack == null || stack.getType() == Material.AIR) {
                continue;
            }
            if (item.test(stack)) {
                total += stack.getAmount();
            }
            if (insideShulkerItems && depth == 0 && stack.getType().name().endsWith("SHULKER_BOX")) {
                total += countInsideShulkerItem(stack, item) * stack.getAmount();
            }
        }
        return total;
    }

    private static int countInsideShulkerItem(ItemStack stack, Matcher item) {
        return count(insideShulkerItem(stack), item, true, 1);
    }

    /** What's inside a shulker box item, or null. */
    private static ItemStack[] insideShulkerItem(ItemStack stack) {
        try {
            if (!stack.hasItemMeta()) {
                return null;
            }
            ItemMeta meta = stack.getItemMeta();
            if (!(meta instanceof BlockStateMeta)) {
                return null;
            }
            BlockStateMeta blockMeta = (BlockStateMeta) meta;
            if (!blockMeta.hasBlockState()) {
                return null;
            }
            BlockState inner = blockMeta.getBlockState();
            if (inner instanceof ShulkerBox) {
                return ((ShulkerBox) inner).getInventory().getContents();
            }
        } catch (Throwable ignored) {
            // Odd item data: just don't look inside.
        }
        return null;
    }

    private static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }
}
