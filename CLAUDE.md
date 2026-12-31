# Los Pitufos client

Fabric client mod for Minecraft 26.2 (unobfuscated, Mojang names, Java 25, Loom 1.20, Gradle 9.9). It ships only as a DLL, never as a JAR (the user's wish): `dll/compilar.bat`. Compile: `./gradlew compileJava`; run: `./gradlew runClient`.
JDK 25 lives at `C:/Users/user/.jdks/temurin25` (set via `org.gradle.java.home` in gradle.properties).
1.21.11 version of this same code: `./gradlew -p mc-1.21.11 compileJava`. It copies `src/` with the renames listed in `mc-1.21.11/build.gradle`; a file in `mc-1.21.11/src` replaces the one with the same path. After changing a file that has a copy there, change the copy too, then run `./gradlew -p mc-1.21.11 runClientGameTest` (same game tests, same `PITUFOS_ONLY`). 26.2 stays the main version.
`dll/` builds the whole mod as one injectable DLL from the same `src/` (`dll/compilar.bat`, see `dll/LEIA-ME.md`). It holds one payload per version (26.2, 1.21.11, 1.8.9; `dll/payload.gradle`, the version's own classes in `dll/mc-*`), woven in the game over the classes as the other mods left them: a hook on a call that a mod wraps finds no place ("Hook without a place" in the log), so prefer a point that stays, like the text next to it. The game's class loader has none of the mod's files: `Class.getResourceAsStream` only works because the weaver sends it to `Boot.resource`. `mc-1.8.9/` is a separate port: `modules/{combat,movement,misc,visual}` and the 12 modules of `modules/DrDonut` (the macros for DonutSMP's menus are not there). Eleven modules exist only in 1.8.9, by the user's wish: Scaffold, Eagle, AutoBlockIn, AutoTool (group BedWars), AutoClick, BlockHit, RodMacro, BedESP, AutoArmor, AutoSoup and AutoRecraft (group HG / SkyWars); `PITUFOS_TEST=bedwars` plays them. `PITUFOS_TEST=grim` with `GRIM_DIR=<server folder>` plays them against GrimAC on a local Paper 1.8.8 (port 25599, offline, alert format `FLAG %player% %check_name%%experimental% x%vl% %verbose%`, every `[alert]` at 1:1, stdin from `in.txt`, output to `server.log`, `src/uitest/grim/rival.py` running); the one on this PC is `build/grim-server/run.sh`. SafeCart and InstaCart are left out on purpose: a TNT cart on its rail hurts nobody there. In 1.8.9 a use packet has no rotation, so a silent rotation goes out one tick before the use. `./gradlew -p mc-1.8.9 runUiTest` plays the menu, with `PITUFOS_TEST=combat` the combat modules, with `misc` the misc ones, with `donut` the DrDonut ones, with `visual` the visual ones and their pictures in `build/uitest` (`PITUFOS_ONLY` works too). DLL and injector go to `dist/`. `dist/pitufos-linux` holds the same payloads for Linux: the GitHub workflow `linux` builds it from the pushed `dist/pitufos.dll` and tries it in the real game; after a new DLL run it (`gh workflow run linux`) and commit its artifact.
World geometry goes through `LevelRenderEvents.COLLECT_SUBMITS` + `submitCustomGeometry` (see `render/Render3D`).

## Layout
- `modules/{combat,movement,misc,visual,DrDonut}` — one package per GUI category (`module/Category`). See `docs/ORGANIZACAO.md` for placement. Register each module once in `ModuleManager`.
- `native/` — Rust cdylib (no dependencies, raw JNI). `cargo build --release` runs from Gradle (`buildNative`) and the DLL is bundled under `natives/`. Hot paths: `buildTargets` (ESP culling/fade/geometry) and `buildMenu` (menu drawing), `stepParticles` and `stepPetals` (menu). Every native call has a Java fallback (`TargetRenderer.drawJava`, `Backdrop.stepJava`, `gui/JavaMenu`); keep both identical when changing layouts (documented at the top of `native/src/lib.rs`).

- `config/Profiles` owns the files in `config/pitufosclient/` (index, one file per profile). With a Discord account linked (`gui/DiscordAvatar` reads it, `config/Account` keeps it, same file in `mc-1.8.9`), `JsonFiles.dir()` is `~/.pitufosclient/<id>/…` for every game folder of the PC; development runs use `pitufos-account/` in the run folder instead; `command/PitufosCommands` has `/profile`. Commands, files and user-facing rules are in `README.md`.
- `./gradlew check` runs `SelfCheck` (Name Protect patterns, profile matching, combat math); `cargo test` in `native/` checks the geometry.
- `./gradlew runClientGameTest` plays the combat techniques in a real game against a second server player (`src/gametest`, own world in `build/run`, about 4 minutes). `PITUFOS_ONLY=AutoCobweb,DTap` limits it to some scenarios.
- `PITUFOS_ONLY=Frames` measures what each visual module adds to a frame (off and on in turns: whole frame, CPU, GPU, allocation) and toggles them all 800 times; it checks nothing and runs only when named. `PITUFOS_FRAMES=<parts of the names in LOADS, toggling>` picks some, `PITUFOS_SIZE=854x480` the window. Measure before and after a change to anything that draws, one run at a time.
- `DonutGameTest` plays the DrDonut macros against a stand-in for DonutSMP: `PITUFOS_ONLY=Donut` runs all, `PITUFOS_ONLY=DonutPay,DonutOrders` some.
- Multi-step DrDonut modules extend `modules/DrDonut/Macro`: `run()` reads top to bottom on its own thread, which only runs while the game thread waits in `onPreTick` (`Script`). Screens, packets and clicks go through its helpers. Packet hooks: `Module.onPacket`, `onPacketApplied`, `onSend`.
- `DRAY_DIR="<folder with drayic-bots-*.jar and map/Dray Map>" ./gradlew runClientGameTest` plays drills of the Drayic practice map instead (`DrayicGameTest`), each with the module off and on; the map counts the points.
- Menu texts have two languages (`GuiSettings.LANGUAGE`, `config/Lang`): the code keeps the English text, `assets/pitufosclient/pt.json` maps each setting name, mode, header and description to Portuguese, for every version. Module names stay English. A new or changed text needs its line there: the `Language` game test and `runUiTest` name the missing ones, and the game test the ones too long for their row.
- A module that draws something shows it above its settings: `previewHeight`/`drawPreview`, with the pieces of `gui/Preview` and the drawing code of the module itself. Its background is a picture that `art/preview/scenes.py` renders in Blender (night, cave, nether, map).
- Two menus in every version, same modules and input: `gui/ClickGuiScreen` (classic) and its subclass `gui/PitufosV2Screen` (flower), chosen by `GuiSettings.V2`; open them with `ClickGuiScreen.open()`. Both draw through `gui/MenuBatch`, one element per frame: use `UiAtlas`/`MenuBatch.clip`, and call `MenuBatch.flush` before drawing anything else (items, skins, vanilla text).
- Disguise and Cosmetics are in no list: they have the page `Drawer.COSMETICS` (`ClickGuiScreen.drawCosmetics`, `onShelf`), next to Configs and Settings by the user's wish. Its cards come from `textures/gui/cosmetics.png`: run `art/cosmetics/pictures.py` after a new or changed model.
- The filter icons above a list in v2 come from `module/Section.of`; the copy in `mc-1.8.9` also has BedWars and HG / SkyWars, by the group; `Category` stays the folder.
- The `group` of a module is its header in the list, a key of `ClickGuiScreen.GROUPS`; in Combat it is the game mode (Crystal, Cart, Spear x Mace, UHC, Nether Pot, Sword). User-facing times are in ms (`CombatRules.ms`), ticks only inside the code.
- `Module.addBindMode()` gives a module the Hold/Toggle row; modules that their key starts (`Combo.keyed()`, AutoHitCrystal) do not take it.
- Multi-step combat modules extend `modules/combat/Combo` (one sequence at a time, tick limit, cancel, swap back). Movement keys go through `KeyTaps`. Combat modules keep Prestige's rows, order and default values, times in ms; rows of our own go below `addExtras()`. `addBindMode()` comes first: a header in the first row turns the headers into pages. `HitSelect` runs first in `ModuleManager`, before anything that takes the player's clicks; `AntiMisclick` runs after them.

- `cosmetics-worker/` is the Cloudflare Worker behind `Online` (D1 tables; players proved through the chat certificate Mojang signs, since Mojang answers Cloudflare with 403). Every open client says so once a minute (`POST /sync`) and gets back what the others show and whether the staff blocked it; on closing it says goodbye, and 150 s of silence count as closed. `Online`, `SharedCosmetics`, `AccountCertificate` and `SharedRole` are the same files in `mc-1.8.9`; development runs talk to nobody (`Online.url` is empty). Skin of Disguise and role of FakeRole only reach friends. A block pauses every module (`ModuleManager.guard`, `gui/BlockNotice`). The staff panel is a web page of the Worker (`/staff`, by the user's wish), with Discord's login and the table `staff`; the menu only has the button. Test: `./gradlew selfCheck`, which writes a signed request, then `node --test` in the folder; `node local.mjs` runs it on this PC (`/test/login`), and `PITUFOS_WORKER=http://127.0.0.1:8787` makes the game test `Online` end on it. Deploy steps are in its `wrangler.toml`.

## Working rules (from the user)
- **Publish every change**: when a change is done and its checks pass, commit it and `git push origin HEAD:main` without asking. Look at the diff for tokens and personal data first; never force-push.
- **Look at silent modules from outside (F5)**: a new or changed module that turns the head (silent rotation, like Silent Aura) is played in third person before it counts as done. The model's head has to turn to the target and come back, while the camera stays where the player looks. Measure it and look at the picture: `OwnHead` in `CombatGameTest` does both, `SilentAura` in the 1.8.9 `CombatTest` takes the picture; add the module there.
- The same goes for everything else that shows on the player's body: arm swing, item in hand, raised shield, armor, cape.

## Performance rules
- No per-frame allocations in `onRender3d` / `Render3D` (no `new Vec3d`, `new Box`, varargs).
- Block-entity scans go through `render/ChunkScan` (per-chunk cache); apply range and toggles at render time.
- `buildTargets` writes Minecraft's own vertex formats; `BufferBuilderMixin` copies them in one block. Per-vertex `VertexConsumer` calls are only the fallback (shader mods, moved pose).
- Submit fills, lines and labels with their own `Render3D` order. Vanilla batches one order in a HashMap, so the draw order inside it is random per start.
- On an integrated GPU corners cost more than pixels. Models of `CosmeticModel` are written in one block (`ModelVertices`) without the backs of closed bodies (`shown`), and their outline takes only the silhouette. `art/cosmetics/export.py` marks a model `closed` when its bodies have no holes of their own.
- Cull by distance and camera side (`EspDraw.View`) before emitting geometry.

## Combat rules (Grim)
Apply to everything in `modules/combat` and to any module that attacks, clicks, rotates or swaps slots. The name in parentheses is the Grim check each rule avoids. `CombatRules` and `SlotSwap` have the shared pieces; use them instead of new ones.
**The user's delay wins**: every delay slider goes down to 0, and 0 ms acts in the next possible tick. The default is Prestige's value. No hidden minimum waits, no waiting for attack charge, no pausing while the player walks, attacks or is knocked back.
1. **Packet order** (`Post`, `RotationPlace`): attack, item use, interaction and rotation happen in `onPreTick`, before the tick's `flying` packet. `onTick` runs after it and only finishes state; it never sends a new rotation, attack or interaction.
2. **Slot and click** (`MultiActionsC`, `PacketOrderE`):
   - A module swaps and then clicks, never the other way around in one tick: the swap back waits for the next tick, also with `Silent`. `SlotSwap.back` queues it by itself while `CombatRules.canSwitchSlot()` is false; a new way to click sets `CombatRules.clicked`.
   - Modules that click the inventory by themselves do it only while the player stands still. Hotbar swaps have no such limit.
3. **Timer** (`TimerLimit`): at most one click per module and tick, never two `USE_ITEM`. Count delays in ticks (`CombatRules.ticks`), not `nanoTime`/`getMillis`.
4. **Movement** (`Simulation`, `Phase`):
   - Never freeze or restore keys for a tick (`setDown(false)` + `KeyMapping.setAll()`); never write position or velocity.
   - Before placing a block, check it against the player's hitbox and path (`CombatRules.spot`); if they intersect, postpone.
5. **Placement** (`AirLiquidPlace`): send `USE_ITEM` only with the real vanilla `hitResult`, `Type.BLOCK`, on the intended block and inside `blockInteractionRange()`. Detonate anchors with a non-block item when possible, so Grim does not simulate a ghost block.
6. **Explosion** (`AntiExplosion`): keep vanilla knockback. Never detonate in the same tick as a placement. Never leave the blast radius through packets.
7. **Reach**: respect `entityInteractionRange()` and `blockInteractionRange()`.
8. **Automation**: servers can still detect macro patterns, more so at 0 ms. Never promise "zero ban" in descriptions or docs.

## Memory: CPC (camada por camada)
`memory/Layers` owns every long-lived allocation. A layer loads lazily and is released as a whole when left: `WORLD` (ESP chunk caches + off-heap buffers; released on join/dimension change/disconnect and when a module is disabled), `GUI` (menu atlas, fog texture; released when the ClickGUI closes), `HEADS` (friend head textures; released when the Friends panel is left).
- New cache/texture/buffer? Register `Layers.onRelease(layer, ...)` where it is created and free it there. Off-heap buffers use `MemoryUtil.memAlloc/memFree`, not `allocateDirect` (the GC frees those too late).
- Release only from the client tick or input handlers, never while a frame's draw callback is queued.

## Ponytail (lazy-senior-dev rules)
Ponytail (https://github.com/DietrichGebert/ponytail) is a skill/plugin pack that pushes toward the smallest complete change: "the best code is the code you never wrote".
- Prefer deleting or reusing existing code over adding new code; no speculative abstractions.
- Make the smallest change that fully solves the task; don't refactor unrelated code.
- Install (type each as its own prompt in Claude Code):
  - `/plugin marketplace add DietrichGebert/ponytail`
  - `/plugin install ponytail@ponytail`
- Only install it from `DietrichGebert/ponytail` on GitHub. Needs `node` on PATH for its hooks.
