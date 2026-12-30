package com.cosmiclogic.stashradar.paper;

import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.Lockable;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.ItemFrame;
import com.cosmiclogic.logiclib.paper.LogicVersion;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.BlockStateMeta;
import org.bukkit.permissions.Permission;
import org.bukkit.permissions.PermissionDefault;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Console-only "/stashradar selftest", used by CI on every Minecraft version: builds a few real
 * containers next to spawn, runs the real search, checks the answers and removes everything again.
 */
final class SelfTest {

    private SelfTest() {
    }

    static void run(JavaPlugin plugin, ContainerSearch.Options options) {
        List<String> problems = new ArrayList<String>();
        List<Block> placed = new ArrayList<Block>();
        int checks = 0;
        try {
            World world = Bukkit.getWorlds().get(0);
            Location spawn = world.getSpawnLocation();
            // Middle of the spawn chunk: every test block (x-2..x+2, z-6..z+2) stays inside this one chunk,
            // which is already loaded, so nothing has to be loaded or generated (1.20.1 froze on that).
            int x = (spawn.getBlockX() >> 4) * 16 + 8;
            int z = (spawn.getBlockZ() >> 4) * 16 + 8;
            int y = Math.min(world.getMaxHeight() - 10, 200);
            // Only chunks right next to spawn: they already exist, so nothing has to be generated.
            for (int cx : new int[]{x >> 4, (x + 20) >> 4}) {
                if (!world.isChunkLoaded(cx, z >> 4)) {
                    world.getChunkAt(cx, z >> 4).load(false);
                }
            }

            // A chest with 7 diamonds and a purple shulker box item holding 3 emeralds.
            Block chest = place(world, x, y, z, Material.CHEST, placed);
            Inventory chestInv = inventory(chest);
            chestInv.addItem(new ItemStack(Material.DIAMOND, 7));
            chestInv.addItem(shulkerWith(Material.EMERALD, 3));

            // A barrel (1.14+) with 2 diamonds.
            Material barrelType = Material.getMaterial("BARREL");
            int expectedDiamondContainers = 1;
            int expectedDiamonds = 7;
            if (barrelType != null) {
                Block barrel = place(world, x + 2, y, z, barrelType, placed);
                inventory(barrel).addItem(new ItemStack(Material.DIAMOND, 2));
                expectedDiamondContainers++;
                expectedDiamonds += 2;
            }

            // A placed shulker box with 4 diamonds.
            Block box = place(world, x - 2, y, z, Material.getMaterial("PURPLE_SHULKER_BOX"), placed);
            inventory(box).addItem(new ItemStack(Material.DIAMOND, 4));
            expectedDiamondContainers++;
            expectedDiamonds += 4;

            // A chest far outside the search range: must NOT be found.
            Block far = place(world, x + 20, y, z, Material.CHEST, placed);
            inventory(far).addItem(new ItemStack(Material.DIAMOND, 64));

            Location from = new Location(world, x + 0.5, y + 0.5, z - 3.5);

            List<ContainerSearch.Hit> diamonds = ContainerSearch.search(from, ContainerSearch.of(Material.DIAMOND), 8, options);
            checks++;
            expect(problems, "diamond containers", expectedDiamondContainers, diamonds.size());
            checks++;
            expect(problems, "diamond count", expectedDiamonds, total(diamonds));

            List<ContainerSearch.Hit> emeralds = ContainerSearch.search(from, ContainerSearch.of(Material.EMERALD), 8, options);
            checks++;
            expect(problems, "emeralds inside a shulker box item", 3, total(emeralds));

            ContainerSearch.Options noNested = new ContainerSearch.Options(options.containers, false, options.includeLocked, true, false);
            checks++;
            expect(problems, "emeralds with nested search off", 0,
                    ContainerSearch.search(from, ContainerSearch.of(Material.EMERALD), 8, noNested).size());

            checks++;
            expect(problems, "gold (not stored anywhere)", 0,
                    ContainerSearch.search(from, ContainerSearch.of(Material.GOLD_INGOT), 8, options).size());

            ContainerSearch.Options chestsOnly = new ContainerSearch.Options(Arrays.asList("CHEST"), true, options.includeLocked, true, false);
            checks++;
            expect(problems, "diamond containers when only chests are searched", 1,
                    ContainerSearch.search(from, ContainerSearch.of(Material.DIAMOND), 8, chestsOnly).size());

            checks++;
            expect(problems, "far chest found with a bigger range", expectedDiamondContainers + 1,
                    ContainerSearch.search(from, ContainerSearch.of(Material.DIAMOND), 24, options).size());

            checks++;
            expectTrue(problems, "item name 'minecraft:diamond'", ItemNames.find("minecraft:diamond") == Material.DIAMOND);
            checks++;
            expectTrue(problems, "item name 'Diamond Block'", ItemNames.find("Diamond Block") == Material.DIAMOND_BLOCK);
            checks++;
            expectTrue(problems, "suggestions for 'diam'", ItemNames.suggest("diam", 10).contains("diamond"));
            checks++;
            expectTrue(problems, "direction text (south)",
                    "south".equals(StashRadarPlugin.direction(from, diamonds.get(0))));

            // 1.6.0: containers in other players' claims, with a real claim when a claim plugin is installed.
            if (plugin instanceof StashRadarPlugin) {
                checks += ClaimsTest.run((StashRadarPlugin) plugin, from, chest, options, expectedDiamondContainers, problems);
            }
            final Block closed = chest;
            checks++;
            expect(problems, "a container the player may not open is skipped", expectedDiamondContainers - 1,
                    ContainerSearch.search(from, ContainerSearch.of(Material.DIAMOND), 8, options.openableBy(new ContainerSearch.Access() {
                        @Override
                        public boolean canOpen(Block block) {
                            return !block.equals(closed);
                        }
                    })).size());

            // Locked containers are skipped unless the player has stashradar.bypass.locked.
            Block locked = place(world, x, y, z - 6, Material.CHEST, placed);
            inventory(locked).addItem(new ItemStack(Material.DIAMOND, 1));
            if (lock(locked)) {
                ContainerSearch.Options noLocked = new ContainerSearch.Options(options.containers, true, false, true, false);
                checks++;
                expect(problems, "locked chest skipped without bypass", expectedDiamondContainers,
                        ContainerSearch.search(from, ContainerSearch.of(Material.DIAMOND), 8, noLocked).size());
                checks++;
                expect(problems, "locked chest found with bypass", expectedDiamondContainers + 1,
                        ContainerSearch.search(from, ContainerSearch.of(Material.DIAMOND), 8, options).size());
            }

            // 1.1.0: names, tags, item frames, ender chest, copper chests, other worlds, glow, help.
            ItemStack oreBox = shulkerWith(Material.IRON_INGOT, 5);
            org.bukkit.inventory.meta.ItemMeta boxMeta = oreBox.getItemMeta();
            boxMeta.setDisplayName("Ore Box");
            oreBox.setItemMeta(boxMeta);
            chestInv.addItem(oreBox);
            checks++;
            expect(problems, "name search finds the renamed \"Ore Box\"", 1, total(ContainerSearch.search(from, ContainerSearch.named("ore box"), 8, options)));
            checks++;
            expect(problems, "name search \"iron\" finds the iron inside it", 5, total(ContainerSearch.search(from, ContainerSearch.named("iron"), 8, options)));

            if (Tags.supported()) {
                chestInv.addItem(new ItemStack(Material.getMaterial("OAK_LOG"), 6));
                ContainerSearch.Matcher logs = Tags.matcher("#logs");
                checks++;
                expectTrue(problems, "tag #logs exists", logs != null);
                if (logs != null) {
                    checks++;
                    expect(problems, "/find #logs finds 6 oak logs", 6, total(ContainerSearch.search(from, logs, 8, options)));
                }
                checks++;
                expectTrue(problems, "unknown tag is refused", Tags.matcher("#no_such_tag_here") == null);
                checks++;
                expectTrue(problems, "tag label", Tags.label("#minecraft:logs").equals("#logs"));
                checks++;
                expectTrue(problems, "tag suggestions for #lo", Tags.suggest("#lo", 20).contains("#logs"));
            } else {
                checks++;
                expectTrue(problems, "tags only missing before 1.13", LogicVersion.current().isBelow(1, 13, 0));
            }

            Block wall = place(world, x - 2, y + 2, z + 1, Material.STONE, placed);
            ItemFrame frame = null;
            try {
                // Since 1.17 a chunk's entities load a moment after its blocks; getEntities() waits for them, so the new
                // frame is really in the world when the search looks for it (this check failed now and then on 1.18.2).
                wall.getChunk().getEntities();
                frame = world.spawn(new Location(world, x - 2, y + 2, z), ItemFrame.class);
                frame.setItem(new ItemStack(Material.COMPASS));
                Material shown = frame.getItem().getType();
                List<ContainerSearch.Hit> clocks = ContainerSearch.search(from, ContainerSearch.of(shown), 8, options);
                checks++;
                expectTrue(problems, "item in an item frame", clocks.size() == 1 && clocks.get(0).blockType.equals("ITEM_FRAME"));
                checks++;
                expect(problems, "item frames off", 0, ContainerSearch.search(from, ContainerSearch.of(shown), 8,
                        new ContainerSearch.Options(options.containers, true, true, false, false)).size());
            } catch (Throwable t) {
                problems.add("item frame test: " + t);
            } finally {
                if (frame != null) {
                    frame.remove();
                }
            }

            // 1.7.0: a whole list in one search. The chest holds the diamonds and the "Ore Box" with iron inside.
            checks += 24;
            problems.addAll(StashRadarLists.selfTest());
            StashRadarLists.Parsed parsed = StashRadarPlugin.parseList("diamond, 64 iron ingot, golden carrot, ore box 8");
            checks++;
            expectTrue(problems, "list: 4 entries with range 8", parsed.wants.size() == 4 && parsed.range == 8 && parsed.wants.get(1).amount == 64);
            List<StashRadarPlugin.ListEntry> entries = new ArrayList<StashRadarPlugin.ListEntry>();
            for (StashRadarLists.Want want : parsed.wants) {
                entries.add(StashRadarPlugin.listEntry(want));
            }
            checks++;
            expectTrue(problems, "list: names", "Iron Ingot Golden Carrot \"ore box\"".equals(entries.get(1).name + " " + entries.get(2).name + " " + entries.get(3).name));
            StashRadarLists.Results found = StashRadarPlugin.searchList(from, entries, 8, options);
            int allDiamonds = total(ContainerSearch.search(from, ContainerSearch.of(Material.DIAMOND), 8, options));
            checks++;
            expectTrue(problems, "list: all diamonds, 5 iron, no carrots, 1 ore box", found.stored(0) == allDiamonds && found.stored(1) == 5
                    && found.stored(2) == 0 && found.stored(3) == 1);
            checks++;
            expectTrue(problems, "list: the chest has 3 of them and comes first", found.best().get(0).kinds() == 3 && found.best().get(0).where.equals("CHEST"));
            checks++;
            expectTrue(problems, "list: an unknown tag is refused", StashRadarPlugin.listEntry(new StashRadarLists.Want("#no_such_tag_here", 0)) == null);
            if (plugin instanceof StashRadarPlugin) {
                checks++;
                List<String> tab = ((StashRadarPlugin) plugin).onTabComplete(Bukkit.getConsoleSender(), plugin.getServer().getPluginCommand("find"), "find",
                        new String[]{"all", "diamond,", "64", "iron_ing"});
                expectTrue(problems, "list: tab completion after an amount", tab.contains("iron_ingot"));
            }

            // 1.12.0: by enchantment and by wear
            problems.addAll(StashRadarGear.selfTest());
            checks += 24;
            ItemStack sword = new ItemStack(Material.DIAMOND_SWORD);
            sword.addUnsafeEnchantment(enchantment("sharpness"), 4);
            sword = worn(sword);
            ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
            org.bukkit.inventory.meta.EnchantmentStorageMeta stored = (org.bukkit.inventory.meta.EnchantmentStorageMeta) book.getItemMeta();
            stored.addStoredEnchant(enchantment("mending"), 1, true);
            book.setItemMeta(stored);
            chestInv.setItem(20, sword);
            chestInv.setItem(21, book);
            for (String[] c : new String[][]{{"enchanted", "2"}, {"enchanted sharpness", "1"}, {"enchanted sharpness 4", "1"}, {"enchanted sharpness 5", "0"},
                    {"enchanted mending", "1"}, {"enchanted thorns", "0"}, {"damaged", "1"}, {"damaged 5%", "0"}}) {
                expect(problems, c[0], Integer.parseInt(c[1]), total(ContainerSearch.search(from, Gear.of(StashRadarGear.parse(c[0])), 8, options)));
            }
            StashRadarGear sharp = StashRadarGear.parse("enchanted sharpness");
            List<ContainerSearch.Hit> swords = ContainerSearch.search(from, Gear.of(sharp), 8, options);
            String detail = swords.isEmpty() ? "" : Gear.detail(sharp, swords.get(0), true);
            expectTrue(problems, "what's on the sword: " + detail, detail.equals("Diamond Sword: Sharpness IV"));
            expectTrue(problems, "\"enchanted book\" is the item", Gear.parse("enchanted book") == null && Gear.parse("enchanted mending") != null);
            expectTrue(problems, "enchantments of this version", Gear.known().contains("mending"));
            List<StashRadarPlugin.ListEntry> gearList = new ArrayList<StashRadarPlugin.ListEntry>();
            for (StashRadarLists.Want want : StashRadarPlugin.parseList("enchanted mending, 2 damaged, enchanted book 8").wants) {
                gearList.add(StashRadarPlugin.listEntry(want));
            }
            StashRadarLists.Results gearFound = StashRadarPlugin.searchList(from, gearList, 8, options);
            expect(problems, "list: gear and an item", 111, gearList.size() == 3 ? gearFound.stored(0) * 100 + gearFound.stored(1) * 10 + gearFound.stored(2) : 0);
            chestInv.setItem(20, null);
            chestInv.setItem(21, null);

            // 1.11.0: everything stored nearby
            problems.addAll(StashRadarStock.selfTest());
            checks += 30;
            StashRadarStock stock = ContainerSearch.stock(from, 8, options);
            List<ContainerSearch.Hit> gemPlaces = ContainerSearch.search(from, ContainerSearch.of(Material.DIAMOND), 8, options);
            int gemCount = 0;
            for (ContainerSearch.Hit h : gemPlaces) {
                gemCount += h.count;
            }
            expect(problems, "as many diamonds stored as a search finds", gemCount, stock.get("minecraft:diamond") == null ? 0 : (int) stock.get("minecraft:diamond").count);
            expect(problems, "in as many places", gemPlaces.size(), stock.get("minecraft:diamond") == null ? 0 : stock.get("minecraft:diamond").places);
            expectTrue(problems, "free slots counted (" + stock.room() + ")", stock.containers > 0 && stock.slots == stock.containers * 27 && stock.free < stock.slots);
            expect(problems, "nothing from containers the player may not open", 0, ContainerSearch.stock(from, 8, options.openableBy(new ContainerSearch.Access() {
                @Override
                public boolean canOpen(org.bukkit.block.Block block) {
                    return false;
                }
            })).containers);
            List<net.md_5.bungee.api.chat.BaseComponent> stockLines = StockList.lines(plugin.getConfig(), stock, StashRadarStock.ask("diamond"));
            expectTrue(problems, "the chat answer: " + stockLines.get(1).toPlainText(), stockLines.size() == 4
                    && stockLines.get(1).toPlainText().startsWith(" " + gemCount + " Diamond in ") && stockLines.get(1).getClickEvent() != null
                    && stockLines.get(1).getClickEvent().getValue().equals("/find diamond 8"));
            expect(problems, "nothing with that name", 2, StockList.lines(plugin.getConfig(), stock, StashRadarStock.ask("zzz")).size());

            // 1.13.0: where does this go?
            problems.addAll(StashRadarPlaces.selfTest());
            checks += 20;
            ItemStack[] bag = new ItemStack[41];
            bag[0] = new ItemStack(Material.DIRT, 5);   // the hotbar stays
            bag[9] = new ItemStack(Material.DIAMOND, 60);
            bag[20] = new ItemStack(Material.BONE, 1);
            bag[35] = new ItemStack(Material.DIAMOND, 4);
            bag[36] = new ItemStack(Material.DIAMOND_BOOTS);   // and so does what they wear
            List<StashRadarPlaces.Thing> toPut = StashRadarPlugin.carriedThings(bag, StashRadarPlugin.FIRST, StashRadarPlugin.LAST);
            expect(problems, "2 kinds in the inventory: " + toPut, 2, toPut.size());
            StashRadarPlaces places = StashRadarPlaces.plan(toPut, ContainerSearch.boxes(from, 8, options));
            List<String> put = StashRadarPlugin.placeLines(places, from, 8);
            expectTrue(problems, "where they go: " + put, put.size() == 4 && put.get(0).equals("Your things go in 1 container:")
                    && put.get(1).startsWith(" 64 Diamond in Chest at " + x + ", " + y + ", " + z + " (")
                    && put.get(2).equals(" Nothing like these is stored here: Bone.") && put.get(3).startsWith(" Most room: "));
            StashRadarRoute.Stop home = new StashRadarRoute.Stop(x, y, z, "CHEST", 64);
            expect(problems, "all of them left to put in", 64, StashRadarPlugin.left(world, bag, home, places.drops.get(0)));
            chestInv.addItem(new ItemStack(Material.DIAMOND, 10));
            expect(problems, "10 put in", 54, StashRadarPlugin.left(world, bag, home, places.drops.get(0)));
            chestInv.removeItem(new ItemStack(Material.DIAMOND, 10));
            expect(problems, "nothing left when they carry none", 0, StashRadarPlugin.left(world, new ItemStack[41], home, places.drops.get(0)));
            expect(problems, "the typed item is the player's own one", 60, StashRadarPlugin.carriedItem(bag, "Diamond").getAmount());
            expectTrue(problems, "an item they don't have", StashRadarPlugin.carriedItem(bag, "golden carrot").getType() == Material.GOLDEN_CARROT
                    && StashRadarPlugin.carriedItem(bag, "no such thing") == null);
            expect(problems, "no container the player may not open", 0, ContainerSearch.boxes(from, 8, options.openableBy(new ContainerSearch.Access() {
                @Override
                public boolean canOpen(org.bukkit.block.Block block) {
                    return false;
                }
            })).size());

            // 1.10.0: from one result to the next, counting a place again
            problems.addAll(StashRadarRoute.selfTest());
            checks += 30;
            ContainerSearch.Matcher gems = ContainerSearch.of(Material.DIAMOND);
            expect(problems, "diamonds still in the chest", 7, ContainerSearch.countAt(world, x, y, z, "CHEST", gems, true));
            expect(problems, "no diamonds where no chest is", 0, ContainerSearch.countAt(world, x, y + 1, z, "CHEST", gems, true));
            expect(problems, "a chunk that isn't loaded", -1, ContainerSearch.countAt(world, 20000000, y, z, "CHEST", gems, true));
            org.bukkit.entity.Item pile = world.dropItem(new Location(world, x + 0.3, y + 0.2, z - 2.5), new ItemStack(Material.GOLD_NUGGET, 5));
            expect(problems, "the pile on the ground", 5, ContainerSearch.countAt(world, x, y, z - 3, ContainerSearch.GROUND, ContainerSearch.of(Material.GOLD_NUGGET), true));
            pile.remove();
            expect(problems, "picked up", 0, ContainerSearch.countAt(world, x, y, z - 3, ContainerSearch.GROUND, ContainerSearch.of(Material.GOLD_NUGGET), true));
            expectTrue(problems, "lit at least 30 seconds, within the owner's limit", Guide.seconds(12, 60) == 30 && Guide.seconds(45, 60) == 45
                    && Guide.seconds(12, 20) == 20 && Guide.seconds(12, 5) == 12);

            // 1.8.0: more of what you hold or look at, and the hotbar.
            Inventory potions = Bukkit.createInventory(null, 27);
            ItemStack healing = potion("minecraft:healing", "INSTANT_HEAL");
            ItemStack swift = potion("minecraft:swiftness", "SPEED");
            if (healing != null && swift != null) {
                potions.setItem(0, healing);
                potions.setItem(1, swift);
                checks++;
                expect(problems, "a healing potion finds healing potions only", 1, ContainerSearch.count(potions, Pointed.like(healing), true));
                checks++;
                expectTrue(problems, "name of a potion: " + Pointed.name(healing), Pointed.name(healing).startsWith("Potion ("));
            }
            ItemStack shiny = new ItemStack(Material.DIAMOND);
            org.bukkit.inventory.meta.ItemMeta shinyMeta = shiny.getItemMeta();
            shinyMeta.setDisplayName("Shiny");
            shiny.setItemMeta(shinyMeta);
            checks++;
            expect(problems, "a renamed diamond in the hand finds every diamond", allDiamonds, total(ContainerSearch.search(from, Pointed.like(shiny), 8, options)));
            ItemStack[] carried = new ItemStack[41];
            carried[0] = new ItemStack(Material.TORCH, 10);
            carried[1] = new ItemStack(Material.DIAMOND_SWORD);
            carried[20] = new ItemStack(Material.DIRT, 3);
            checks++;
            expectTrue(problems, "refill: torches only", "all 64 torch,".equals(Pointed.refill(carried)));
            carried[21] = new ItemStack(Material.TORCH, 64);
            checks++;
            expectTrue(problems, "refill: enough in the inventory", Pointed.refill(carried) == null);
            Location stand = new Location(world, x + 0.5, y - 1.2, z - 2.5, 0f, 0f);
            org.bukkit.entity.ArmorStand viewer = world.spawn(stand, org.bukkit.entity.ArmorStand.class);
            try {
                viewer.setGravity(false);
                ItemStack seen = Pointed.looked(viewer);
                checks++;
                expectTrue(problems, "looking at the chest (" + seen + ")", seen != null && seen.getType() == Material.CHEST);
                org.bukkit.entity.Item floating = world.dropItem(new Location(world, x + 0.5, viewer.getEyeLocation().getY() - 0.1, z - 1.2), new ItemStack(Material.EMERALD));
                floating.setGravity(false);
                floating.setVelocity(new org.bukkit.util.Vector(0, 0, 0));
                seen = Pointed.looked(viewer);
                floating.remove();
                checks++;
                expectTrue(problems, "looking at an item in front of the chest (" + seen + ")", seen != null && seen.getType() == Material.EMERALD);
            } finally {
                viewer.remove();
            }

            Inventory enderLike = Bukkit.createInventory(null, 27);
            enderLike.addItem(new ItemStack(Material.DIAMOND, 9));
            enderLike.addItem(shulkerWith(Material.DIAMOND, 2));
            checks++;
            expect(problems, "ender chest count (with a shulker box item)", 11, ContainerSearch.count(enderLike, ContainerSearch.of(Material.DIAMOND), true));

            Material copper = Material.getMaterial("COPPER_CHEST");
            if (copper != null) {
                inventory(place(world, x, y, z - 2, copper, placed)).addItem(new ItemStack(Material.LAPIS_LAZULI, 3));
                checks++;
                expect(problems, "copper chests are searched by default", 3,
                        total(ContainerSearch.search(from, ContainerSearch.of(Material.LAPIS_LAZULI), 8, options)));
            }

            // 1.3.0: items lying on the ground. Two stacks in one block are one result; a shulker box item counts what's inside.
            ItemStack lucky = new ItemStack(Material.GOLD_NUGGET, 3);
            org.bukkit.inventory.meta.ItemMeta luckyMeta = lucky.getItemMeta();
            luckyMeta.setDisplayName("Lucky");
            lucky.setItemMeta(luckyMeta);
            List<org.bukkit.entity.Item> drops = new ArrayList<org.bukkit.entity.Item>();
            drops.add(world.dropItem(new Location(world, x + 0.3, y + 0.2, z - 2.5), new ItemStack(Material.GOLD_NUGGET, 5)));
            drops.add(world.dropItem(new Location(world, x + 0.7, y + 0.2, z - 2.5), lucky));
            drops.add(world.dropItem(new Location(world, x - 1.5, y + 0.2, z - 2.5), shulkerWith(Material.GOLD_NUGGET, 2)));
            try {
                List<ContainerSearch.Hit> ground = ContainerSearch.search(from, ContainerSearch.of(Material.GOLD_NUGGET), 8, options);
                checks++;
                expect(problems, "dropped items: 2 spots", 2, ground.size());
                checks++;
                expect(problems, "dropped items: 10 in total", 10, total(ground));
                checks++;
                expectTrue(problems, "dropped items in the answer", "2 spots on the ground".equals(ContainerSearch.places(ground))
                        && "1 container".equals(ContainerSearch.places(diamonds.subList(0, 1))));
                checks++;
                expect(problems, "dropped items turned off", 0, ContainerSearch.search(from, ContainerSearch.of(Material.GOLD_NUGGET), 8,
                        new ContainerSearch.Options(options.containers, true, true, true, false)).size());
                checks++;
                expect(problems, "dropped items out of range", 0, ContainerSearch.search(new Location(world, x + 0.5, y + 0.5, z + 9.5),
                        ContainerSearch.of(Material.GOLD_NUGGET), 8, options).size());
                checks++;
                expect(problems, "dropped items found by name", 3, total(ContainerSearch.search(from, ContainerSearch.named("lucky"), 8, options)));
                if (Glow.supported()) {
                    org.bukkit.entity.Entity small = Glow.spawnSmall(world.getBlockAt(x, y, z - 3), org.bukkit.Color.LIME);
                    checks++;
                    expectTrue(problems, "small glow for a dropped item", small != null && Glow.hiddenByDefault(small)
                            && Math.abs(Glow.scaleOf(small) - 0.4f) < 0.001f);
                    if (small != null) {
                        small.remove();
                    }
                }
            } finally {
                for (org.bukkit.entity.Item d : drops) {
                    d.remove();
                }
            }

            World nether = null;
            for (World w : Bukkit.getWorlds()) {
                if (w.getEnvironment() == World.Environment.NETHER) {
                    nether = w;
                }
            }
            if (nether != null) {
                // In the loaded Nether chunk nearest to its spawn (waiting for a new Nether chunk during the test made
                // Paper 1.20.1's watchdog complain on a slow machine). Versions that load none use the spawn itself.
                int nx = nether.getSpawnLocation().getBlockX(), nz = nether.getSpawnLocation().getBlockZ();
                int scx = nx >> 4, scz = nz >> 4;
                org.bukkit.Chunk near = null;
                for (org.bukkit.Chunk c : nether.getLoadedChunks()) {
                    if (near == null || Math.hypot(c.getX() - scx, c.getZ() - scz) < Math.hypot(near.getX() - scx, near.getZ() - scz)) {
                        near = c;
                    }
                }
                if (near != null) {
                    nx = near.getX() * 16 + 8;
                    nz = near.getZ() * 16 + 8;
                }
                Block netherChest = place(nether, nx, 100, nz, Material.CHEST, placed);
                inventory(netherChest).addItem(new ItemStack(Material.GOLD_INGOT, 9));
                checks++;
                expect(problems, "gold in a Nether chest, searched in the Nether", 9,
                        total(ContainerSearch.search(new Location(nether, nx + 0.5, 100.5, nz - 2.5), ContainerSearch.of(Material.GOLD_INGOT), 8, options)));
                checks++;
                expect(problems, "the Nether chest is not found from the overworld", 0,
                        ContainerSearch.search(new Location(world, nx + 0.5, 100.5, nz - 2.5), ContainerSearch.of(Material.GOLD_INGOT), 8, options).size());
            }

            checks++;
            expectTrue(problems, "glow through walls exactly on 1.19.4+", Glow.supported() == LogicVersion.current().isAtLeast(1, 19, 4));
            if (Glow.supported()) {
                org.bukkit.entity.Entity glow = Glow.spawn(chest, org.bukkit.Color.LIME);
                checks++;
                expectTrue(problems, "glow entity spawned, hidden from other players", glow != null && Glow.hiddenByDefault(glow));
                checks++;
                expectTrue(problems, "glow display sits inside the block (no black box)", glow != null && Math.abs(Glow.scaleOf(glow) - 0.96f) < 0.001f);
                if (glow != null) {
                    glow.remove();
                    checks++;
                    expectTrue(problems, "glow entity removed", !glow.isValid());
                }
            }

            checks++;
            expectTrue(problems, "LogicLib Plugin version check", !StashRadarPlugin.logicLibIsNewEnough("0.2.0")
                    && StashRadarPlugin.logicLibIsNewEnough("0.3.0") && StashRadarPlugin.logicLibIsNewEnough("0.10.1"));
            org.bukkit.configuration.MemoryConfiguration old = new org.bukkit.configuration.MemoryConfiguration();
            old.set("containers", new ArrayList<String>(Arrays.asList("CHEST", "BARREL")));
            org.bukkit.configuration.MemoryConfiguration barrelsOnly = new org.bukkit.configuration.MemoryConfiguration();
            barrelsOnly.set("containers", new ArrayList<String>(Arrays.asList("BARREL")));
            checks++;
            expectTrue(problems, "config upgrade adds copper chests, keeps the owner's choices",
                    StashRadarPlugin.upgrade(old) && old.getStringList("containers").contains("COPPER_CHEST")
                            && StashRadarPlugin.upgrade(barrelsOnly) && !barrelsOnly.getStringList("containers").contains("COPPER_CHEST")
                            && !StashRadarPlugin.upgrade(old));
            checks++;
            expectTrue(problems, "the loaded config.yml is upgraded", plugin.getConfig().getInt("config-version", 0) == StashRadarPlugin.CONFIG_VERSION);
            checks++;
            expectTrue(problems, "/find help runs", Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "find help"));
            checks++;
            expectTrue(problems, "/stashradar help runs", Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "stashradar help"));

            // Config file, permission defaults (op vs everyone) and /stashradar reload.
            checks++;
            expectTrue(problems, "config.yml created", new File(plugin.getDataFolder(), "config.yml").isFile());
            checks++;
            expectTrue(problems, "stashradar.find is for everyone", permDefault("stashradar.find") == PermissionDefault.TRUE);
            checks++;
            expectTrue(problems, "stashradar.bypass.cooldown is op only", permDefault("stashradar.bypass.cooldown") == PermissionDefault.OP);
            checks++;
            expectTrue(problems, "stashradar.bypass.locked is op only", permDefault("stashradar.bypass.locked") == PermissionDefault.OP);
            checks++;
            expectTrue(problems, "stashradar.bypass.claims is op only", permDefault("stashradar.bypass.claims") == PermissionDefault.OP);
            checks++;
            expectTrue(problems, "stashradar.admin is op only", permDefault("stashradar.admin") == PermissionDefault.OP);
            checks++;
            expectTrue(problems, "/stashradar reload runs", Bukkit.dispatchCommand(Bukkit.getConsoleSender(), "stashradar reload"));
            checks++;
            expectTrue(problems, "/find is registered", plugin.getServer().getPluginCommand("find") != null);
            // 1.2.0: every setting, the chest menu, players.yml
            if (plugin instanceof StashRadarPlugin) {
                checks += SettingsTest.run((StashRadarPlugin) plugin, problems);
            }
        } catch (Throwable t) {
            problems.add("exception " + t);
        } finally {
            for (Block block : placed) {
                try {
                    Inventory inv = inventory(block);
                    if (inv != null) {
                        inv.clear();
                    }
                    block.setType(Material.AIR);
                } catch (Throwable ignored) {
                    // best effort cleanup
                }
            }
        }
        if (problems.isEmpty()) {
            plugin.getLogger().info("Stash Radar self-test PASSED (" + checks + " checks)");
        } else {
            for (String p : problems) {
                plugin.getLogger().warning("Stash Radar self-test check FAILED: " + p);
            }
            plugin.getLogger().warning("Stash Radar self-test FAILED (" + problems.size() + " of " + checks + ")");
        }
    }

    private static PermissionDefault permDefault(String name) {
        Permission perm = Bukkit.getPluginManager().getPermission(name);
        return perm == null ? null : perm.getDefault();
    }

    /** Vanilla lock ("key" item name). False when this server version has no lock API, so the check is skipped. */
    private static boolean lock(Block block) {
        try {
            BlockState state = block.getState();
            if (!(state instanceof Lockable)) {
                return false;
            }
            ((Lockable) state).setLock("stashradar-test-key");
            state.update(true);
            BlockState again = block.getState();
            return again instanceof Lockable && ((Lockable) again).isLocked();
        } catch (Throwable t) {
            return false;
        }
    }

    private static Block place(World world, int x, int y, int z, Material type, List<Block> placed) {
        Block block = world.getBlockAt(x, y, z);
        block.setType(type);
        placed.add(block);
        return block;
    }

    private static Inventory inventory(Block block) {
        BlockState state = block.getState();
        if (state instanceof org.bukkit.block.Chest) {
            return ((org.bukkit.block.Chest) state).getBlockInventory();
        }
        if (state instanceof InventoryHolder) {
            return ((InventoryHolder) state).getInventory();
        }
        return null;
    }

    /** A potion of one kind, on every version: the type is an enum up to 1.20.4 (PotionData) and later a field of its own. */
    private static org.bukkit.enchantments.Enchantment enchantment(String id) {
        for (org.bukkit.enchantments.Enchantment e : org.bukkit.enchantments.Enchantment.values()) {
            ItemStack test = new ItemStack(Material.DIAMOND_SWORD);
            test.addUnsafeEnchantment(e, 1);
            if (Gear.enchantments(test).keySet().toString().replace("minecraft:", "").equals("[" + id + "]")) {
                return e;
            }
        }
        throw new IllegalStateException("no enchantment " + id);
    }

    @SuppressWarnings("deprecation")
    private static ItemStack worn(ItemStack stack) {
        stack.setDurability((short) (stack.getType().getMaxDurability() - 100));
        return stack;
    }

    private static ItemStack potion(String key, String oldType) {
        ItemStack stack = new ItemStack(Material.POTION);
        org.bukkit.inventory.meta.PotionMeta meta = (org.bukkit.inventory.meta.PotionMeta) stack.getItemMeta();
        String name = key.substring(key.indexOf(':') + 1).toUpperCase(java.util.Locale.ROOT);
        for (String type : new String[]{name, oldType}) {
            try {
                org.bukkit.potion.PotionType potion = org.bukkit.potion.PotionType.valueOf(type);
                try {
                    org.bukkit.inventory.meta.PotionMeta.class.getMethod("setBasePotionType", org.bukkit.potion.PotionType.class).invoke(meta, potion);
                } catch (NoSuchMethodException old) {
                    meta.setBasePotionData(new org.bukkit.potion.PotionData(potion));
                }
                stack.setItemMeta(meta);
                return stack;
            } catch (Throwable ignored) {
                // the other name
            }
        }
        return null;
    }

    private static ItemStack shulkerWith(Material content, int amount) {
        ItemStack item = new ItemStack(Material.getMaterial("PURPLE_SHULKER_BOX"));
        BlockStateMeta meta = (BlockStateMeta) item.getItemMeta();
        ShulkerBox box = (ShulkerBox) meta.getBlockState();
        box.getInventory().addItem(new ItemStack(content, amount));
        meta.setBlockState(box);
        item.setItemMeta(meta);
        return item;
    }

    private static int total(List<ContainerSearch.Hit> hits) {
        int t = 0;
        for (ContainerSearch.Hit h : hits) {
            t += h.count;
        }
        return t;
    }

    private static void expect(List<String> problems, String what, int expected, int actual) {
        if (expected != actual) {
            problems.add(what + ": expected " + expected + ", got " + actual);
        }
    }

    private static void expectTrue(List<String> problems, String what, boolean ok) {
        if (!ok) {
            problems.add(what);
        }
    }
}
