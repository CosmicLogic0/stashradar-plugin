# Stash Radar for Paper changelog

## 1.13.0

### New
- **Where does this go?** Hold an item and type `/find place`: the container that already has the most of it lights up, and the chat says how many are in there and how many more fit.
- **Put away a whole inventory:** `/find place all` sorts everything the player carries (not the hotbar, not what they wear): "64 Cobblestone, 32 Dirt in Barrel", chest by chest. `/find place oak planks` works for any item.
- **Full chests are taken into account:** when the best chest has no room left, the rest goes to the next one. When nothing like it is stored yet, `/find place` suggests a chest with the same sort of things (other planks for planks), or the one with the most free slots.
- **One chest after the other:** click **[Take me from one to the next]** or type `/find next`. The line above the hotbar says what to put in, and as soon as it's in, the next container lights up.
- **With the mod:** players who have Stash Radar 1.13.0 get a key for it, and can point at any item in their inventory.

### Improved
- Claims and locked containers are respected: a container the player may not open is never suggested.
- Different potions and tipped arrows are told apart, and a shulker box is never sent into a shulker box.
- Tab completion knows `/find place`, `all`, `held` and every item name. The two new messages can be changed in `config.yml`.

### Fixed
- Nothing was broken in 1.12.0 that we know of.

## 1.12.0

### New
- **Search by enchantment:** `/find enchanted mending` finds every book, tool and piece of armor with Mending, inside shulker boxes too. `/find enchanted sharpness 4` finds Sharpness IV or better, `/find enchanted` everything that's enchanted.
- **See what's on it:** under each result the player sees the item: "Diamond Sword: Sharpness IV, Unbreaking III, Mending".
- **Find gear that needs repairing:** `/find damaged` finds tools, weapons and armor with less than 25% left, and says how much is left. `/find damaged 50%` sets another limit.
- **In lists:** `/find all enchanted mending, enchanted silk touch, 64 torch`. (In a list, write the level as V or 5+.)
- **With the mod:** players who have Stash Radar 1.12.0 can type "mending" or "sharp 4" in the search screen, and the matching slots light up in the chest.

### Improved
- Tab completion suggests the enchantments of the server's Minecraft version. Enchantments from data packs are found by typing their name.
- "protection" finds only Protection, not Fire or Blast Protection.

### Fixed
- Nothing was broken in 1.11.0 that we know of.

## 1.11.0

### New
- **Everything stored nearby:** `/find list` shows every item in the chests, barrels and shulker boxes around the player, how many there are and in how many places.
- **Click a line** and every container that has the item lights up. No mod needed.
- **How much room is left:** the answer says how many slots are still free.
- **Pages, filter and order:** ten items per page with buttons to turn the page and to sort by amount, name or number of places. `/find list wood` shows only items with "wood" in the name, `/find list r32` looks 32 blocks far.
- **With the mod:** players who have Stash Radar 1.11.0 get the whole list on its new Storage screen, with icons and a bar for the free space.

### Improved
- Claims and locked containers are respected here too: what a player may not open isn't on their list, not even its free slots.
- Turning pages doesn't read the containers again, and the list has its own wait time (the same `cooldown-seconds`).
- **Server owners:** the new texts can be changed in `config.yml` (`stock`, `stock-room`, `stock-empty`, `stock-none`, `stock-tip`). They are added to your file automatically.

### Fixed
- Nothing was broken in 1.10.0 that we know of.

## 1.10.0

### New
- **From one chest to the next:** after a search, `/find next` (or a click on **[Take me there]** in the chat) lights up only the nearest result. The line above the hotbar shows the way: "↗ 14 blocks, 5 up: 12 Diamond in Chest (2 more)".
- **Goes on by itself:** once the player takes the last item out, it sends them to the next container, until all of them are empty.
- **Skips what's gone:** each container is counted again before a player is sent there.
- **Empty chests go dark:** after any search, a container stops glowing once everything the player searched for is taken.
- `/find stop` turns the highlight off early.
- **Two new settings** in `config.yml`, `guide-bar` and `auto-next`. Players can choose for themselves in the `/find settings` menu.
- **With the mod:** players who have Stash Radar 1.10.0 can put **Next result** on a key, and their results HUD follows along.

### Improved
- `/find next` keeps a container lit for at least 30 seconds, but never longer than your `max-highlight-seconds`.
- **Server owners:** all new texts can be changed in `config.yml` (`next`, `next-last`, `next-button`, `stopped` and more). They are added to your file automatically.

There is no 1.9.0 of the plugin: that number was an update of the mod only.

## 1.8.0

### New
- **Find what you're holding:** `/find held` looks for more of the item in the player's hand. With empty hands it takes what they're looking at.
- **Find what you're looking at:** `/find look` takes the block, the item in an item frame or the item on the ground in front of the player.
- **Refill your hotbar:** `/find refill` looks for everything in the hotbar and off hand that isn't a full stack, all in one search, and tells the player how many are missing.
- **With the mod:** players who have Stash Radar 1.8.0 can point at an item in any chest or inventory and press K, or sneak and press K for the item in their hand.

### Improved
- Potions and tipped arrows are matched by their kind: holding a healing potion doesn't find every other potion.
- A renamed item in the hand finds all items of that kind, not only the ones with the same name.
- After `/find held` or `/find look`, `/find favorites add` saves the item itself, so the favorite keeps working whatever you hold later.
- Three new messages in `config.yml` that you can change: `held-none`, `look-none` and `refill-none`.

## 1.7.0

### New
- **Search a whole list at once:** `/find all diamond, 64 oak planks, #logs` looks for up to 9 items, tags or names in one search. Every container with any of them lights up, and the answer has a line for each item: how many are nearby and where the nearest one is.
- **Say how many you need:** put a number in front, like `64 oak planks`. The answer counts what's nearby, what the player carries and what's in their ender chest, and tells them what's missing: "40 nearby, you have 10, 14 of 64 missing".
- **Where to start:** if one container has several of the items, the answer names it first.
- **Saved lists:** `/find favorites` offers to save the last list, and one click searches it again.
- **With the mod:** players who have Stash Radar 1.7.0 can put a list together in its search screen and see every item with its count on the results HUD.

### Improved
- Favorites can be up to 200 characters long (was 100), so whole lists fit.
- Tab-complete works for every item in a list.
- **Server owners:** lists use the same cooldown, range limit, claims and locked-container rules as a normal search. The new messages (`list-found`, `list-none`, `list-best`, `list-too-long`) are added to your `config.yml` automatically.

## 1.6.0

### New
- **Respects claims:** on servers with **GriefPrevention** or **WorldGuard**, `/find` no longer shows containers the player can't open because they're in someone else's claim or region. Players you trust in your claim still find your chests. Tested with both plugins on Minecraft 1.20.1, 1.21.11 and 26.3.
- **Server owners:** `skip-claimed-containers` in `config.yml` turns this off. It's on by default and is added to your file automatically. Players with `stashradar.bypass.claims` (op) find everything, like before. Servers without a claim plugin notice nothing.

### Improved
- Outlines in another particle, size or spacing are now drawn by LogicLib Plugin, so all my plugins share the same particle code. They look the same.
- **Needs LogicLib Plugin 0.3.0 or newer.** With an older one the plugin turns itself off and the log says what to download.

## 1.5.0

### New
- **The mod's results HUD works on this server:** players who also have the Stash Radar mod 1.5.0 or newer can turn on its small results panel (item, how many, distance and direction to the nearest one, time left) and it now works on Paper too.
- **Their look comes along:** the colors, particle and sound they picked in the mod's settings screen are used here. If they never changed anything in the mod, the look they made with `/find settings` stays.
- Players without the mod notice nothing: they get the same chat answer as before. `allow-player-settings: false` still gives everyone the same look.

## 1.4.0

### New
- **Favorite searches:** `/find favorites` shows the searches you saved. Click one to search again, or click the x to remove it. The list also offers to save your last search with one click.
- `/find favorites add` saves your last search, `/find favorites add name ore box` saves any search (a range at the end is kept too), `/find favorites 1` repeats the first one, and `/find favorites remove 1` removes it. All with tab-complete.
- Favorites are saved per player in `plugins/StashRadar/favorites.yml` and stay after a restart.
- **Server owners:** `max-favorites` in `config.yml` sets how many a player can save (20 by default, 0 turns favorites off). It's added to your file automatically.

## 1.3.0

### New
- **Items on the ground:** `/find` now also finds items that were dropped nearby, for example after a creeper blew up a chest. They get an outline and (on 1.19.4+) a small glowing box through walls, and the chat answer says "3 containers and 1 spot on the ground". Items in the same block count as one spot.
- **Server owners:** `search-dropped-items` in `config.yml` turns this off. It's on by default and is added to your file automatically.
- The `found` message can use `{places}` for that text. A message you already changed keeps working: `{containers}` still counts every result.

## 1.2.0: make it yours

### New
- **Every player picks their own look:** `/find settings` opens a chest menu. Nothing can be taken out of it; left click picks or raises, right click lowers, shift click goes back to the server's default. Choices are saved per player in `plugins/StashRadar/players.yml`.
- **Colors:** outline, glow and chat colors, as a hex code (`/find settings highlightColor #FF8800`) or from 7 themes: Radar (default), **Color-blind safe** (orange and sky blue), High contrast, Ocean, Sunset, Berry and Mono. On Minecraft 1.16+ the chat color is exact; older versions use the nearest chat color.
- **Outline:** the particle (dust, end rod, flame, soul flame, happy villager, crit, glow, spark), its size and spacing, and how long the highlight stays. Or thin **lines**, or **off** (glow and chat only). A particle the server version doesn't have is drawn as dust.
- **Glow color** of its own (default: the same as the outline, like before).
- **Sound** when results come in, with its own volume (off by default; only the searching player hears it). Turn the chat answer off if you like.
- **Owner limits** in `config.yml`: how often outlines are redrawn (`update-ticks`), the most particles per redraw with a custom look, the longest highlight a player may pick, and `allow-player-settings` to give everyone the same look.
- `/find settings <setting> <value>`, `/find settings theme <name>`, `/find settings reset`, with tab-complete.

### Improved
- Every setting in `config.yml` is checked when the server starts and on `/stashradar reload`. A bad value (wrong type, out of range, unknown choice) gives one warning naming the setting and uses its default; the rest of the file stays as it is.
- Old config files keep working, and every default is exactly the same as in 1.1.1. The default look still draws through LogicLib exactly like before.
- Tests: every setting and every menu button is tested on all 10 Paper versions (works, a bad value falls back, reset).

### Fixed
- `max-range` lower than `range` used to be accepted silently; it now gives a warning (searches still use at most `max-range`).

## 1.1.1

### Fixed
- Glow through walls (1.19.4+): the glowing copy of the container showed as a black box over the real one when you were a few blocks away. It now sits just inside the block, so only the glow outline shows.

## 1.1.0

### New
- **Search by name:** `/find name sword` finds every item with that text in its name, including renamed items and boxes.
- **Search by tag:** `/find #logs` finds a whole group of items, with tab-complete (Minecraft 1.13+).
- **Glow through walls** (Minecraft 1.19.4+): far-away results also glow through walls, in the highlight color. Only the searching player sees it; it's never saved and goes away when you get close.
- **Item frames** and the player's own **ender chest** are searched too.
- **Copper chests** (Minecraft 1.21.9+) are searched by default. Older config.yml files get them added if they search chests.
- `/find help` and `/stashradar help`.

### Improved
- The chat answer lists the 3 nearest containers with coordinates and distance.
- Outlines farther than 28 blocks use LogicLib's long-distance particles, so they don't disappear past 32 blocks.
- If a player asks for more than `max-range`, they're told which range was used. "Nothing found" suggests a bigger range.
- New messages can be changed in config.yml like the others.

### Fixed
- Asking for a range above the server's limit was cut down silently.

### Needs
- **LogicLib Plugin 0.2.0 or newer.** With an older one, Stash Radar says so in the console and turns itself off.

## 0.1.0
- First version: `/find <item> [range]` with per-player particle outlines, item-name tab-complete and "did you mean".
- Searches chests, trapped chests, barrels and shulker boxes (configurable), including shulker box items inside them.
- Configurable range, max range, cooldown, highlight time/color and outline limit. Locked containers are skipped.
- Paper 1.12.2 → 26.3 in one jar.
