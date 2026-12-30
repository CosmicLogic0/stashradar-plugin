package com.cosmiclogic.stashradar.paper;

import com.cosmiclogic.logiclib.paper.LogicConfigs;
import com.cosmiclogic.logiclib.paper.LogicText;
import com.cosmiclogic.logiclib.paper.LogicVersion;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.ConsoleCommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Stash Radar for Paper: /find <item> highlights nearby containers that have it. */
public final class StashRadarPlugin extends JavaPlugin implements Listener, TabCompleter {

    private final Map<UUID, Long> lastSearch = new HashMap<UUID, Long>();
    private Highlighter highlighter;
    private FileConfiguration config;
    private PlayerLooks looks;
    private PlayerFavorites favorites;
    /** Each player's last search that made sense, without "/find " (for /find favorites add). */
    private final Map<UUID, String> lastQuery = new HashMap<UUID, String>();
    private SettingsMenu menu;
    private ModLink modLink;
    private Guide guide;

    /** LogicLib Plugin features this plugin uses (particle types and sizes in LogicParticles) need 0.3.0. */
    static final String NEEDS_LOGICLIB = "0.3.0";
    /** config.yml layout this version writes. 2 = Stash Radar 1.1.0. */
    static final int CONFIG_VERSION = 2;

    @Override
    public void onEnable() {
        String have = logicLibVersion();
        if (!logicLibIsNewEnough(have)) {
            getLogger().severe("Stash Radar needs LogicLib Plugin " + NEEDS_LOGICLIB + " or newer, but this server has " + have
                    + ". Download the newest LogicLib Plugin from CurseForge, then restart. Stash Radar is turned off until then.");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        config = LogicConfigs.load(this);
        upgradeConfig();
        checkConfig();
        looks = new PlayerLooks(new java.io.File(getDataFolder(), "players.yml"), getLogger());
        favorites = new PlayerFavorites(new java.io.File(getDataFolder(), "favorites.yml"), getLogger());
        menu = new SettingsMenu(this);
        modLink = new ModLink(this);
        PluginCommand sync = getCommand("stashsync");
        if (sync != null) {
            sync.setExecutor(this);
            sync.setTabCompleter(this);
        }
        highlighter = new Highlighter(this);
        guide = new Guide(this);
        PluginCommand find = getCommand("find");
        if (find != null) {
            find.setExecutor(this);
            find.setTabCompleter(this);
        }
        PluginCommand admin = getCommand("stashradar");
        if (admin != null) {
            admin.setExecutor(this);
            admin.setTabCompleter(this);
        }
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getPluginManager().registerEvents(menu, this);
        getLogger().info("Stash Radar " + getDescription().getVersion() + " running on Minecraft " + LogicVersion.current()
                + " (" + ItemNames.all().size() + " items searchable, tags " + (Tags.supported() ? "on" : "off")
                + ", glow through walls " + (Glow.supported() ? "on" : "off: needs 1.19.4+") + ")");
    }

    String logicLibVersion() {
        org.bukkit.plugin.Plugin ll = getServer().getPluginManager().getPlugin("LogicLib");
        return ll == null ? "none" : ll.getDescription().getVersion();
    }

    static boolean logicLibIsNewEnough(String version) {
        LogicVersion have = LogicVersion.parse(version);
        LogicVersion need = LogicVersion.parse(NEEDS_LOGICLIB);
        return have.compareTo(need) >= 0;
    }

    /**
     * Adds what 1.1.0 needs to an older config.yml without touching the owner's choices. "config-version" is
     * written here (not in the bundled config.yml) so an old file is recognised even after LogicLib fills in
     * the new default keys.
     */
    private void upgradeConfig() {
        if (upgrade(config)) {
            saveConfig();
            getLogger().info("config.yml updated to version " + CONFIG_VERSION + " (your settings were kept)");
        }
    }

    static boolean upgrade(org.bukkit.configuration.Configuration c) {
        if (c.getInt("config-version", 0) >= CONFIG_VERSION) {
            return false;
        }
        List<String> containers = new ArrayList<String>(c.getStringList("containers"));
        if (containers.contains("CHEST") && !containers.contains("COPPER_CHEST")) {
            containers.add("COPPER_CHEST");
            c.set("containers", containers);
        }
        c.set("config-version", CONFIG_VERSION);
        return true;
    }

    /** 1.2.0: every value is checked; a bad one is logged and replaced by its default (and the file saved). */
    private void checkConfig() {
        List<String> warnings = Settings.validate(config);
        for (String w : warnings) {
            getLogger().warning("config.yml: " + w);
        }
        if (!warnings.isEmpty()) {
            saveConfig();
        }
    }

    ModLink modLink() {
        return modLink;
    }

    PlayerLooks looks() {
        return looks;
    }

    SettingsMenu menu() {
        return menu;
    }

    @Override
    public void onDisable() {
        if (highlighter != null) {
            highlighter.stopAll();
        }
        lastSearch.clear();
        lastList.clear();
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        UUID id = event.getPlayer().getUniqueId();
        highlighter.stop(id);
        guide.forget(id);
        lastSearch.remove(id);
        lastList.remove(id);
        lastQuery.remove(id);
        modLink.forget(id);
    }

    /** This player's look, with the server's settings where they have none. */
    Settings.Look look(Player player) {
        return Settings.effective(config, looks.get(player.getUniqueId()));
    }

    String accent(Settings.Look look) {
        return Settings.chatCode(look.chat, LogicVersion.current().isAtLeast(1, 16, 0));
    }

    void light(Player player, List<ContainerSearch.Hit> hits, Settings.Look look) {
        highlighter.show(player, hits, Math.max(1, config.getInt("max-highlights", 24)), look,
                config.getInt("update-ticks", 10), config.getInt("max-particles-per-update", 2000));
    }

    Highlighter highlighter() {
        return highlighter;
    }

    // ---------------------------------------------------------------- commands

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (command.getName().equalsIgnoreCase("stashradar")) {
            return admin(sender, args);
        }
        if (command.getName().equalsIgnoreCase("stashsync")) {
            if (sender instanceof Player && args.length > 0) {
                modLink.sync(((Player) sender).getUniqueId(), join(Arrays.asList(args), " "), looks, config.getBoolean("allow-player-settings", true));
            }
            return true;
        }
        return find(sender, args);
    }

    private boolean admin(CommandSender sender, String[] args) {
        String sub = args.length > 0 ? args[0].toLowerCase() : "";
        if (sub.equals("reload") && sender.hasPermission("stashradar.admin")) {
            config = LogicConfigs.load(this);
            upgradeConfig();
            checkConfig();
            msg(sender, "reloaded", "&aConfig reloaded.");
            return true;
        }
        if (sub.equals("selftest") && sender instanceof ConsoleCommandSender) {
            // The bundled default container list, not the server's own (an owner may have changed it).
            List<String> defaults = getConfig().getDefaults() != null ? getConfig().getDefaults().getStringList("containers")
                    : Arrays.asList("CHEST", "TRAPPED_CHEST", "BARREL", "SHULKER_BOX", "COPPER_CHEST");
            SelfTest.run(this, new ContainerSearch.Options(defaults, true, true, true, true));
            return true;
        }
        LogicText.send(sender, prefix(), "&7Stash Radar " + getDescription().getVersion() + " server commands:");
        LogicText.send(sender, " &f/find help  &7how players search");
        LogicText.send(sender, " &f/stashradar reload  &7reload config.yml (stashradar.admin)");
        LogicText.send(sender, " &f/stashradar help  &7this list");
        return true;
    }

    private void help(CommandSender to) {
        int range = config.getInt("range", 16);
        int max = Math.max(1, config.getInt("max-range", 32));
        int cooldown = config.getInt("cooldown-seconds", 5);
        LogicText.send(to, prefix(), "&7finds items in nearby chests, barrels and shulker boxes, and on the ground.");
        LogicText.send(to, " &f/find <item> [range]  &7e.g. /find diamond or /find oak log 24");
        if (Tags.supported()) {
            LogicText.send(to, " &f/find #<tag> [range]  &7a group of items, e.g. /find #logs");
        }
        LogicText.send(to, " &f/find name <text> [range]  &7names contain the text, e.g. /find name sword");
        LogicText.send(to, " &f/find all <list> [range]  &7several at once, e.g. /find all diamond, 64 oak planks");
        LogicText.send(to, " &f/find held [range]  &7more of the item in your hand (or what you look at)");
        LogicText.send(to, " &f/find look [range]  &7the block, item frame or dropped item you look at");
        LogicText.send(to, " &f/find refill [range]  &7whatever your hotbar is running low on");
        LogicText.send(to, " &f/find enchanted [name] [level]  &7gear and books, e.g. /find enchanted sharpness 4");
        LogicText.send(to, " &f/find damaged [percent]  &7gear that needs repairing: less than 25% left, or as much as you say");
        LogicText.send(to, " &f/find list [text]  &7everything stored nearby and the free space, e.g. /find list wood");
        LogicText.send(to, " &f/find place [item]  &7where does this go? The containers that already have it");
        LogicText.send(to, " &f/find place all  &7the same for everything in your inventory (not the hotbar)");
        LogicText.send(to, " &f/find next  &7after a search: go to the next one, nearest first");
        LogicText.send(to, " &f/find stop  &7turn the highlight off");
        LogicText.send(to, " &f/find favorites  &7save searches and repeat them with one click");
        LogicText.send(to, " &f/find settings  &7your own colors, particles and sounds");
        LogicText.send(to, "&8Range " + range + " by default, up to " + max + " blocks. "
                + (cooldown > 0 ? "Wait " + cooldown + "s between searches. " : "")
                + "Results glow for " + config.getInt("highlight-seconds", 12) + "s.");
    }

    private boolean find(CommandSender sender, String[] args) {
        if (args.length == 0 || (args.length == 1 && args[0].equalsIgnoreCase("help"))) {
            help(sender);
            return true;
        }
        if (args[0].equalsIgnoreCase("settings")) {
            return settings(sender, Arrays.copyOfRange(args, 1, args.length));
        }
        if (!(sender instanceof Player)) {
            msg(sender, "players-only", "&cOnly players can use /find.");
            return true;
        }
        Player player = (Player) sender;
        if (args[0].equalsIgnoreCase("favorites") || args[0].equalsIgnoreCase("favourites")) {
            return favorites(player, Arrays.copyOfRange(args, 1, args.length));
        }

        if (args.length == 1 && args[0].equalsIgnoreCase("next")) {
            guide.next(player);
            return true;
        }
        if (args.length == 1 && args[0].equalsIgnoreCase("stop")) {
            guide.stop(player);
            return true;
        }

        if (args[0].equalsIgnoreCase("list")) {
            stock(player, join(Arrays.asList(args).subList(1, args.length), " "));
            return true;
        }

        if (args[0].equalsIgnoreCase("place")) {
            place(player, join(Arrays.asList(args).subList(1, args.length), " "));
            return true;
        }

        if (args[0].equalsIgnoreCase("all")) {
            if (args.length == 1) {
                help(sender);
            } else {
                findList(player, join(Arrays.asList(args).subList(1, args.length), " "));
            }
            return true;
        }

        if (args[0].equalsIgnoreCase("refill") && args.length <= 2) {
            String low = Pointed.refill(player.getInventory().getContents());
            if (low == null) {
                msg(player, "refill-none", "&7Nothing in your hotbar is running low.");
            } else {
                boolean range = args.length == 2 && args[1].matches("\\d{1,3}");
                findList(player, low.substring(4) + (range ? (low.endsWith(",") ? " " : ", ") + args[1] : ""));
            }
            return true;
        }

        // Last argument may be a range number; everything before it is the item name ("oak log").
        int maxRange = Math.max(1, config.getInt("max-range", 32));
        int requested = -1;
        List<String> words = new ArrayList<String>(Arrays.asList(args));
        if (words.size() > 1) {
            try {
                requested = Integer.parseInt(words.get(words.size() - 1));
                words.remove(words.size() - 1);
            } catch (NumberFormatException ignored) {
                // no range given
            }
        }
        int range = Math.max(1, Math.min(requested > 0 ? requested : config.getInt("range", 16), maxRange));

        ContainerSearch.Matcher match;
        String what;
        String query = join(Arrays.asList(args), " ");
        StashRadarGear gear = Gear.parse(query);   // 1.12.0
        if (gear != null && args.length > 1 && ItemNames.all().contains(ItemNames.normalise(query.replaceFirst("\\s+r?\\d{1,3}$", "")))) {
            gear = null;   // "/find enchanted book 32"
        }
        if (gear == null && args[0].equalsIgnoreCase("damaged")) {
            msg(player, "damaged-usage", "&7Type how much may be left, e.g. &f/find damaged 50%&7.");
            return true;
        }
        if (gear != null) {
            // A number is the level here; the range is "r32".
            requested = gear.range;
            range = Math.max(1, Math.min(requested > 0 ? requested : config.getInt("range", 16), maxRange));
            match = Gear.of(gear);
            what = gear.title();
        } else if (words.size() == 1 && (words.get(0).equalsIgnoreCase("held") || words.get(0).equalsIgnoreCase("look"))) {
            boolean look = words.get(0).equalsIgnoreCase("look");
            org.bukkit.inventory.ItemStack stack = look ? Pointed.looked(player) : Pointed.held(player);
            if (stack == null) {
                msg(player, look ? "look-none" : "held-none", look ? "&7Look at a block, an item frame or an item on the ground first."
                        : "&7Hold an item, or look at one, then try again.");
                return true;
            }
            match = Pointed.like(stack);
            what = Pointed.name(stack);
            // A favorite should find this item again, whatever they hold by then.
            query = stack.getType().name().toLowerCase(java.util.Locale.ROOT) + (requested > 0 ? " " + requested : "");
        } else if (words.get(0).equalsIgnoreCase("name") && words.size() > 1) {
            String text = join(words.subList(1, words.size()), " ");
            match = ContainerSearch.named(text);
            what = "items named \"" + text + "\"";
        } else if (words.get(0).startsWith("#")) {
            if (!Tags.supported()) {
                msg(player, "no-tags", "&cItem tags need Minecraft 1.13 or newer.");
                return true;
            }
            match = Tags.matcher(words.get(0));
            if (match == null) {
                msg(player, "unknown-tag", "&cNo item tag called &f{input}&c.", "{input}", words.get(0));
                return true;
            }
            what = Tags.label(words.get(0));
        } else {
            String input = join(words, "_");
            Material item = ItemNames.find(input);
            if (item == null) {
                msg(player, "unknown-item", "&cNo item called &f{input}&c.", "{input}", input);
                List<String> close = ItemNames.suggest(input, 5);
                if (!close.isEmpty()) {
                    msg(player, "did-you-mean", "&7Did you mean: &f{list}", "{list}", join(close, ", "));
                }
                return true;
            }
            match = ContainerSearch.of(item);
            what = ItemNames.pretty(item);
        }

        lastQuery.put(player.getUniqueId(), query);
        if (mustWait(player)) {
            return true;
        }

        if (requested > maxRange) {
            msg(player, "range-limited", "&7This server searches at most &f{range} &7blocks, so that's what I used.", "{range}", String.valueOf(range));
        }
        Location eye = player.getEyeLocation();
        boolean inside = config.getBoolean("search-inside-shulker-items", true);
        List<ContainerSearch.Hit> hits = ContainerSearch.search(eye, match, range,
                options(player.hasPermission("stashradar.bypass.locked")).openableBy(access(player)));
        int ender = config.getBoolean("search-ender-chest", true) ? ContainerSearch.count(player.getEnderChest(), match, inside) : 0;
        Settings.Look look = Settings.effective(config, looks.get(player.getUniqueId()));
        String accent = Settings.chatCode(look.chat, LogicVersion.current().isAtLeast(1, 16, 0));
        if (hits.isEmpty()) {
            highlighter.stop(player.getUniqueId());
            guide.forget(player.getUniqueId());
            modLink.send(player, what, hits, 0);
            sound(player, look, false);
            if (!look.chatResults) {
                return true;
            }
            accented(player, accent, "none", "&7No &f{item} &7in containers or on the ground within &f{range} &7blocks.",
                    config.getBoolean("search-dropped-items", true) ? "in containers within" : "in containers or on the ground within",
                    config.getBoolean("search-dropped-items", true) ? "in containers or on the ground within" : "in containers within",
                    "{item}", what, "{range}", String.valueOf(range));
            if (range < maxRange) {
                msg(player, "try-bigger", "&8Try a bigger range (up to {max}).", "{max}", String.valueOf(maxRange));
            }
            if (ender > 0) {
                msg(player, "ender-only", "&dYou have {count} in your ender chest.", "{count}", String.valueOf(ender));
            }
            return true;
        }
        int total = 0;
        for (ContainerSearch.Hit hit : hits) {
            total += hit.count;
        }
        ContainerSearch.Hit nearest = hits.get(0);
        light(player, hits, look);
        guide.remember(player, what, hits, match);
        modLink.send(player, what, hits, look.seconds);
        sound(player, look, true);
        if (!look.chatResults) {
            return true;
        }
        accented(player, accent, "found", "&aFound &f{count} {item} &ain &f{places}&a. Nearest: &f{distance} &ablocks {direction}.",
                // config.yml files from before 1.3.0 still say "{containers} container(s)"
                "{containers} " + accent + "container(s)", "{places}" + accent, "{places}", ContainerSearch.places(hits),
                "{count}", String.valueOf(total), "{item}", what, "{containers}", String.valueOf(hits.size()),
                "{distance}", String.valueOf(Math.round(nearest.distance)),
                "{direction}", direction(eye, nearest));
        for (int i = 0; i < Math.min(3, hits.size()); i++) {
            ContainerSearch.Hit hit = hits.get(i);
            line(player, "listed", " &f{count} in {container} &7at {x}, {y}, {z} ({distance} blocks {direction})",
                    ContainerSearch.GROUND.equals(hit.blockType) ? "in {container}" : "", "on the ground",
                    "{count}", String.valueOf(hit.count), "{container}", ItemNames.prettyName(hit.blockType),
                    "{x}", String.valueOf(hit.x), "{y}", String.valueOf(hit.y), "{z}", String.valueOf(hit.z),
                    "{distance}", String.valueOf(Math.round(hit.distance)), "{direction}", direction(eye, hit));
            String more = gear == null ? "" : Gear.detail(gear, hit, inside);
            if (!more.isEmpty()) {
                LogicText.send(player, "   &b" + more.replace("&", ""));
            }
        }
        if (hits.size() > 3) {
            line(player, "more", " &7...and {more} more, all outlined.", "{more}", String.valueOf(hits.size() - 3));
        }
        if (ender > 0) {
            line(player, "ender", " &dAlso {count} in your ender chest.", "{count}", String.valueOf(ender));
        }
        guideButton(player, hits.size());
        return true;
    }

    private void guideButton(Player player, int places) {
        Guide.button(player, places == 1 ? config.getString("messages.next-button-one", "&b[Take me there]")
                : config.getString("messages.next-button", "&b[Take me from one to the next]"));
    }

    private boolean mustWait(Player player) {
        if (player.hasPermission("stashradar.bypass.cooldown")) {
            return false;
        }
        long cooldownMs = Math.max(0, config.getInt("cooldown-seconds", 5)) * 1000L;
        Long last = lastSearch.get(player.getUniqueId());
        long now = System.currentTimeMillis();
        if (last != null && now - last < cooldownMs) {
            long left = (cooldownMs - (now - last) + 999) / 1000;
            msg(player, "cooldown", "&7Wait &f{seconds}s &7before searching again.", "{seconds}", String.valueOf(left));
            return true;
        }
        lastSearch.put(player.getUniqueId(), now);
        return false;
    }

    // ---------------------------------------------------------------- /find list (1.11.0)

    private final StashRadarStock.Memory<UUID> lastStock = new StashRadarStock.Memory<UUID>();
    /** Its own wait, so clicking an item right after opening the list isn't refused. */
    private final Map<UUID, Long> lastList = new HashMap<UUID, Long>();

    private void stock(Player player, String typed) {
        StashRadarStock.Ask ask = StashRadarStock.ask(typed);
        int maxRange = Math.max(1, config.getInt("max-range", 32));
        int range = Math.max(1, Math.min(ask.range > 0 ? ask.range : config.getInt("range", 16), maxRange));
        UUID id = player.getUniqueId();
        long now = System.currentTimeMillis();
        StashRadarStock stock = lastStock.get(id, range, now);
        if (stock == null || ask.page == 0) {
            Long last = lastList.get(id);
            long left = last == null || player.hasPermission("stashradar.bypass.cooldown") ? 0
                    : Math.max(0, config.getInt("cooldown-seconds", 5)) * 1000L - (now - last);
            if (left > 0 && ask.data) {
                modLink.stock(player, Collections.singletonList(StashRadarStock.waitData((left + 999) / 1000)));
                return;
            }
            if (left > 0 && stock == null) {
                msg(player, "cooldown", "&7Wait &f{seconds}s &7before searching again.", "{seconds}", String.valueOf((left + 999) / 1000));
                return;
            }
            if (left <= 0) {
                lastList.put(id, now);
                stock = ContainerSearch.stock(player.getEyeLocation(), range,
                        options(player.hasPermission("stashradar.bypass.locked")).openableBy(access(player)));
                lastStock.put(id, stock, now);
            }
        }
        if (ask.data) {
            modLink.stock(player, stock.encode());
            return;
        }
        if (ask.range > maxRange) {
            msg(player, "range-limited", "&7This server searches at most &f{range} &7blocks, so that's what I used.", "{range}", String.valueOf(range));
        }
        String accent = accent(Settings.effective(config, looks.get(id)));
        accented(player, accent, "stock", "&aWithin {range} blocks: &f{summary}&a.", "{range}", String.valueOf(range), "{summary}", stock.summary());
        for (net.md_5.bungee.api.chat.BaseComponent line : StockList.lines(config, stock, ask)) {
            player.spigot().sendMessage(line);
        }
    }

    // ---------------------------------------------------------------- /find place (1.13.0)

    /** The first and last slot of the inventory without the hotbar. */
    static final int FIRST = 9;
    static final int LAST = 35;

    /** Lights up the containers where the item in the player's hand, or everything in their inventory, belongs. */
    private void place(final Player player, String typed) {
        StashRadarPlaces.Ask ask = StashRadarPlaces.ask(typed);
        List<StashRadarPlaces.Thing> things = new ArrayList<StashRadarPlaces.Thing>();
        ItemStack[] carried = player.getInventory().getContents();
        if (ask.all) {
            things = carriedThings(carried, FIRST, LAST);
            if (things.isEmpty()) {
                msg(player, "place-nothing", "&7Your inventory is empty (the hotbar doesn't count).");
                return;
            }
        } else {
            ItemStack stack = ask.item.isEmpty() ? Pointed.held(player) : carriedItem(carried, ask.item);
            if (stack == null) {
                if (ask.item.isEmpty()) {
                    msg(player, "held-none", "&7Hold an item, or look at one, then try again.");
                } else {
                    msg(player, "unknown-item", "&cNo item called &f{input}&c.", "{input}", ask.item);
                    List<String> close = ItemNames.suggest(ask.item, 5);
                    if (!close.isEmpty()) {
                        msg(player, "did-you-mean", "&7Did you mean: &f{list}", "{list}", join(close, ", "));
                    }
                }
                return;
            }
            String key = ContainerSearch.key(stack);
            int count = ContainerSearch.count(carried, ContainerSearch.withKey(key), false, 0);
            things.add(new StashRadarPlaces.Thing(key, Pointed.name(stack), count > 0 ? count : Math.max(1, stack.getAmount()), stack.getMaxStackSize()));
        }
        if (mustWait(player)) {
            return;
        }
        int maxRange = Math.max(1, config.getInt("max-range", 32));
        int range = Math.max(1, Math.min(ask.range > 0 ? ask.range : config.getInt("range", 16), maxRange));
        if (ask.range > maxRange) {
            msg(player, "range-limited", "&7This server searches at most &f{range} &7blocks, so that's what I used.", "{range}", String.valueOf(range));
        }
        Location eye = player.getEyeLocation();
        final org.bukkit.World world = player.getWorld();
        StashRadarPlaces plan = StashRadarPlaces.plan(things, ContainerSearch.boxes(eye, range,
                options(player.hasPermission("stashradar.bypass.locked")).openableBy(access(player))));
        List<ContainerSearch.Hit> hits = new ArrayList<ContainerSearch.Hit>();
        List<StashRadarRoute.Stop> stops = new ArrayList<StashRadarRoute.Stop>();
        final Map<StashRadarRoute.Stop, StashRadarPlaces.Drop> of = new java.util.IdentityHashMap<StashRadarRoute.Stop, StashRadarPlaces.Drop>();
        for (StashRadarPlaces.Drop d : plan.drops) {
            hits.add(new ContainerSearch.Hit(world, d.box.x, d.box.y, d.box.z, d.box.where, d.total(), d.box.distance));
            StashRadarRoute.Stop stop = new StashRadarRoute.Stop(d.box.x, d.box.y, d.box.z, d.box.where, d.total());
            stop.what = d.what();
            stops.add(stop);
            of.put(stop, d);
        }
        Settings.Look look = look(player);
        if (hits.isEmpty()) {
            highlighter.stop(player.getUniqueId());
            guide.forget(player.getUniqueId());
        } else {
            light(player, hits, look);
            final java.lang.ref.WeakReference<org.bukkit.World> in = new java.lang.ref.WeakReference<org.bukkit.World>(world);
            final java.lang.ref.WeakReference<Player> who = new java.lang.ref.WeakReference<Player>(player);
            guide.rememberPlaces(player, stops, new Guide.Left() {
                @Override
                public int at(StashRadarRoute.Stop stop) {
                    Player p = who.get();
                    return in.get() == null || p == null ? -1 : left(in.get(), p.getInventory().getContents(), stop, of.get(stop));
                }
            });
        }
        modLink.send(player, "to put away", hits, hits.isEmpty() ? 0 : look.seconds);
        sound(player, look, !hits.isEmpty());
        if (!look.chatResults) {
            return;
        }
        String accent = accent(look);
        List<String> lines = placeLines(plan, eye, range);
        LogicText.send(player, "&a".equals(accent) ? prefix() : prefix().replace("&a", accent), accent + lines.get(0));
        for (String line : lines.subList(1, lines.size())) {
            LogicText.send(player, "&7" + line);
        }
        if (!hits.isEmpty()) {
            guideButton(player, hits.size());
        }
    }

    static List<String> placeLines(StashRadarPlaces plan, final Location eye, int range) {
        return plan.lines(new StashRadarPlaces.Words() {
            @Override
            public String in(StashRadarPlaces.Box box) {
                return StashRadarRoute.where(box.where);
            }

            @Override
            public String at(StashRadarPlaces.Box box) {
                return "at " + box.x + ", " + box.y + ", " + box.z + " (" + Math.round(box.distance) + " blocks "
                        + direction(eye, new ContainerSearch.Hit(eye.getWorld(), box.x, box.y, box.z, box.where, 0, box.distance)) + ")";
            }
        }, range, 3);
    }

    /** How many of its things still have to be put into a container; -1 if that can't be seen. */
    static int left(final org.bukkit.World world, final ItemStack[] carried, final StashRadarRoute.Stop stop, StashRadarPlaces.Drop drop) {
        return drop.left(new StashRadarPlaces.Counter() {
            @Override
            public int count(String key) {
                return ContainerSearch.countAt(world, stop.x, stop.y, stop.z, stop.where, ContainerSearch.withKey(key), false);
            }
        }, new StashRadarPlaces.Counter() {
            @Override
            public int count(String key) {
                return ContainerSearch.count(carried, ContainerSearch.withKey(key), false, 0);
            }
        });
    }

    /** What is in these slots, the same things put together. */
    static List<StashRadarPlaces.Thing> carriedThings(ItemStack[] contents, int first, int last) {
        List<StashRadarPlaces.Thing> out = new ArrayList<StashRadarPlaces.Thing>();
        for (int i = first; i <= last && i < contents.length; i++) {
            if (!ContainerSearch.isEmpty(contents[i])) {
                StashRadarPlaces.collect(out, ContainerSearch.key(contents[i]), Pointed.name(contents[i]), contents[i].getAmount(), contents[i].getMaxStackSize());
            }
        }
        return out;
    }

    /** The item with this name or id: the player's own one if they carry it (one item can be many potions). Null when there's no such item. */
    static ItemStack carriedItem(ItemStack[] contents, String typed) {
        Material item = ItemNames.find(typed.trim().replace(' ', '_'));
        for (ItemStack stack : contents) {
            if (item != null && !ContainerSearch.isEmpty(stack) && stack.getType() == item) {
                return stack;
            }
        }
        return item == null ? null : new ItemStack(item);
    }

    // ---------------------------------------------------------------- /find all (1.7.0)

    /** One entry of a list, ready to search for. */
    static final class ListEntry {
        final String name;
        final ContainerSearch.Matcher match;
        final int amount;

        ListEntry(String name, ContainerSearch.Matcher match, int amount) {
            this.name = name;
            this.match = match;
            this.amount = amount;
        }
    }

    static StashRadarLists.Parsed parseList(String typed) {
        return StashRadarLists.parse(typed, new StashRadarLists.Names() {
            @Override
            public boolean isItem(String words) {
                return ItemNames.all().contains(ItemNames.normalise(words)) || Gear.parse(words) != null;
            }
        });
    }

    /** An item, a #tag, or else a name search. Null when the tag doesn't exist. */
    static ListEntry listEntry(StashRadarLists.Want want) {
        if (want.text.startsWith("#")) {
            String tag = want.text.replace(' ', '_');
            ContainerSearch.Matcher match = Tags.matcher(tag);
            return match == null ? null : new ListEntry(Tags.label(tag), match, want.amount);
        }
        StashRadarGear gear = Gear.parse(want.text);
        if (gear != null) {
            return new ListEntry(gear.shortTitle(), Gear.of(gear), want.amount);
        }
        Material item = ItemNames.find(want.text);
        return item != null ? new ListEntry(ItemNames.pretty(item), ContainerSearch.of(item), want.amount)
                : new ListEntry("\"" + want.text + "\"", ContainerSearch.named(want.text), want.amount);
    }

    static StashRadarLists.Results searchList(Location eye, List<ListEntry> list, int range, ContainerSearch.Options options) {
        StashRadarLists.Results results = new StashRadarLists.Results(list.size());
        for (int i = 0; i < list.size(); i++) {
            for (ContainerSearch.Hit hit : ContainerSearch.search(eye, list.get(i).match, range, options)) {
                results.add(i, hit.x, hit.y, hit.z, hit.blockType, hit.count, hit.distance);
            }
        }
        return results;
    }

    private void findList(Player player, String typed) {
        StashRadarLists.Parsed parsed = parseList(typed);
        List<ListEntry> list = new ArrayList<ListEntry>();
        for (StashRadarLists.Want want : parsed.wants) {
            ListEntry entry = listEntry(want);
            if (entry == null) {
                if (Tags.supported()) {
                    msg(player, "unknown-tag", "&cNo item tag called &f{input}&c.", "{input}", want.text);
                } else {
                    msg(player, "no-tags", "&cItem tags need Minecraft 1.13 or newer.");
                }
                return;
            }
            list.add(entry);
        }
        if (list.isEmpty()) {
            help(player);
            return;
        }
        UUID id = player.getUniqueId();
        lastQuery.put(id, "all " + typed);
        if (mustWait(player)) {
            return;
        }
        int maxRange = Math.max(1, config.getInt("max-range", 32));
        int range = Math.max(1, Math.min(parsed.range > 0 ? parsed.range : config.getInt("range", 16), maxRange));
        if (parsed.range > maxRange) {
            msg(player, "range-limited", "&7This server searches at most &f{range} &7blocks, so that's what I used.", "{range}", String.valueOf(range));
        }
        if (parsed.tooMany) {
            msg(player, "list-too-long", "&7A list can have {max} items, so I used the first {max}.", "{max}", String.valueOf(StashRadarLists.MAX));
        }
        Location eye = player.getEyeLocation();
        StashRadarLists.Results results = searchList(eye, list, range,
                options(player.hasPermission("stashradar.bypass.locked")).openableBy(access(player)));
        List<StashRadarLists.Place> places = results.best();
        boolean inside = config.getBoolean("search-inside-shulker-items", true);
        boolean ender = config.getBoolean("search-ender-chest", true);
        int found = 0;
        int[] mine = new int[list.size()];
        StringBuilder hud = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            ListEntry e = list.get(i);
            mine[i] = ContainerSearch.count(player.getInventory(), e.match, inside)
                    + (ender ? ContainerSearch.count(player.getEnderChest(), e.match, inside) : 0);
            int stored = results.stored(i);
            found += StashRadarLists.enough(e.amount, stored, mine[i]) ? 1 : 0;
            hud.append(i > 0 ? ";" : "").append(StashRadarLists.hud(e.name, e.amount > 0 ? stored + mine[i] : stored, e.amount));
        }
        List<ContainerSearch.Hit> hits = new ArrayList<ContainerSearch.Hit>();
        for (StashRadarLists.Place p : places) {
            hits.add(new ContainerSearch.Hit(eye.getWorld(), p.x, p.y, p.z, p.where, p.total(), p.distance));
        }
        Settings.Look look = Settings.effective(config, looks.get(id));
        String accent = Settings.chatCode(look.chat, LogicVersion.current().isAtLeast(1, 16, 0));
        if (hits.isEmpty()) {
            highlighter.stop(id);
            guide.forget(id);
        } else {
            light(player, hits, look);
            guide.remember(player, found + " of " + list.size() + " items", hits, any(list));
        }
        modLink.send(player, found + " of " + list.size() + " items", hits, look.seconds, hud.toString());
        sound(player, look, !hits.isEmpty());
        if (!look.chatResults) {
            return;
        }
        if (hits.isEmpty()) {
            accented(player, accent, "list-none", "&aFound &f{found} of {count} items&7, nothing within &f{range} &7blocks.",
                    "{found}", String.valueOf(found), "{count}", String.valueOf(list.size()), "{range}", String.valueOf(range));
        } else {
            accented(player, accent, "list-found", "&aFound &f{found} of {count} items&a, in &f{places}&a.",
                    "{found}", String.valueOf(found), "{count}", String.valueOf(list.size()), "{places}", ContainerSearch.places(hits));
        }
        for (int i = 0; i < list.size(); i++) {
            ListEntry e = list.get(i);
            int stored = results.stored(i);
            StashRadarLists.Place near = results.nearest(i);
            String where = "";
            if (near != null) {
                ContainerSearch.Hit hit = new ContainerSearch.Hit(eye.getWorld(), near.x, near.y, near.z, near.where, 1, near.distance);
                where = " &8(nearest " + Math.round(near.distance) + " blocks " + direction(eye, hit) + ")";
            }
            LogicText.send(player, (StashRadarLists.enough(e.amount, stored, mine[i]) ? " &a+ &f" : " &c- &f") + e.name + "&7: "
                    + StashRadarLists.status(e.amount, stored, mine[i]) + where);
        }
        // Only worth a line when one place has several of them.
        if (!places.isEmpty() && places.get(0).kinds() > 1) {
            StashRadarLists.Place best = places.get(0);
            line(player, "list-best", " &7Start {where} at &f{x}, {y}, {z}&7: it has {count} of them.",
                    "{where}", ContainerSearch.GROUND.equals(best.where) ? "on the ground" : "in " + ItemNames.prettyName(best.where),
                    "{x}", String.valueOf(best.x), "{y}", String.valueOf(best.y), "{z}", String.valueOf(best.z), "{count}", String.valueOf(best.kinds()));
        }
        if (!hits.isEmpty()) {
            guideButton(player, hits.size());
        }
    }

    /** Matches everything on a list. */
    static ContainerSearch.Matcher any(final List<ListEntry> list) {
        return new ContainerSearch.Matcher() {
            @Override
            public boolean test(org.bukkit.inventory.ItemStack stack) {
                for (ListEntry e : list) {
                    if (e.match.test(stack)) {
                        return true;
                    }
                }
                return false;
            }
        };
    }

    /** Short sound for the searching player only (off unless they or the server turn it on). */
    static void sound(Player player, Settings.Look look, boolean found) {
        if (look.sound && look.volume > 0f) {
            try {
                player.playSound(player.getLocation(), "entity.experience_orb.pickup", look.volume, found ? 1.6f : 0.6f);
            } catch (Throwable ignored) {
                // never break a search over a sound
            }
        }
    }

    // ---------------------------------------------------------------- /find favorites

    PlayerFavorites favorites() {
        return favorites;
    }

    private boolean favorites(Player player, String[] args) {
        int max = config.getInt("max-favorites", 20);
        if (max <= 0) {
            msg(player, "favorites-off", "&7Favorites are turned off on this server.");
            return true;
        }
        UUID id = player.getUniqueId();
        List<String> mine = favorites.get(id);
        String last = PlayerFavorites.clean(lastQuery.get(id));
        if (args.length == 0) {
            if (mine.isEmpty() && last == null) {
                msg(player, "favorites-empty", "&7No favorites yet. Search for something, then use &f/find favorites add&7.");
                return true;
            }
            msg(player, "favorites", "&7Your favorite searches (click one to search):");
            for (String q : mine) {
                player.spigot().sendMessage(PlayerFavorites.line(q));
            }
            if (last != null && !mine.contains(last)) {
                player.spigot().sendMessage(PlayerFavorites.saveLine(last));
            }
            return true;
        }
        String rest = join(Arrays.asList(args).subList(1, args.length), " ");
        if (args[0].equalsIgnoreCase("add")) {
            String q = args.length > 1 ? PlayerFavorites.clean(rest) : last;
            if (q == null) {
                msg(player, "favorites-usage", "&7Usage: &f/find favorites&7, &f/find favorites add [search]&7, &f/find favorites remove <number>&7, &f/find favorites <number>");
            } else if (mine.contains(q)) {
                msg(player, "favorites-known", "&f{search} &7is already a favorite.", "{search}", q);
            } else if (favorites.add(id, q, max)) {
                msg(player, "favorites-added", "&7Saved &f{search}&7. Click it any time in &f/find favorites&7.", "{search}", q);
            } else {
                msg(player, "favorites-full", "&7You already have {max} favorites. Remove one first.", "{max}", String.valueOf(max));
            }
            return true;
        }
        if (args[0].equalsIgnoreCase("remove") && args.length > 1) {
            String gone = favorites.remove(id, rest);
            if (gone == null) {
                msg(player, "favorites-missing", "&7That isn't one of your favorites.");
            } else {
                msg(player, "favorites-removed", "&7Removed &f{search}&7 from your favorites.", "{search}", gone);
            }
            return true;
        }
        if (args.length == 1 && args[0].matches("\\d+")) {
            String q = PlayerFavorites.pick(mine, args[0]);
            if (q == null) {
                msg(player, "favorites-missing", "&7That isn't one of your favorites.");
                return true;
            }
            String[] words = q.split(" ");
            return words[0].toLowerCase().startsWith("favo") ? true : find(player, words);
        }
        msg(player, "favorites-usage", "&7Usage: &f/find favorites&7, &f/find favorites add [search]&7, &f/find favorites remove <number>&7, &f/find favorites <number>");
        return true;
    }

    private List<String> favoritesTab(CommandSender sender, String[] args) {
        List<String> out = new ArrayList<String>();
        List<String> mine = sender instanceof Player ? favorites.get(((Player) sender).getUniqueId()) : new ArrayList<String>();
        if (args.length == 2) {
            out.addAll(Arrays.asList("add", "remove"));
        }
        if (args.length == 2 || (args.length == 3 && args[1].equalsIgnoreCase("remove"))) {
            for (int i = 1; i <= mine.size(); i++) {
                out.add(String.valueOf(i));
            }
        } else if (args.length == 3 && args[1].equalsIgnoreCase("add")) {
            return ItemNames.suggest(args[2], 40);
        }
        String typed = args[args.length - 1].toLowerCase();
        List<String> fits = new ArrayList<String>();
        for (String s : out) {
            if (s.startsWith(typed)) {
                fits.add(s);
            }
        }
        return fits;
    }

    // ---------------------------------------------------------------- /find settings

    private boolean settings(CommandSender sender, String[] args) {
        if (!(sender instanceof Player)) {
            msg(sender, "players-only", "&cOnly players can use /find.");
            return true;
        }
        Player player = (Player) sender;
        if (!config.getBoolean("allow-player-settings", true)) {
            msg(player, "settings-off", "&7This server uses one look for everyone.");
            return true;
        }
        java.util.Map<String, String> mine = looks.get(player.getUniqueId());
        if (args.length == 0) {
            menu.open(player);
            return true;
        }
        String sub = args[0];
        if (sub.equalsIgnoreCase("reset")) {
            looks.put(player.getUniqueId(), new java.util.LinkedHashMap<String, String>());
            msg(player, "settings-reset", "&7Your look is back to the server's defaults.");
            return true;
        }
        if (sub.equalsIgnoreCase("theme") && args.length > 1) {
            Settings.Theme t = Settings.theme(args[1]);
            if (t == null) {
                msg(player, "settings-bad", "&7{value} isn't a valid {setting} ({allowed}). Nothing changed.",
                        "{value}", args[1], "{setting}", "theme", "{allowed}", themeIds());
                return true;
            }
            mine.put("highlightColor", t.outline);
            mine.put("glowColor", t.glow);
            mine.put("chatColor", t.chat);
            looks.put(player.getUniqueId(), mine);
            msg(player, "settings-set", "&7{setting} set to &f{value}&7.", "{setting}", "theme", "{value}", t.id);
            return true;
        }
        Settings.Setting setting = Settings.find(Settings.LOOK, sub);
        if (setting == null || args.length < 2) {
            msg(player, "settings-usage", "&7Usage: &f/find settings&7, &f/find settings <setting> <value>&7, &f/find settings theme <name>&7, &f/find settings reset");
            return true;
        }
        String value = join(Arrays.asList(args).subList(1, args.length), " ");
        if (value.equalsIgnoreCase("default")) {
            mine.remove(setting.key);
        } else {
            String ok = setting.normalize(value);
            if (ok == null) {
                msg(player, "settings-bad", "&7{value} isn't a valid {setting} ({allowed}). Nothing changed.",
                        "{value}", value, "{setting}", setting.key, "{allowed}", setting.describe());
                return true;
            }
            int max = Math.max(config.getInt("highlight-seconds", 12), config.getInt("max-highlight-seconds", 60));
            if (setting.key.equals("highlightSeconds") && Integer.parseInt(ok) > max) {
                ok = String.valueOf(max);
            }
            mine.put(setting.key, ok);
            value = ok;
        }
        looks.put(player.getUniqueId(), mine);
        msg(player, "settings-set", "&7{setting} set to &f{value}&7.", "{setting}", setting.key, "{value}", value);
        return true;
    }

    private static String themeIds() {
        List<String> ids = new ArrayList<String>();
        for (Settings.Theme t : Settings.THEMES) {
            ids.add(t.id);
        }
        return join(ids, ", ");
    }

    /** Null = every container: the setting is off, the player has the bypass permission, or no claim plugin runs. */
    ContainerSearch.Access access(Player player) {
        return !config.getBoolean("skip-claimed-containers", true) || player.hasPermission("stashradar.bypass.claims")
                ? null : Claims.of(player, getLogger());
    }

    ContainerSearch.Options options(boolean includeLocked) {
        List<String> containers = config.getStringList("containers");
        if (containers.isEmpty()) {
            containers = Arrays.asList("CHEST", "TRAPPED_CHEST", "BARREL", "SHULKER_BOX");
        }
        return new ContainerSearch.Options(containers, config.getBoolean("search-inside-shulker-items", true), includeLocked,
                config.getBoolean("search-item-frames", true), config.getBoolean("search-dropped-items", true));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (command.getName().equalsIgnoreCase("stashsync")) {
            return Collections.emptyList();
        }
        if (command.getName().equalsIgnoreCase("stashradar")) {
            if (args.length == 1) {
                List<String> out = new ArrayList<String>();
                for (String s : new String[]{"help", "reload"}) {
                    if (s.startsWith(args[0].toLowerCase())) {
                        out.add(s);
                    }
                }
                return out;
            }
            return Collections.emptyList();
        }
        if (args.length == 1) {
            if (args[0].startsWith("#")) {
                return Tags.suggest(args[0], 40);
            }
            List<String> out = new ArrayList<String>();
            for (String s : new String[]{"help", "all", "damaged", "enchanted", "held", "list", "look", "name", "next", "place", "refill", "stop", "favorites", "settings"}) {
                if (!args[0].isEmpty() && s.startsWith(args[0].toLowerCase())) {
                    out.add(s);
                }
            }
            out.addAll(ItemNames.suggest(args[0], 40));
            return out;
        }
        if (args[0].equalsIgnoreCase("favorites") || args[0].equalsIgnoreCase("favourites")) {
            return favoritesTab(sender, args);
        }
        if (args[0].equalsIgnoreCase("all")) {
            String typed = args[args.length - 1];
            return typed.startsWith("#") ? Tags.suggest(typed, 40) : typed.matches("\\d+x?") ? Collections.<String>emptyList() : ItemNames.suggest(typed, 40);
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("enchanted") || args[0].equalsIgnoreCase("damaged"))) {
            List<String> out = new ArrayList<String>();
            for (String s : args[0].equalsIgnoreCase("enchanted") ? Gear.known() : Arrays.asList("10%", "25%", "50%", "100%")) {
                if (s.startsWith(args[1].toLowerCase())) {
                    out.add(s);
                }
            }
            return out;
        }
        if (args[0].equalsIgnoreCase("place") && args.length == 2) {
            List<String> out = new ArrayList<String>();
            for (String s : new String[]{"all", "held"}) {
                if (s.startsWith(args[1].toLowerCase())) {
                    out.add(s);
                }
            }
            if (!args[1].isEmpty()) {
                out.addAll(ItemNames.suggest(args[1], 40));
            }
            return out;
        }
        if (args[0].equalsIgnoreCase("list")) {
            List<String> out = new ArrayList<String>();
            for (String s : new String[]{"by:count", "by:name", "by:places", "r8", "r16", "r32"}) {
                if (s.startsWith(args[args.length - 1].toLowerCase())) {
                    out.add(s);
                }
            }
            return out;
        }
        if (args[0].equalsIgnoreCase("settings")) {
            return settingsTab(args);
        }
        if (args.length == 2 && (Arrays.asList("held", "look", "refill").contains(args[0].toLowerCase()) || ItemNames.find(args[0]) != null || (args[0].startsWith("#") && Tags.matcher(args[0]) != null))) {
            int max = Math.max(1, config.getInt("max-range", 32));
            List<String> ranges = new ArrayList<String>();
            for (int r : new int[]{8, 16, 24, 32, 48, 64}) {
                if (r <= max && String.valueOf(r).startsWith(args[1])) {
                    ranges.add(String.valueOf(r));
                }
            }
            return ranges;
        }
        return Collections.emptyList();
    }

    private static List<String> settingsTab(String[] args) {
        List<String> options = new ArrayList<String>();
        if (args.length == 2) {
            options.add("reset");
            options.add("theme");
            for (Settings.Setting s : Settings.LOOK) {
                options.add(s.key);
            }
        } else if (args.length == 3) {
            if (args[1].equalsIgnoreCase("theme")) {
                for (Settings.Theme t : Settings.THEMES) {
                    options.add(t.id);
                }
            } else {
                Settings.Setting s = Settings.find(Settings.LOOK, args[1]);
                if (s != null) {
                    if (s.choices != null) {
                        options.addAll(s.choices);
                    } else if (s.kind == Settings.Kind.BOOL) {
                        options.addAll(Arrays.asList("on", "off"));
                    } else if (s.kind == Settings.Kind.COLOR || s.kind == Settings.Kind.GLOW_COLOR) {
                        options.add("#FF8800");
                    } else {
                        options.add(s.def);
                    }
                    options.add("default");
                }
            }
        }
        List<String> out = new ArrayList<String>();
        String typed = args[args.length - 1].toLowerCase();
        for (String o : options) {
            if (o.toLowerCase().startsWith(typed)) {
                out.add(o);
            }
        }
        return out;
    }

    // ---------------------------------------------------------------- helpers

    /** "north-east", "below", ... from the player to the container. */
    static String direction(Location from, ContainerSearch.Hit hit) {
        double dx = hit.x + 0.5 - from.getX();
        double dy = hit.y + 0.5 - from.getY();
        double dz = hit.z + 0.5 - from.getZ();
        double flat = Math.sqrt(dx * dx + dz * dz);
        if (flat < 1.5) {
            return dy > 0 ? "above you" : "below you";
        }
        String[] names = {"south", "south-west", "west", "north-west", "north", "north-east", "east", "south-east"};
        // Minecraft: +z is south, +x is east. atan2 gives 0 for south when using (-dx, dz).
        double angle = Math.toDegrees(Math.atan2(-dx, dz));
        int index = (int) Math.round(((angle % 360) + 360) % 360 / 45.0) % 8;
        String dir = names[index];
        if (dy > 3) {
            dir += ", up";
        } else if (dy < -3) {
            dir += ", down";
        }
        return dir;
    }

    private String prefix() {
        return config.getString("messages.prefix", "&8[&aStash Radar&8]");
    }

    void msg(CommandSender to, String key, String fallback, String... replacements) {
        accented(to, "&a", key, fallback, replacements);
    }

    /** With the player's own chat color in place of the green (&a); the default green changes nothing. */
    void accented(CommandSender to, String accent, String key, String fallback, String... replacements) {
        String text = config.getString("messages." + key, fallback);
        if (!"&a".equals(accent)) {
            text = text.replace("&a", accent);
        }
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            text = replacements[i].isEmpty() ? text : text.replace(replacements[i], replacements[i + 1]);
        }
        LogicText.send(to, "&a".equals(accent) ? prefix() : prefix().replace("&a", accent), text);
    }

    /** Like msg, without the [Stash Radar] prefix (for the lines under the answer). */
    private void line(CommandSender to, String key, String fallback, String... replacements) {
        String text = config.getString("messages." + key, fallback);
        for (int i = 0; i + 1 < replacements.length; i += 2) {
            text = replacements[i].isEmpty() ? text : text.replace(replacements[i], replacements[i + 1]);
        }
        LogicText.send(to, text);
    }

    private static String join(List<String> parts, String sep) {
        StringBuilder sb = new StringBuilder();
        for (String p : parts) {
            if (sb.length() > 0) {
                sb.append(sep);
            }
            sb.append(p);
        }
        return sb.toString();
    }
}
