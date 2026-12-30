![Stash Radar Plugin](https://raw.githubusercontent.com/CosmicLogic0/stashradar-plugin/main/docs/images/header-plugin.png)

**`/find diamond`. That's it.**

⚠️ Requires [LogicLib Plugin](https://www.curseforge.com/minecraft/bukkit-plugins/logiclib-plugin)

Your players lose things in chests all the time. **Stash Radar Plugin** lets them type `/find` and see exactly which nearby chests, barrels and shulker boxes have the item. **This is the server-plugin version of the [Stash Radar](https://www.curseforge.com/minecraft/mc-mods/stash-radar) mod.** Players need **no mods**: it works with a normal Minecraft client.

---

🧩 **One jar for Paper 1.12.2 to 26.4.1.**

## 🔥 What it does

### 🔎 /find with tab-complete
`/find diamond`, `/find oak log`, `/find minecraft:emerald 24`. Tab-complete suggests item names and tags, and a typo gets a "did you mean" list. `/find help` explains it all in the game.

### 📝 Search a whole list at once
`/find all diamond, 64 oak planks, #logs` lights up everything in one go and tells the player what's **still missing**: "40 nearby, you have 10, 14 of 64 missing". Save the list with `/find favorites`.

### ✨ Search by enchantment, or for worn-out gear
`/find enchanted mending` finds every book, tool and armor piece with Mending; `/find enchanted sharpness 4` wants level IV or better. The answer shows **what's on the item**. `/find damaged` finds gear that needs repairing.

### 📦 Everything stored nearby
`/find list` shows every item in the containers around the player, **how many there are, in how many places, and how many slots are still free**. Click a line to light up where it is, turn pages, sort, or filter with `/find list wood`. Containers in other players' claims are left out.

### 🧭 From one chest to the next
After a search, `/find next` takes the player to the nearest result with an **arrow and the distance above the hotbar**. Once they take the items out, it goes on to the next one by itself. Emptied chests stop glowing, and `/find stop` turns the light off.

### 🗃️ Where does this go?
Back from mining with a full inventory? `/find place all` lights up **the chests where everything belongs**: the ones that already have it and still have room. `/find next` leads from one to the next and says what to put in: "put 64 Cobblestone in Barrel". `/find place` does it for the item in the player's hand.

### 👆 Find what you hold, or refill your hotbar
`/find held` finds more of the item in the player's hand, `/find look` the block or item frame in front of them. `/find refill` looks for everything in the hotbar that isn't a full stack and says how many are missing.

### 🔤 Search by name or tag
`/find name sword` finds every item with "sword" in its name, **renamed items and boxes too**. `/find #logs` finds a whole group of items (Minecraft 1.13+).

### ✨ Outlines only the searcher sees, even through walls
Matching containers get a particle outline for a few seconds, sent to that one player only (no particle spam for everyone else). Far-away outlines stay visible past 32 blocks, and on **Minecraft 1.19.4+** far results also **glow through walls**. The glow is only shown to the searcher and is never saved.

### 🧭 Count, distance and direction
"Found 23 Diamond in 3 containers. Nearest: 6 blocks north-east." The 3 nearest containers are listed with their coordinates.

### 📦 Looks inside shulker boxes, item frames and the ender chest
Placed shulker boxes and shulker box items stored in chests both count. Items in **item frames** and **lying on the ground** are found too, the answer says how many are in the player's own **ender chest**, and **copper chests** (1.21.9+) are searched.

### 🛡️ Fair by default
The server reads the real containers in chunks that are already loaded (it never loads chunks). Locked containers are skipped unless a player has the bypass permission. A cooldown stops spam.

### 🏠 Respects claims
With **GriefPrevention** or **WorldGuard** on the server, `/find` skips containers the player can't open because they're in someone else's claim or region. Turn it off with `skip-claimed-containers: false`.

### ⭐ Favorite searches
`/find favorites` lists the searches a player saved. One click searches again.

### 🎨 Every player picks their own look 
`/find settings` opens a chest menu: color themes (including a **color-blind safe** one), outline style (particles, thin lines or off), the particle (dust, end rod, flame, soul flame, happy villager, crit, glow, spark), size, spacing, highlight time, glow on or off, the chat answer, and a sound with its own volume. Any exact color with `/find settings highlightColor #FF8800`. Choices are saved per player.

### ⚙️ You set the limits
Range, max range, cooldown, which containers are searched, item frames, ender chest, glow, the default look for everyone, how often outlines are redrawn, the particle limit, the longest highlight a player may pick, whether players may pick their own look at all, and every message: all in `config.yml`. A bad value never breaks anything: that one setting goes back to its default and the log says why. Ask for more than the max range and players are told which range was used.

## 🔐 Commands and permissions
- `/find diamond [range]`, `/find name sword`, `/find #logs`, `/find all diamond, 64 oak planks`, `/find held`, `/find look`, `/find refill`, `/find enchanted mending`, `/find damaged`, `/find list`, `/find place`, `/find place all`, `/find next`, `/find stop`, `/find help` (also `/stashfind`, `/sfind`): permission `stashradar.find`, everyone
- `/find settings`: the player's own look (chest menu); `/find settings <setting> <value>`, `/find settings theme <name>`, `/find settings reset`
- No cooldown: `stashradar.bypass.cooldown`, op
- `/find favorites`: your saved searches; `/find favorites add`, `/find favorites remove 1`
- Also search locked containers: `stashradar.bypass.locked`, op
- Also search containers in other players' claims: `stashradar.bypass.claims`, op
- `/stashradar reload`: `stashradar.admin`, op. `/stashradar help` lists the server commands.

## 📦 Requirements
- **Paper** 1.12.2, 1.16.5, 1.18.2, 1.19.2, 1.20.1, 1.21.1, 1.21.11, 26.1, 26.2, 26.3, 26.4, 26.4.1 (every one tested on a real server)
- **Requires [LogicLib Plugin](https://www.curseforge.com/minecraft/bukkit-plugins/logiclib-plugin) 0.3.0 or newer** (shared code for my plugins). The plugin won't start without it.
- Item tags need Minecraft 1.13+, the glow through walls needs 1.19.4+. Older versions get everything else.
- What's different from the mod: no search screen (tab-complete instead) and no modded containers. Everything else works the same. Players who also have the Stash Radar mod 1.5.0 or newer can use its results HUD on your server.

Source and bug reports: https://github.com/CosmicLogic0/stashradar-plugin

---

## ❤️ Support the plugin
![Help keep this mod alive](https://raw.githubusercontent.com/CosmicLogic0/stashradar-plugin/main/docs/images/donate.png)

Stash Radar is free. Donations keep it up to date with fixes, new Minecraft versions and new features. [Donate with PayPal](https://www.paypal.com/paypalme/DylanEMason) - any amount helps. Thank you!

---

## 🎮 Play on the creator's server
**Logic Survival** (`play.logicsurvival.fyi`) is the survival server run by the maker of this plugin. The plugin doesn't add anything to anyone's server list.

---

### 💬 Discord

Questions, bug reports or ideas? Join the CosmicLogic Discord: [**https://discord.gg/xD6zRFZ87P**](https://discord.gg/xD6zRFZ87P)
