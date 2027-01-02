# Los Pitufos

Client for Minecraft 26.2, 1.21.11 and 1.8.9, injected as one DLL.

## Install

The client comes only as a DLL, for Minecraft 26.2, 1.21.11 and 1.8.9 (of DrDonut, 1.8.9 has the modules that need nothing from DonutSMP's newer game). Nothing goes into `.minecraft/mods`.

1. Start Minecraft and wait for its window.
2. Run `injector.exe` (download it once from `https://pitufos-cosmetics.pitufosclient.workers.dev/download/injector.exe`). It fetches the newest `pitufos.dll` by itself at every start, finds the running version, and with more than one game open asks which one.
3. Press **Right Shift** in a world to open the menu.

On Linux, run `pitufos-linux` (`/download/pitufos-linux`, `chmod +x` once) with the game open; it updates itself the same way. [`injetor/LEIA-ME.md`](injetor/LEIA-ME.md) explains the DLL and how to build it (in Portuguese). `./gradlew runClient` starts a test client.

## Module editor

Open the menu and type: the search is ready and lists the modules with those words in their name, from every category. If no name matches, it looks at game mode, category and description. **Ctrl+F** goes back to the search.
**Enter** opens the first result. Clear the search with **×** or **Esc** to see the selected module's category.

- **Grid | List** above the modules changes the layout of the list. In v2, the icons above the modules of a petal show only one section.
- Theme, colors and background are in **Appearance**. The **Custom** theme takes one color: its light tone (61.8% less saturation, 81% brightness) goes to switches and highlights, its dark tone (brightness x 0.382) to every surface, and the color itself to the top of the panels. **Gradient** sets how strong the change between them is (0% is one flat color); language, sounds and the menu switch are in **Settings**.

- Click a module to edit it. Use its switch or right-click its name to toggle it. The editor stays open at the same width.
- Modules that draw something in the world or on the screen show a preview above their controls, with your colors and sizes.
- The flower menu (v2) opens on the category and module where you closed it. **Esc** closes it at once; click outside a list or module to go one step back.
- Click a mode such as **Bind Mode** to open its dropdown. Click an option or use **↑** and **↓** followed by **Enter**. Click outside or press **Esc** to cancel.
- **Cosmetics**, above Configs, is the page of the Disguise and Cosmetics modules: two buttons at the top, each with its switch. Cosmetics has hats, face, back and shoulder; Disguise has your name and skin, and the capes. Click a card to wear it, drag the player at the right to turn it.
- Use the tabs above the controls to switch sections. Drag the ESP model to rotate it.
- Click a field to place the cursor, drag to select or double-click to select all. The usual clipboard shortcuts work. **Tab** and **Shift+Tab** move between visible fields.
- Click the number above a slider for an exact value: `2,26` stays 2.26, while dragging goes in steps. Milliseconds, clicks and counts stay whole. Use a decimal point or comma, or type a range like `20-40`. **Enter** applies valid edits and **Esc** cancels a draft.
- Click a hex code to type a color or its swatch for the color editor. Use `#RRGGBB` to keep opacity or `#RRGGBBAA` to change it. **Back** returns to the same section.
- Click the gear and then **Confirm** to restore the current module, color or interface settings.
- **Settings → Switch to Pitufos v2** changes the menu to a flower with one petal per category. Click a petal for its modules, or your head in the middle for the settings; in the list, a click switches a module and a right click opens its settings. The flower turns clockwise and stops while the mouse is on a petal; Reduce Motion keeps it still. Esc or a click outside goes one step back. **Switch to classic menu**, in the same place, goes back. Modules, keys and configs are the same in both, and loading or resetting a config keeps the menu you chose. The theme color tints the whole flower.
- **Settings → Language** shows the settings, their options and the descriptions in English or Portuguese. Module names stay in English. The search finds descriptions in the chosen language, and loading or resetting a config keeps it.
- **Appearance → Reduce Motion** removes the opening zoom, transitions and blinking caret, and freezes background effects. Menu blur follows Minecraft's own setting. **Fog** and **Particles** can be switched off independently.
- **Settings → Click Sound** sets the volume of the on/off switches in the menu; 0 is silent. A resource pack with `assets/pitufosclient/sounds/click.ogg` replaces the sound.

## Keybinds

| Action | Default |
|---|---|
| Open the menu | Right Shift (also in Options > Controls) |
| All modules, including `Sprint / Force Toggle` | Unbound |

**Keybinds**, below Settings in the menu, lists every module with its key; click a row to change it. You can also click a module in the menu, click its `Toggle Bind` row on the right and press a key or a mouse button (middle, 4, 5...).
Escape, Delete, Backspace or a right click clears it. Enter keeps the old key. Existing profiles keep their saved keys.

## Friends

Aim at a player and press **Shift + middle click** to add them. You can also type or paste a name in **Friends** and press Enter.
The same shortcut on a friend removes them, and so does the **x** beside a name. Your own account and duplicate names are excluded.

- **Nickname**: click a name in the list. It replaces the real name in chat, tab, the scoreboard, nametags and ESP, only on your screen.
- **The switch beside a name** makes one friend count as any other player, for a duel. **Use Friends** does that for all of them. Cosmetics, skin, name and role you show each other stay.

Combat modules skip friends and pause automated explosions near them. ESP draws them in **Friend Color** (or hides them with **Friends** off), and Base Finder ignores them.
Manual attacks still work. The client can only check players loaded in your world.

## Combat techniques

While the server gives you a ping of 300 ms or more, all combat modules are off and their binds do nothing. Below that they are back as you had them.

Use these only on worlds and servers that allow them. None of them promises a hit or a kill. "Bind" modules act once per key press, the others react to what you do.

Every category is split into sections; in Combat each one is a game mode. Crystal holds Auto Hit Crystal, Safe Anchor, Anchor Macro and Auto Totem; Auto Mace is in Spear x Mace: it swaps and smashes in one tick, after an axe hit on a raised shield (`Trigger` off only pulls out the mace). `Spear Reach` (off) falls with a spear from your hotbar in hand and swaps to the mace for the hit, which then reaches 4.5 blocks instead of 3; without attack charge, so the hit is no critical one if the spear came out just before. Auto Shield Breaker is in UHC and also takes an axe from your inventory. The others:

The rows, their order and their start values follow Prestige where it has the same module; what only this client has is below **Extras**. A profile saved earlier keeps its old values: the gear of a module puts the new ones in.

| Module | Mode | Start | What it does | Limits |
| --- | --- | --- | --- | --- |
| Auto Cart | Cart | shot with a Flame bow | rail, then TNT minecart in front of the arrow | needs a short draw: a full draw leaves your reach before the cart exists. `Turn Shot` turns the shot to a spot in reach when you aim at a player above or below; three blocks above the floor, none is |
| Xbow Cart | Cart | bind | rail, fire and TNT minecart next to the player closest to your crosshair, then the shot, `Switch Delay` apart | needs a loaded crossbow, flint and steel and floor for cart and fire in reach; the blast also hurts you |
| Auto Safe Cart | Cart | a TNT minecart that would deal `Min Damage` or more | puts a block between you and the cart, as Safe Anchor does for anchors. Auto Cart and Xbow Cart place it themselves, between the cart and the shot, and place no cart when none would leave `Max Damage` or less | needs a full block in the hotbar; with the bow, draw at most about 400 ms: a faster arrow arrives before the block |
| Spear Mace Double Tap | Spear x Mace | your charged spear hits while you fall | one mace hit | needs more than 1.5 blocks of fall |
| Instant Lunge | Spear x Mace | bind | swaps to a Lunge spear and jabs in the same tick, or as soon as the server takes it; press again to chain lunges | Minecraft allows no jab earlier than 250 ms before the full charge; the server decides the distance (Lunge level); no lunge in water, riding, gliding or hungry |
| Pearl Grappling | Spear x Mace | bind | throws a pearl at the player closest to your crosshair within `FOV`, optional mace hit | you arrive beside the player; it can miss a player who was launched or changed direction less than 0.35 s ago |
| Auto Pearl Catch | Spear x Mace | bind | throws a pearl up and a wind charge into it: you arrive about 20 blocks up, or 13 with `Wind Charge Delay` at 0; `Angle` adds distance | needs open sky; Minecraft's random spread makes some charges miss, more of them the higher you go |
| Anti Fall Damage | Spear x Mace | a fall of `Min Fall Distance` or more | throws a wind charge under you just before you land, so the fall does no damage | needs wind charges in the hotbar; waits while you have a mace and an enemy within `Mace Suppress Range` |
| Mace Prediction | Spear x Mace | an enemy with a mace | draws the flight, the landing and the way on the ground, with a circle for the reach of a hit and one for the knockback of a smash; the landing turns to `Danger Color` when a hit from there reaches you | not for gliding players; knows only what the server sent so far |
| Auto Mace Protect | Spear x Mace | a player who falls at you, with `Only Mace` only with one in hand | takes the shield from the hotbar or offhand, turns to them and holds it up until the danger is over | Minecraft's shield blocks only 250 ms after it goes up, and not for 5 s after an axe hit; waits while you eat or draw a bow |
| Quick Throw | Spear x Mace | one key per item | throws a pearl, wind charge or splash potion where you look and goes back to your slot | |
| Cobweb Placer | UHC | bind; `Auto` works by itself while on | `Manual` puts a web where you look, `Auto` where a player will be after `Lead Time`, `At Feet` at the feet of the player you look at | goes to `Switch Slot` afterwards, or to your slot with `Switch Back` at Original |
| Auto Drain | UHC | a water or lava source under your crosshair | scoops it with an empty bucket, or fills it with a cobweb without one; `Silent Aim` takes the closest source in reach | with `Swap` at None you have to hold the bucket |
| Instant Crossbow | UHC | bind | takes a loaded crossbow in hand, from the hotbar or the inventory, and puts it back after the shot or on the next press | from the inventory only while you stand still, or with `While Moving` |
| Auto Pot | Nether Pot | your health at or below `Health` | throws one splash potion of healing at your feet and goes back to your slot; the next one only after that one landed | hotbar potions only |
| Mace Pot | Nether Pot | a mace in your hotbar and no strength or speed | throws the splash potions at your feet, from the hotbar or the inventory | from the inventory only while you stand still, or with `While Moving` |
| Potion Refill | Nether Pot | your open inventory | fills empty hotbar slots with splash potions, one per tick | |
| Auto Jump Reset | Sword | a hit knocks you back | jumps in the same tick; Training only measures your timing | helps while you run at the attacker, not while standing |
| Hit Flick | Sword | charged sprint hit | sends the sprint knockback to one side, or towards you at 180° | your hit lands a few ticks later, once the head has turned; above 60° you step that way for a tick |
| W Tap | Sword | sprint hit on a player | lets go of W for `Hold Length` | |
| STap | Sword | hit on a player | presses S for `Hold Length` | |
| Aim Assist | Sword | your mouse moves near a player or crystal | turns the camera at `Speed`, or gliding with `Smoothen`; it lets go as soon as you pull the mouse away | with `Only On Rotate` on, does nothing while the mouse is still; the turn itself can be detected |
| Hit Select | Sword | your click on a player | holds the hit back until it deals damage and the player stands on the ground | forgets the click after 600 ms or when you look away |
| Triggerbot | Sword | a player under your crosshair | same rows and order as in Prestige: also hits crystals while you hold one, `Cooldown` (80 to 85%) is the attack charge a hit waits for, `Delay` starts when your crosshair arrives; never hits a raised shield; breaks shields with Auto Shield Breaker on | you aim; not with a spear |
| Kill Aura | Sword | a player in `Aim Range` and `Target FOV` | turns without moving your camera and hits | hits only in Minecraft's own reach; the turn itself can be detected |
| Swap Hit | Spear x Mace | your click on a player | hits with an axe on a shield, in a fall the mace that hurts this target most (Density or Breach, by its armor), else a Breach mace | the server decides the damage of a swapped hit |
| Predict Double Hand | Crystal | a crystal, a charged anchor, a falling mace or a hit near you would kill | holds a hotbar totem in your main hand until the danger is over | cannot know an enemy's strength potion; hits count only while your offhand has no totem |
| Totem Predict | Crystal | as Predict Double Hand, and a deadly fall | puts a totem from your inventory in hotbar slot 9 and holds it while something would kill you | fills slot 9 only while you stand still, or with `While Moving`; one kill it cannot see coming still kills |
| Anti Action | Crystal | your right click | drops clicks that open an ender chest, put glowstone on the ground, charge an anchor twice, fire a rocket on foot or hit a raised shield with a sword | |

Only in the 1.8.9 port. `Mode` is Legit or Blatant and `Chance` is how often it works at the first try, in the modules that have them:

| Module | Group | What it does | Legit / Blatant |
|---|---|---|---|
| Scaffold | BedWars | puts blocks under you while you walk; jump on the spot to build up | always Blatant, with `Chance` |
| Fast Bridge | BedWars | sneaks at the edge of a block, you walk and place; `Min Pitch` keeps it off while you look ahead | the Legit way to bridge |
| Auto Block In | BedWars | one key: walls and a roof around you | Legit turns the head step by step |
| Auto Tool | BedWars | takes the fastest tool of the hotbar for the block you break, with `Sword` also the best sword against players; `Keep Sword` leaves a sword in your hand | |
| Auto Armor | HG / SkyWars | wears the best armor of the inventory, one click at a time | Legit only with the inventory open; Blatant also with it closed, standing still |
| Auto Soup | HG / SkyWars | drinks a stew at `Health` or below, throws the bowl away and goes back to your slot; a second one right away at `Two Soups At` | only for servers with instant soup |
| Auto Recraft | HG / SkyWars | crafts new soups from half of your bowls and mushrooms, or cactus or cocoa where the server has that recipe, with `Soups Left` or fewer | Legit only with the inventory open, with a pause between the parts; Blatant also with it closed, standing still |
| Auto Clicker | Sword | clicks while you hold the attack button | Legit drifts around your CPS, is late now and then and, with `Bursts`, doubles a click |
| Block Hit | Sword | blocks with the sword for a moment after your hits, or with `When` at In Range again and again while an opponent is near | |
| Rod Macro | Sword | one key: casts the fishing rod and goes back to your slot, or with `Back To Sword` always to the sword | |
| Bed ESP | Visual / BedWars | beds, and above them the blocks that protect them and the distance | |

Other modules have rows of their own there: Hit Select `Hit Pause`, `Trade Wait`, `Only Sprinting` and `Swing Anyway`; W Tap `Stop Sprint`; Auto Pot `Two Potions At`; Potion Refill `Open Inventory` and `Distance Delay`; Hit Flick `Against Strafe`; Fast Place `Start After`; Anti Bot `Odd Names`, `Never Moved`, `Fake UUID`, `Sleeping` and `Min Age`.

**Bind Mode**, in every module that a key does not start, chooses between switching the module with its key and running it only while you hold the key.

- **Auto Totem → Hotbar Refill** (off) moves a totem from the hotbar to the offhand whenever the offhand is empty. It costs your attack charge, as the F key does.
- **Anti Suicide** in Anchor Macro and Auto Hit Crystal (on) skips an explosion that would kill you. A totem in your offhand counts as safe.
- **Anchor Macro** starts with every swap at None: hold glowstone to charge and anything else to detonate, or set the swaps to Swap or Silent. `Place Bind` places the anchor.
- **Auto Jump Reset** starts at `Chance` 50 and `Accuracy` 40, so most hits get no jump or a late one. 100 and 100 jumps in time for every hit.
- **Criticals Timing** in Triggerbot (off) and **Wait For Crits** in Kill Aura let go of W for a tick in the air, because Minecraft gives no crit to a sprinting player.
- Auto Mace, Spear Mace Double Tap, Instant Lunge and Pearl Grappling use the mace of the hotbar that hurts this target most: Density or Breach, by the height of the fall and its armor. With an axe in the hotbar they break a raised shield first and smash in the next tick; a very fast fall may leave no time for both.

Modules that turn your head without the camera turn it like a hand: fast at first, slower near the target. A turn of 90° takes about four ticks (200 ms), also with a delay of 0. Only what races something in flight turns at once: the shot of Insta Cart and the wind charge of Auto Pearl Catch.

Times are in milliseconds. The game acts once per tick (50 ms), so they round up to the next 50. Safe Anchor ignores anchors a layer or more above your feet.

## Quality-of-life modules

| Module | Where | What it does |
|---|---|---|
| Sprint | Movement / Ground | Auto sprints when you move forward. Toggle uses the sprint key or Force Toggle. Vanilla leaves control to the game. |
| Disguise | Cosmetics page | Edit your local name (tab, chat and scoreboard), skin and arms below your player. Pick a cape under Capes and choose Original to restore your own. Friends who use this client and have you on their list see the name and the skin too, the skin if it is that of a player or a texture of Mojang (not a PNG of yours or a NameMC skin link). |
| Name Hider | Misc / Privacy | Shows an alias instead of your name in chat, tab, the scoreboard and nametags. **Extra Names** hides more names, **Others** hides the other players, and **Exclude Friends** leaves your friends their names. Only on your screen. |
| FakeRole | Misc / Privacy | Puts a role before your name in chat, tab, the sidebar, your name tag (F5) and wherever else your name shows. It finds the roles the server uses by itself (tab, teams, sidebar, chat) and lists them above its settings: click one. Until then it takes the highest. **CustomRole** is optional and takes your own text; a click on the list clears it. You get no permission, and the game server notices nothing. Your friends who use this client see the role too. |
| No Jump Delay | Movement / Ground | Holding jump jumps again as soon as you land. **Cooldown** and **Variance** put some of the wait back. |
| Trident Boost | Movement / Air | Riptide pulls harder (**Boost**) and also works out of water. |
| Fast Place | Misc | Shorter wait between two uses of an item or block while you hold the key. **Variance** adds a random pause to each use. |
| Tracers | Visual / ESP | Lines to the other players, or arrows around the crosshair to those off the screen. |
| Name Tags | Visual / ESP | Name, ping, items, armor, health and distance in one panel. **Enchantments**: short names over every item, `Pro4` for Protection IV and `PP4` for Projectile Protection IV. **Totem Pops**: the `-2` behind a name means two totems lost since that player last died. Counts only while the module is on. |
| Zoom | Visual / World | Hold its key to zoom. The mouse wheel zooms further. |
| Custom FOV | Visual / World | Field of view from 30 to 160. The vanilla slider keeps its value. |
| Hit Effect | Visual / World | Particles where you hit someone, for as long as **Lifetime** says, and twice as many where another player loses a totem (**Totem Pop**). Only you see them. |
| Custom Crosshair | Visual / Screen | Cross, T, X, dot or circle, with your own size and color. |
| Cosmetics | Cosmetics page | 22 things to wear on your own player: hats and ears, goggles and headphones, backpack, quiver and wings, and a Mini-Me with your skin on one shoulder or both (not in 1.8.9). One of each kind at a time, over your armor, and each keeps its own size, color and, if it moves, speed; those for the back also have `Hide Cape`. The rows next to your player belong to the thing worn on the open shelf. What is on your back takes the place of an elytra you wear, and wings beat while you fly with it (not in 1.8.9, which has none). `Own Cape` takes a PNG file or a link to one; only you see it. While the module is on, players with this client see the rest, until you close the game: turn it off, or wear nothing, to stop that. **Show Others** (on) shows you theirs, up to 32 blocks away and with less detail from 5 blocks on, and the skin and role of players who have you as a friend. |
| CS Knife | Visual / Appearance | Your sword looks like a butterfly knife, karambit or katana in the color of its material, or like a `Karambit \| Urban Masked`. `H` inspects it, also in F5, hold it to keep going. Item Shader works on them. Only you see it. |
| Item Shader | Visual / Appearance | A glow, a thin outline and a sword trail on items, in the theme accent or your own colour. Not in 1.8.9. |
| Performance | Visual / Screen | Hides far mobs, items and block entities and draws half of the particles. **Scan Budget** limits the time of the block searches, **Show Stats** shows FPS and what the client costs. Players, crystals and projectiles always show. |
| Module List | Visual / Screen | Your active modules in a corner of the screen, with their mode. |
| Command Macro | Misc | Up to five keys, each sending its own command (`/home`) or chat message once per press. |
| Item Highlight | Visual | Marks items below 15% durability in the hotbar and in every slot. |
| Trajectories | Visual | Path and landing spot of the arrow, trident, pearl, potion or wind charge in your hand, and of pearls already in the air (**Pearls In Flight**). **Landing Tag**: how long such a pearl still flies and who threw it. All three arrows of Multishot. No water drag. |
| ESP | Visual / ESP | Other players through walls: glow, box, fill, 2D or skeleton, with a health bar if you want. |
| Storage ESP | Visual / ESP | **Machines** (off) also marks furnaces, dispensers, droppers, crafters and brewing stands. |
| Item ESP | Visual / ESP | Also the Block ESP: pick any block under **Items**, each with its own color, and it shows through walls. |
| Freecam | Visual / World | **Stop When Hit** (on) returns to your body on any damage, also from hunger or poison. |
| Free Look | Visual / World | Hold its key to look around while your player keeps facing, walking and hitting the old way. **Third Person** (on) shows you from behind. |
| Durability Numbers | Visual | `Durability: 1234 / 1561 (79%)` in tooltips. |
| No Blindness / No Nausea | Visual | Removes the screen effects. The potion effect itself stays. |

### Name Hider limits

It replaces names in text. Coordinates, the server address and held item names stay visible. Images, maps, signs and other mods are not touched.

### FakeRole

A role the server already writes before your name is replaced, not repeated; a line such as `Rank: VIP` on the sidebar changes too. With Disguise or Name Hider on, the role stands before the name they show. Roles that are only a picture in the server's own font cannot be listed. The role stays when a network moves you to another server (lobby to survival) and after a restart, with the color it had where you picked it, also where nobody has that role. For that your name stands in a team of its own, `fake_role_<name>`, that only your client knows; collisions and allies keep following the team of the server. It needs **ApplyToTab** and **ApplyToScoreboard** both on; with one of them off the role is still drawn. The game never draws your own name tag, so the module adds it in third person.

## DonutSMP

Everything in the DrDonut tab. Several modules act for you or change what your client sends: DonutSMP can notice that and ban you. `Air Stuck`, `No Fall`, `Speed Mine` and the macros are the most noticeable ones. Modules that only draw or warn send nothing.

| Group | Modules |
| --- | --- |
| Staff | `Staff Alert` (list of the staff online, found by itself from the rank before the name and its place in the tab list, plus your own names and tags, alarm when one is near, message when one hides; `Ask Server` also looks for vanished staff and sends requests for it), `Player Alert` (a stranger comes close: warn, leave or start Panic Pay), `Fake Stats` (only on your screen) |
| Bases | `Base Finder` (also refilled shafts and mined geodes), `Dark Chunks`, `Player Signals`, `Light Changes`, `Chunk Changes`, `Hidden Blocks`, `Render Toggle` |
| Spawners, Ores, Map | `Spawner Finder`, `Netherite Finder`, `Region Map` |
| Player | `Air Stuck`, `No Fall`, `Speed Mine`, `Trident Util`, `Anti Trap`, `Auto Relog` |
| Macros | `Ah Sell`, `Ah Sniper`, `Order Dropper`, `Auto Sell`, `Panic Pay`, `Tp Macro`, `Tp Kill Bot`, `Home Meta`, `Spawner Protect` |

- Macros never start with the game. Their key starts and stops them, and switching one off closes its menu.
- Items and prices are typed as `item = price`, for example `netherite_ingot = 1.5m, diamond_sword sharpness 5 looting 3 = 2m`. The price is for one item: the least you accept in `Ah Sell`, the most you pay in `Ah Sniper`. `sell_axe`, `shard_axe` and `drill` are DonutSMP's own tools.
- `Ah Sniper`, `Ah Sell` with `Restock By Order`, and `Panic Pay` spend or send your money. Try them with a small amount first.
- `Panic Pay` does not save who gets the money: type it again after every start.
- The macros read the menus of DonutSMP. When the server changes them, a macro stops with a message or does nothing.

## Commands

They run in your client and are never sent to the server. A server command with the same name is hidden by them.
In `rename`, `setserver` and `settag`, a name with spaces needs quotes (`"My base"`).

| Command | |
|---|---|
| `/profile create <name>` | New profile from the current settings |
| `/profile load <name>` | Switches to a profile |
| `/profile save` | Saves the current one |
| `/profile list` | Lists profiles, tags and servers |
| `/profile delete <name>` | Deletes one; `Default` always stays |
| `/profile rename <old> <new>` | Renames one |
| `/profile setserver <profile> <address>` | Loads it by itself on that server |
| `/profile settag <profile> <tags>` | Crystal, Sword, Legit, Blatant or your own, separated by commas |

A profile (config) holds module settings and keybinds. In the menu, open **Configs**. **Create** takes a name and, if you like, a description
and tags, and saves the current settings as a new config, for **Only me** or **Everyone**. **Mine** lists and searches the saved ones: **Load** switches to one,
**Edit** shows **Update** (overwrites it with the current settings), **Share with everyone** and **Delete**, which ask for a second click. **Public** lists what other players
shared: **Download** saves a copy in **Mine**, and your own ones have **Delete**. A shared config goes out without any text you typed (webhooks, names, item lists, commands) and without Disguise, FakeRole and Self Destruct. Sharing needs a
Minecraft account, 10 configs per player; 26.2 and 1.21.11 share one list, 1.8.9 has its own.
The gear at the top turns every module off and puts every setting and key back to default; your friends and saved configs stay.

A config you named changes only when you save it. What you change in between is kept for the next start and, if a server picked the config, for
your next visit. It is gone when another named config takes over, or when you load any config yourself. `Default` saves every change on its own, so a reset while it is active empties it.

When you join a server, the profile with its exact address wins, then the longest address contained in it. Without a match, the one you
chose stays; if you chose none it is `Default`.

## Files

Without a Discord account, everything is in `.minecraft/config/pitufosclient/` (`pitufosclient-1.8.9/` in 1.8.9):

| File | |
|---|---|
| `profiles.json` | Active profile, server addresses and friends |
| `live.json` | What was in use last in a profile other than `Default`, with the changes you did not save |
| `profiles/<name>.json` | One file per profile, with its description and tags. Copy it to share it; files dropped in here show up in the list. |

A broken file is renamed to `.corrupt` and the defaults are used. A file the disk refuses to open, for example because a backup tool holds it, stays as it is and is not saved over.
A module that has an error is switched off with a message, and the game goes on. The old `config/pitufosclient.json` is imported into
`Default` on the first start and left where it is.

### What the client sends

While the game is open, the client tells the server of the cosmetics (a Cloudflare Worker, `cloudflare/`) once a minute: your name and account id, the linked Discord account if there is one, what you wear, and the name and skin of Disguise and role of FakeRole for the friends who are on your server. When you close the game it says so, and the others see the real you again; after a crash that takes up to three and a half minutes. Your login token only goes to Mojang.

Cosmetics, skin and role need a paid account on both sides, and a game server that uses the real account ids.

### Staff panel

`Staff` in the menu opens the panel in the browser. It only shows for Discord accounts on the list of the staff, and the panel asks Discord itself who you are. It lists who has the client open, with their Discord and time online, and **Revogar** switches every module of a player off, with a reason and a duration. That player sees "Que isso fortin" at the top of the screen; the menu says why and until when, and **Appeal** opens a page to answer. The list is kept with the commands in `cloudflare/wrangler.toml`.

The names and Discord accounts in the panel are what each client says. "Conta não verificada" marks accounts Mojang does not know. A block follows the Minecraft account, and it works in the client: someone who changes the client or uses another account gets around it.

### Configs of a Discord account

**Settings → Sync Discord** opens the browser: authorize the app there and the client links to that account. From then on your configs, friends and
last settings belong to that account and are kept in `.pitufosclient/<account id>/` in your user folder (`C:\Users\<you>`):

- Every game folder and OneClient profile on this PC uses them, with the mod and with the DLL. 26.2 and 1.21.11 share the same configs; 1.8.9 has its own, because its keys and modules differ, and it uses the link made in another version.
- What a game folder already had is copied into the account once. If a name is taken by other settings, the copy gets a number (`Pvp 2`). The old files stay where they are.
- To change accounts, log in to the other one on discord.com in your browser and sync again. It has its own configs, and starts from the defaults the first time. The configs of the first account come back when you sync it again.
- The configs are not sent over the internet, except those you share with everyone, so another PC does not get them by itself: copy the account's folder there. With two games open at once, the last one to save wins.

## Manual test checklist

- [ ] In Auto, walk forward and check sprint starts. In Toggle, tap sprint, stop, then walk again. Tap again while moving to stop sprinting.
- [ ] Item Highlight: `/give @s diamond_pickaxe[damage=1400]` has a red border in the hotbar and inventory.
- [ ] Durability Numbers: `/give @s diamond_sword[damage=327]` shows `1234 / 1561 (79%)` once, also with F3+H.
- [ ] No Blindness / No Nausea: `/effect give @s blindness` and `nausea`: clear view, effect icons still there.
- [ ] Profiles: `/profile create A`, `/profile setserver A <address>`, join that server: A is active. Leave: `Default`.
- [ ] Name Hider: check TAB, your name tag (F5), chat and scoreboard. Turn it off: all text is back, old chat too.
- [ ] FakeRole: on a server with ranks, open it, click a role and check chat, TAB, sidebar and name tag (F5). Turn it off: the real rank is back.
- [ ] Keybinds: open a module, bind it to a key, to mouse button 4, then clear it with a right click.
