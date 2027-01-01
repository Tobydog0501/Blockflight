# Developing Blockflight

One codebase builds every supported Minecraft version and mod loader with [Stonecutter](https://stonecutter.kikugie.dev/).
The code in `src/` is written for the newest version (26.3, Fabric). The few lines that differ on older versions sit in
`//? if` blocks:

```java
//? if >=26.1 {
player.sendOverlayMessage(message);
//?} else {
/*player.displayClientMessage(message, true);
*///?}
```

For each version, Stonecutter writes a copy of `src/` with the right blocks commented in and out to
`versions/<mc>/build/generated/stonecutter/`, and compiles that.

- **Versions:** the list lives in `settings.gradle.kts`: `1.21.11` and `26.3` (Fabric), `1.21.1-neoforge`,
  `1.21.11-neoforge` and `26.3-neoforge`, and `1.20.1-forge`.
- **Shared settings:** the mod version and dependency versions live in `stonecutter.properties.toml`.
- **Build scripts:** `build.gradle.kts` builds the Fabric versions (Loom), `build.neoforge.gradle.kts` the NeoForge ones
  (ModDevGradle), and `build.forge.gradle.kts` the Forge one (ModDevGradle's legacyforge plugin: SRG reobfuscation,
  mixin refmaps, MixinExtras bundled with jarJar). The Forge dev runs get MixinExtras as a dependency of the client's source
  set: without it they silently ignore its hooks, and one that crashes the released jar looks fine. `stonecutter.gradle.kts`
  holds what applies to all of them: the renames between Minecraft versions (e.g. `Identifier` → `ResourceLocation`) and the
  `fabric`/`neoforge`/`forge` constants.
- **Mod loaders:** loader differences use `//? if fabric {` / `//? if neoforge {` / `//? if forge {` blocks, and are kept to a few places
  (Fabric API code that only one Minecraft version needs is guarded with both, e.g. `//? if fabric && >=26.1 {`):
  - the entry points: `fabric/BlockflightFabric`, `client/fabric/BlockflightFabricClient`, `neoforge/BlockflightNeoForge`,
    `client/neoforge/BlockflightNeoForgeClient`, `forge/BlockflightForge` and `client/forge/BlockflightForgeClient`. These register content, keys, renderers and the HUD, and hook
    the loader's events up to the shared code (`Blockflight`, `BlockflightClient`, `PilotSessions`);
  - `platform/Platform` (config folder, installed mods);
  - `network/Net` and `client/net/ClientNet` (sending and receiving the mod's packets; on Forge they all travel in one
    `SimpleChannel` envelope).
- **Before 1.20.5:** 1.20.1 has no data components and no `StreamCodec`/`CustomPacketPayload`. Item data goes through
  `registry/ItemData` (NBT under the component ids on 1.20.1), and `legacy/` holds small stand-ins for the packet
  classes, which `stonecutter.gradle.kts` points the imports at.
- **Block entities:** the radar, its screen, the alarm and the interceptor (`block/entity/`) save with `ValueOutput` on 1.21.11+ and with
  `CompoundTag` before. `registry/ModBlockEntities` creates their types, which each loader does its own way.
  `client/radar/RadarScope` draws the scope for both the HUD and the screen block from one texture
  (`tools/gen_textures.py`); if you move something in the texture, change its position there too.
- **Resources:** recipes are written in the 1.21.2+ format; the NeoForge build rewrites their ingredients to the
  1.21.1 format, and the Forge build to 1.20.1 (also `"item"`/`"nbt"` results, plural data folders, a `pack.mcmeta`).
  Loot tables carry their conditions twice, as `condition` for 26.x and as `conditions` for everything older; each version
  skips the one it doesn't know.
  Item models are written for 1.21.4+ (`items/`: a picture in a slot, the 3D model everywhere else). For 1.21.1 and
  1.20.1 the same two builds wrap `models/item/` in their loader's `separate_transforms` model, which does that there.

Building needs JDK 17, 21 and 25. Gradle downloads them automatically via the foojay toolchain resolver.

```sh
./gradlew build buildAndCollect          # every version: compiles, runs the unit tests, and copies the jars
                                         # to build/libs/<mod version>/
./gradlew :26.3:build                    # one version (its jar goes to versions/26.3/build/libs/)
./gradlew :26.3:test                     # physics/rates/calibration/video unit tests only
./gradlew :26.3:runClient                # dev client (also :26.3:runServer, :1.21.11:runClient, ...)
./gradlew :1.21.1-neoforge:runClient     # NeoForge dev client (run/neoforge/; also :1.21.1-neoforge:runServer)
./gradlew :26.3-neoforge:runClient       # other NeoForge versions run in run/neoforge-<mc>/ (servers in
                                         # run/neoforge-server-<mc>/)
./gradlew :1.20.1-forge:runServer        # Forge dev server (run/forge-server/; the client runs in run/forge/)
# Automated in-game smoke test:
SDL_VIDEODRIVER=offscreen ./gradlew :26.3:runClientGameTest   # 26.x (SDL3), no display needed
BLOCKFLIGHT_TEST_ONLY=radar SDL_VIDEODRIVER=offscreen ./gradlew :26.3:runClientGameTest   # one part (radar, interceptor, views, freecam, update, multiplayer, mobs, 0.8, 0.10, 0.11, hitboxes or kamikaze)
BLOCKFLIGHT_TEST_ONLY=0.10 BLOCKFLIGHT_PARTS=nets,fiber SDL_VIDEODRIVER=offscreen ./gradlew :26.3:runClientGameTest   # some of 0.10 (fixes, pilot, motors, nets, fiber, film)
BLOCKFLIGHT_TEST_ONLY=0.11 BLOCKFLIGHT_PARTS=import SDL_VIDEODRIVER=offscreen ./gradlew :26.3:runClientGameTest   # some of 0.11 (import, finder, fiber, crews, villager, lists, far, parked, mouse)
BLOCKFLIGHT_SKIP=views,0.10,0.11 SDL_VIDEODRIVER=offscreen ./gradlew :26.3:runClientGameTest   # everything but these, which can run beside it
BLOCKFLIGHT_TEST_ONLY=looks SDL_VIDEODRIVER=offscreen ./gradlew :26.3:runClientGameTest   # pictures of every model, to look at
xvfb-run -a ./gradlew :1.21.11:runClientGameTest              # 1.21.x (GLFW) needs a virtual X display
# Replay Mod test (records a flight, flies Freecam in the replay, radio pause/speed); skips the main test:
SDL_VIDEODRIVER=offscreen ./gradlew :26.3:runClientGameTest -Preplaymod
```

The whole test goes on after a part of it fails, and lists at its end what was wrong.

Add `--no-configuration-cache` whenever you set one of these variables. Otherwise Gradle can reuse what it remembers of an earlier run, and start the game with the variables from back then:
the whole test instead of your part of it.

**Short of memory?** For each NeoForge and Forge version, ModDevGradle decompiles Minecraft in a process that may take 4 GB.
With `CI=true` in front of `./gradlew` it patches Minecraft's jar instead, as on GitHub (then your IDE has no Minecraft
sources for them). Add `--max-workers=2` when you build several versions at once.

`-Preplaymod` also puts Replay Mod in `runClient`. The mod itself only talks to Replay Mod by reflection
(`client/compat/ReplayModCompat`) and two optional `@Pseudo` mixins that hide its HUD in the goggles
(`ReplayOverlayMixin`, `RecordingIndicatorMixin`), so the jar has no dependency on it.

CI doesn't run the in-game test, because it's too slow and flaky on free GitHub runners. Run it for each Fabric
version before tagging a release. The NeoForge and Forge versions have no automated in-game test: try them in
`:<mc>-neoforge:runClient` / `:1.20.1-forge:runClient` (fly, OSD, DVR, warheads, dropper, jammer, the Mods list's *Config* button).

**Working on an older version.** Your IDE sees `src/` as the active version (26.3 by default). To edit or debug
1.21.11 code with working completion, run the Gradle task *stonecutter › Set active project to 1.21.11*. It
rewrites the `//?` blocks in `src/` so the 1.21.11 code is live. Switch back with *Set active project to 26.3*
before you commit. Builds don't depend on the active version, because each version is always generated from `src/`.

**Adding a Minecraft version:**

1. Add it to `versions(...)` in `settings.gradle.kts` (for NeoForge: to the `listOf(...)` the NeoForge versions are
   made from).
2. Add a `["<mc>"]` table with its Fabric API version (or `["<mc>-neoforge"]` with its NeoForge version) to
   `stonecutter.properties.toml`.
3. Run `./gradlew :<mc>:build`, then fix what breaks with `//? if` blocks. Prefer small version-specific classes,
   like `record/FrameGrabber` or the joystick backends.
4. CI picks up the new version automatically (it reads the list from `settings.gradle.kts`).

**CI and releases** (`.github/workflows/build.yml`):

- **Every push and pull request:** builds and unit-tests every version, each in its own parallel job (a NeoForge setup
  alone takes a few GB of disk and RAM), and keeps each version's jars as a workflow artifact.
- **Releasing:**
  1. Set `mod.version` in `stonecutter.properties.toml` and build.
  2. Start the finished jars from `build/libs/<version>/` in a normal installation, above all 1.20.1 (Forge) and 1.21.11 (Fabric). In those, Minecraft's
     names are translated when the jar is made, so a hook can work in the dev client and crash the game for players, or silently do nothing.
  3. Push, and tag the commit: `git tag v0.12.0 && git push origin v0.12.0`.
  4. The workflow publishes a GitHub Release with one jar per Minecraft version and loader (the `-neoforge` ones are for NeoForge, the `-forge` one for Forge).
- **Tag rules:** the tag must equal `v` + `mod.version`. A tag with a `-` (e.g. `v0.2.0-beta.1`) makes a prerelease.
- **Players are told by the game** (0.9.6 and newer): `update/Release` asks GitHub for the newest release at each start and goes by its tag and the names of its
  jars, so keep both as they are: `vX.Y.Z` and `blockflight-X.Y.Z+<build>.jar`, with the same `<build>` as in the version the mod itself says it is
  (`26.3`, `1.21.1-neoforge`...). Prereleases aren't announced, nor is a release without a jar for the player's Minecraft version and loader.
  To see the notice, start a finished jar with a lower number in its `fabric.mod.json` / `mods.toml` / `neoforge.mods.toml`.
- **Names stay.** Mod loaders only let a game onto a server if it knows every block, item, entity and item component the server has a name for. A new version may add
  some (then older games can't join newer servers), but never rename or remove one, or players couldn't update before their server does. `FixesTest.names` has
  all names of 0.9.6; two that nothing uses any more are in `ModItems.OLD_NAMES` and `ModEntities.OLD_NAMES`.

The game test covers:

- quick deploy, arm, climb, roll, the camera views and reset;
- every settings screen;
- DVR: a clean and an OSD recording (built-in MOV), checked and with a frame saved as a JPEG;
- freecam: a client-only rig, collide vs ghost, refused when the server disallows it;
- a drag in the OSD layout editor;
- kamikaze warheads: entity even with Freecam selected, payload switch, Detonate, the lost-video static and the
  goggles coming off a second later, the impact fuse breaking a stone wall, an armed one left behind going off when
  it lands but not while it sits on a block, crafting every warhead size, a 7" with 1.5 kg;
- the Creative Warhead: type button, the blast power slider and its limits, fixed 1.2 kg, the server cap;
- 0.6.0 parts: the creative tab, fitting LiPos (wrong size refused), warheads within the weight limit, dropper
  loading, sneak pick-up, NO BATTERY, every frame size side by side;
- the warhead types against no-AI zombies: HE open vs behind a wall (and only scratching one 8 blocks out), thermobaric in a room (also behind a pillar)
  vs in the open, its wave blowing out a glass window but not stone and throwing a zombie in the open away from it,
  AP through 3 stone (crater, hole and scab; its spall cone hits a zombie in it, not one beside it) but not obsidian,
  an HE charge only cracking a stone wall while its fragments shatter glass, and power-500 HE/AP staying quick on
  the server thread;
- the dropper: down camera and impact marker, Drop only while armed, lighter at once, the bomb going off on landing;
- 0.6.1 server frames: a changed 5" frame from the Server Rules packet reaches the server and the drone's flight
  profile (with the pilot's own camera), and the frame's screen opens from Server Rules;
- 0.7.0: prop damage and the pack carrying over goggles off and on in creative (R still refills), the damage synced to
  the drone entity (chase-view screenshot of the short blades and the OSD Props element), "Hear from: Pilot", and a
  1.3 GHz VTX getting through a stone wall far better than the 5"'s stock 400 mW (fitted, on the item, taken off, a
  1 W refused on a 7");
- 0.7.1: what blocks are made of for the video signal (real blocks' materials and fill), 3 blocks of iron vs dirt, a
  sealed iron box losing the picture and a window bringing it back, 3 blocks of water losing it unless the server's
  water rule is 0 %; and a chest's block event 72 blocks away reaching the pilot only while their drone is beside it
  (stands in for sounds, which can't be heard without an audio device);
- 0.7.2: Freecam keeps a clear picture at the edge of range with *Signal loss* at 100 % and inside a sealed iron
  box, and with *At range limit: Failsafe* still loses the link past the edge;
- 0.7.3: shot down (arrow, pillager, safe kamikaze) leaves no item while a survival punch drops one; a drone that
  hits a wall at speed after the goggles come off has chipped props (on the server, the client and the next flight);
  a drone flipped upside down on the ground keeps its camera's near plane out of the ground (screenshot
  `30-flipped-on-the-ground`);
- 0.7.4: each frame's motor sounds load from `assets/blockflight/sounds.json` with their files and the range
  in `MotorSound.range` (3" 40 blocks, growing with frame size);
- 0.7.5: HE hurting a zombie right behind glass almost as much as one in the open, but not behind stone; AP 3 TNT going
  3 deep into stone but 1 into iron, and AP 500 digging a big hole in a stone hill quickly (screenshots `29e`-`29g`);
  the snow over the OSD at 50 % and 90 % static (`05c-*`); the flashlight's lights on what the camera looks at,
  following it round and down, at most one moving per tick, none left behind, out of the way of explosions
  (`30-vision-flashlight`, `30b-flashlight-night`);
- 0.7.6, the radar: linking and placing its map, screen and alarm by clicking, the minimum height, detection just after the delay,
  the redstone signal with a wired and a linked alarm, a stone wall hiding a drone (after the track has coasted) and
  leaves not, the three server rules, the owner's drone showing green without an alarm, a drone on the ground gone from
  the scope, Freecam neither detected nor jammed, NO SIGNAL without the radar (screenshots `55-*`);
- 0.7.7, the radar beam by block shape: a low drone seen over the alarm beside the radar but not over a full block, and
  through iron bars; how long one look at a drone takes (printed);
- 0.8.0: profiles with Chinese names surviving a reload; quick deploy bringing a drone back from 45 blocks away, with the
  flight starting in front of the pilot; the flight summary (`60-flight-summary`); static in the goggles but not in line of
  sight when the video is lost (`61*`); a jammer 19 blocks away in the open, behind ten blocks of stone and behind iron; a
  thermobaric charge lighting TNT, leaving its debris in stacks and setting off another armed thermobaric drone (that
  used to crash the server); a drone dropped on its side or let go of on its edge coming to rest flat;
- 0.8.1, the hitboxes (that they fit the models is a unit test, `ModelFilesTest`): arrows and a snowball at a flying drone's props and
  frame; with every prop shot off it lies still when it's armed (`64-armed-without-props`); a bullet that hurts twice (as
  TaCZ's do) counting as one shot; what takes the whole drone down; what the crosshair finds on a parked drone; F3+B
  (`62-hitboxes`). The mobs that shoot drones down have perfect aim, so their shots go between the props into the frame;
- 0.9.1: a parked 5", 7" and 10" with the heaviest warhead it carries stands on longer legs, with its feet on the ground (also on a
  slab) and the warhead clear of it, on the server and on the client; back on its normal legs without the warhead, and not raised
  in the air or on its back. The alarms' sirens: one each for a foe, none for a friend, gone once they've run down, and at once
  when the alarm is broken;
- 0.9.2, the interceptor (`InterceptorTest`): placing it, linked, and only with room for both halves; loading by hand, hopper and
  dropper, unloading, and what each way of breaking it drops; the radar's switch; friends spared, a foe shot at 2 seconds after the
  radar found it; getting away behind a wall; a button's one shot, and one that waits; the radar's own signal; blocked tubes; two
  interceptors on one radar using one missile; the server rules, and blasts switched off; an armed warhead going off; Freecam left
  alone (`65-*`);
- 0.9.3, how long a shot takes: half a second up close, twice as long twice as far away, longer for a drone that flies away and shorter for
  one that comes closer; the whoosh in the last second only; getting away out of the interceptor's range; `fired` and `hits`, counted
  and saved;
- 0.9.4: a radar whose owner is offline sparing the drones of their scoreboard team, and what makes them an enemy again (`InterceptorTest`); the
  server's Freecam check (`FreecamCheckTest`): the tag following *Fly as*, a Freecam in the air ending when it's no longer allowed, wrong numbers
  ignored, a warning, a kick with its reason (`66-freecam-kick`), and none for the host;
- filming views that aren't on the screen (`ViewsTest`, `70-*` to `78-*`): three files, equally long, each showing what that view shows on the screen, while
  the screen stays the same to the pixel; no extra picture for the view that is on it; the pilot seen from the drone; the ground that only the line-of-sight camera sees; a heap of glass seen
  from both sides; the zoom, in and out; Full bright and dark views in the same frame; the outside cameras staying for an explosion; fewer pictures when the
  screen gets too slow; files that stay in sync when one encoder falls behind; one view failing, before and in the middle of drawing it, without the screen or
  the others noticing.
  `BLOCKFLIGHT_TEST_ONLY=views BLOCKFLIGHT_VIEWS=glass,zoom` picks some of its parts, and with Iris and a shader pack in use, `pack` measures whether the views
  smear into each other;
- 0.9.6, the notice that a newer version is out (`UpdateTest`, `80-*` to `82-*`), with made-up answers: once per start, before the title screen; no reaction to a click in
  its first half second; the link to the jar; quiet about a version until the next one; its switch in the menu; room for everything at 320 x 240. How GitHub is asked is a
  unit test (`ReleaseTest`);
- 0.10.0, each in a class of its own (screenshots `90-*` to `94-*`):
  - `FixesTest`: Freecam after a drone with a payload is gone, lava, the recipe book, a settings file with a typo, the OSD in feet;
  - `PilotTest`: fair play on and off for a drone and for Freecam, the hit warning, an Antenna Mast on the roof of an iron hut;
  - `MotorTest`: which motor loops play, idling, hovering and at full throttle, on board and from outside, and the pitch of a fly-by;
  - `NetTest`: placing nets, an arrow and a player going through, a drone caught (in creative and survival, piloted or not) and falling once the net is gone, cobwebs, 2000 hits with the nose that all have to set off an armed payload, an
    armed one going off at it, a bomb on a net roof, what each warhead tears and that nobody behind a net is hurt less, Freecam;
  - `FiberTest`: fitting the spool, its weight, a jammer and iron walls that don't matter, how it's used up, GPS Rescue after that, and that what's left stays with the item;
  - `FilmSoundTest`: three views filmed at once with the drone far from its pilot, the motors first and then a siren: how loud each is in each video, from which side, and
    when an anvil is heard; the sound of an MP4 put into it, or left beside it;
- 0.11.0, also each in a class of its own (screenshots `100-*` on):
  - `ImportTest`: a real quad's settings from the clipboard through the import screen (also at 320 x 240), its switches, a new profile each time, the OSD in flight, 900 deg/s with an
    imported 900 deg/s, and the rates copied back for Betaflight. What the texts of the different Betaflight versions mean is a unit test (`CliDumpTest`);
  - `FinderTest`: bearings on a pilot's radio from two places, through stone and iron, on their mast, none on fiber or in Freecam; then the finder in the player's hand while a second
    player flies who exists only on the server (`OtherPilot`): meter, beeps, teams, its rule;
  - `FiberLineTest`: the fiber on the ground and on a roof, that it ends at the pilot, that only shears cut it (through the player's own game) while arrows fly through, which
    blasts tear it, that F3+B and a pressure plate don't notice its big box, the lost link, connecting it again, an armed drone that flies across it, how long it stays, and its
    rule. `BLOCKFLIGHT_STEPS=cutting,connecting` runs only those steps of a part;
  - `CrewTest`: a whole crew, a scout's circle (radar, finder, its video), an armed drone that comes down where the player was, hiding under a roof and in the dark, what stops
    one (a shot scout, a net, a jammer), a killed pilot's scout that lands and can be flown, the rules, a crew that comes by itself, and a summoned pilot;
  - `FarFlightTest`: a drone 140 blocks from its pilot, with Entity Distance at 50 %: the flight goes on, mobs there are seen and hit; a drone that only the pilot's game has lost is let
    go of; flying isn't idle; and the body falls and is pushed around meanwhile, but doesn't run on. `ParkedTest`: a drone in a stream, pushed, right-clicked with a sword in hand, fetched by quick deploy with its
    fiber on, and with a name from an anvil.
  - `VillagerPilotTest`: what a villager takes and gives back, scouting (what glows and what doesn't, the report about a crew, on and off), drones of each warhead sent to where the
    player points with the radio (through the player's own game), when he refuses, his death, and his chunk unloaded in mid-flight;
  - `MouseTest`: flying with keyboard and mouse, by pressing the keys and moving the mouse: angle mode from the start, turning, tilting, letting go with the wheel, A and D, acro and back,
    an open screen, GPS Rescue, the two settings, the player's own view afterwards, and that a radio's pilot notices none of it (screenshots `110-*` on). How a quad follows the mouse is a unit
    test (`MouseFlightTest`);
  - `RoundTest`: linking in adventure mode, what the goggles say when the signal is gone, the warning before the range limit, two pilots on one channel, jammer block and hand-held jammer through
    the same walls, and how a drone sounds near and far, from behind and behind a wall (screenshots `12-*`);
  - `ScoutTest`: the Handheld Radar (both hands, range, walls, teams), the Scout Component (whom it marks and whom not, how long, on which radars, jammed), the Dummy Payload's three answers, and how all of them
    are fitted, taken off and crafted;
- the survival rules (goggles, radio linking, putting a LiPo in, quick deploy refused);
- a resting drone falling once the block under it is broken;
- a dedicated-server round trip;
- with `-Preplaymod` (instead of all of the above): a recorded flight not taking over the replay, Freecam in a
  replay (also while it's paused), the radio's play/pause in Hold and Toggle mode, the speed pot, and Replay
  Mod's HUD hidden while flying (check the `replay-*` screenshots).

It writes screenshots to `versions/<mc>/build/run/clientGameTest/screenshots/`.

The game test runs with OpenAL's silent driver (`ALSOFT_DRIVERS=null`), so that there's a sound engine to check on computers without a sound card too.

**Hearing the game without speakers.** The OpenAL library that Minecraft brings can write what it plays to a WAV file. Put this in a
file and start any client or game test with `ALSOFT_CONF=<that file>`:

```ini
[general]
drivers = wave
frequency = 44100
channels = stereo
sample-type = int16
[wave]
file = /tmp/what-the-player-hears.wav
```

`BLOCKFLIGHT_TEST_ONLY=looks` (`Looks.java`) only takes pictures, `looks-*`: the drones with all their parts, near and far, every item in
the hand, on the ground, in item frames and in slots, the goggles on a head, the blocks by day and night. `BLOCKFLIGHT_LOOKS=drones,items`
picks some of them (drones, flying, far, items, worn, slots, blocks, cost); `cost` prints how long a drone takes to draw,
near and far.

Notes for porting:

- Minecraft 26.x uses **SDL3** for windowing and input; 1.21.x uses GLFW. `JoystickManager` reads controllers through
  `SdlJoystickBackend` or `GlfwJoystickBackend`. The SDL backend starts SDL's joystick subsystem itself, because
  Minecraft only initializes video.
- Key constants are `InputConstants.KEY_*` (SDL scancodes on 26.x, GLFW key codes on 1.21.x).
- **The mouse in the goggles** (`MouseHandlerMixin`): Minecraft adds up its movement and turns the player with it once per frame, right before it draws. We take it there, for
  `physics/MouseFlight` or for nothing. 1.20.1 also does that after every movement, and sets the sum back to zero in the method that we cancel.
- **Betaflight's settings** (`betaflight/CliDump`) know nothing of Minecraft. When a new Betaflight comes out, compare its `cli/settings.c` (names), `fc/controlrate_profile.c` and
  `flight/pid.c` (defaults, which a `diff` leaves out), `osd/osd.h` (how an element's place is stored) and `fc/rc.c` (the curves) with what's in there.
- **Extra pictures of a recording** (`record/ExtraViews`): right before the game draws the screen, `GameRendererMixin.blockflight$drawWorld` draws the world
  once more into the same render target, in the order in which that Minecraft version does it itself, and `FrameGrabber` copies it out. When porting, look at
  what the game does once per frame: all of that has to happen for each extra picture too (on 26.x also `submit()`, since a ring buffer that comes round within
  one submit throws on Vulkan; on 1.21.11 a `glFlush()`, or the game waits forever for a fence it hasn't sent off). What it remembers about the
  screen's camera must stay as it is: `LevelRendererMixin` puts its list of visible sections aside and has `video/SectionWalk` find those of the other camera.
  Sodium does that by itself, for every picture, but it would also sort glass and water for each camera in turn, which flickers on the screen (`SodiumSortingMixin`).
  For Iris, `compat/IrisCompat` gives each view a pipeline of its own, by reflection. When a picture breaks off
  because another mod throws, `blockflight$brokeOff` has to put back what would make the next frame throw as well, e.g. the prepared features on 26.x.
- **Sound in recordings:** `ChannelMixin` notes in a `Voice` what each OpenAL source is told (its sound, position, volume, pitch). `audio/SoundMixer` then does for each
  filmed view what OpenAL does for the player, on a thread of its own and by the clock of the videos (`audio/SoundTrack`), about 80 ms after the game. Minecraft lets go of
  a sound's samples once OpenAL has them, and so do we: `SoundBufferLibraryMixin` notes which file a sound is from, and a recording decodes it again (`SoundTap`; all
  sounds together would be 830 MB). Sounds that aren't from there (TaCZ's guns) keep theirs. The motors are the exception: `client/sound/Motors` tells each view what it hears of them, since on board they sound different. From
  1.21.11 on a sound's volume includes the master volume, which `FilmSound` takes out again. When porting, check that `Channel` still has these methods.
- **What you hear of a drone outside** (`audio/Outdoors`) goes beyond what Minecraft does: quieter with distance, duller from behind, both from behind a wall. `client/sound/Motors` works it out for
  each pair of ears, `SoundFilter` puts the lost treble on the OpenAL source as a low-pass filter (through EFX, which Minecraft doesn't use; it has one filter a source, so with *Sound Physics Remastered* we leave it
  alone), and `audio/Treble` does the same in recordings.
- **Shots at drones with TaCZ** (`entity/SeenBox`, `entity/DroneTrail`): TaCZ moves the box of what's shot at back by the shooter's ping, going by how far the entity moves in its own tick. A player's drone moves between
  ticks, when its pilot's packet comes, so for TaCZ it stood still and every good shot missed. Now the drone keeps its last 24 positions, and a player's bullet is tried against the one that was on the
  shooter's screen: 3 ticks ago (so far behind is the picture without any ping; measured with a real game) and their ping on top, and a tick to either side of that. `TaczHitboxMixin` hands TaCZ that box, `TaczPathMixin`
  finds drones that are out of the bullet's way by now. Both hooks may be missing without breaking anything; then it's as it was. Mobs' shots don't go through this: they aim on the server.
- **Items used on our blocks** (linking a map, loading a missile) go through the block (`block/ItemUseBlock`), not through the item's `useOn`: in adventure mode Minecraft doesn't even ask an item.
- **Nets** have a shape for whoever asks without saying who they are, for drones and for falling warheads, and none for anybody else (`block/DroneNetBlock`). The drones'
  physics ask the first way (`entity/LevelCollider`), and so must whatever else is to see a net. Blasts leave them out (`WarheadEffects.obstacle`). Arrows ask both
  ways, so `AbstractArrowMixin` answers the second time. When porting, look whether anything else that flies does.
- **Fibers** (`entity/FiberEntity`) are entities whose bounding box goes around up to six blocks of air, and nobody may notice that: vanilla projectiles are told no
  (`canBeHitByProjectile`), so is everything on the server that looks for something to hit (`isPickable`; TaCZ's bullets), and so are pressure plates (`isIgnoringBlockTriggers`).
  F3+B skips them (`HitboxRendererMixin`). Only the crosshair of a player with shears finds one. When porting, look whether anything new goes by an entity's box.
- **Armed Pillagers** (an add-on for TaCZ, `compat/ArmedPillagers`) swaps the main hand of every pillager that comes into a world, and without his radio a pilot is none any more. It leaves
  out whoever has `pillagerguns_processed` in the entity's persistent data, so pilots get that before the add-on hears of them. No unit or game test covers it: after an update of the add-on, look
  at a crew from the *Enemy Drone Crew* and at a summoned pilot, with both mods in.
- Rendering hooks are deliberately small, to keep the 26.4 (Vulkan) port cheap:
  - `CameraMixin` overrides the camera quaternion;
  - the HUD goes through Fabric's `HudElementRegistry` (NeoForge: its GUI layer events);
  - drones, bombs and items are drawn by one small class, `client/render/Mesh`, which writes a model's faces into Minecraft's
    buffers. `DroneRenderer`, `WarheadRenderer` and the block entity renderers use it, and so does `MeshItems`, which is a
    `SpecialModelRenderer` on 1.21.11+ and a `BlockEntityWithoutLevelRenderer` before.

## Models, textures and sounds

Scripts make all of them, in plain Python with nothing to install. Run these from the repo root:

- `tools/gen_models.py [model...]` writes the drones, items and blocks with their textures, the slot pictures and the icon. Each model is code in
  `tools/models/`: `drones.py`, `parts.py` (motors, blades, legs, packs...), `payloads.py`, `gear.py` (the other items) and `blocks.py`.
  `shapes.py` has what they're built from: boxes, plates and eight-sided parts, all flat, no curves. `mats.py` paints the materials.
- `tools/gen_data.py` writes how items are held, the item model files, the block states, most recipes, and what unlocks each of them in the recipe book.
- `tools/gen_textures.py` draws the radar's scope.
- `tools/gen_sounds.py [--copies FOLDER] [sound...]` computes the sounds: the alarm's siren, one wail that `client/sound/AlarmSound` plays in
  a loop; an interceptor's shot, once as it's heard at the tubes and once as it's heard at the drone, where it swells for as long as
  `InterceptorBlockEntity.WHOOSH_TICKS`; and the motors, four loops for each frame that `client/sound/Motors` fades between. How they sound is in the numbers at the
  top of each. The motors' numbers were measured in recordings of real drones, which the script names; nothing of those is in the mod. What makes them sound real is
  that no two motors turn equally fast: with nearly equal ones they beat slowly, like an organ. Only packing needs a tool, `oggenc`
  (vorbis-tools), or Docker to run that in. `--copies` also writes WAV files, to listen to.

The mod draws the models in `assets/blockflight/meshes/` itself: `.obj` files, so Blender opens them. The game reads them with
`model/ObjModel` and expects what the script writes: lengths in centimetres with a drone's nose to -z, each part that can move or be left
out as a group (`g blade_58`), the point it turns around as a comment (`# pivot motor ...`), its texture as `usemtl`, and a corner's shade
as a grey vertex colour. Beyond 10 blocks a drone is drawn from its simple `_far` model. The blocks are normal block models; only what
turns on them (the radar's antenna, the alarm's light) is a mesh. The net's texture has holes, which NeoForge and Forge have to be told in the model
(`render_type`) and Fabric 1.21.11 in its client entry point; 26.x sees it by itself.

A drone's legs are two parts of their own, the struts (`legs`) and the `feet`: for a warhead too big to fit under the drone,
`DroneMesh` makes the struts longer. `DroneHitboxes.longerLegs` says how much. The physics don't know about it, so `DroneEntity`
shows the drone that much higher on the ground (`updateLift`), and moves its hitboxes with it.

The texture of every model comes with a normal map (`_n`) and a specular map (`_s`) for shader packs, in the [LabPBR](https://shaderlabs.org/wiki/LabPBR_Material_Standard)
format. `ModelFilesTest` checks that the models are sound, don't have too many faces and fit the hitboxes in `entity/DroneHitboxes`. If you
change a drone's size, change those too.

## Layout

- `src/main/java/net/blockflight/physics`: flight model, frame sizes and the video link's paths through blocks
  (`SignalPaths`, `RfMaterial`, `Vtx`; pure Java + JOML, unit tested; the client's `SignalBlocks` tells it what each
  block is made of). A frame's
  hardware lives in `FrameSpecs`: the server fills it from `ServerConfig.frames` (on load, on server start, and when the
  rules change) and sends it to clients (`FrameSpecsS2C`, on join and on every change); clients go back to the defaults
  when they leave. In singleplayer both sides share it.
- `src/main/java/net/blockflight/payload`: warheads, loadout rules, HE/thermobaric/AP/drop maths (pure Java, unit
  tested against little test worlds, the HE crater also against a copy of vanilla's explosion rays);
  `server/WarheadEffects` applies them in the world (`server/WarheadBlocks` reads and breaks the blocks).
- `src/main/java/net/blockflight/model`: reads the 3D models (pure Java, unit tested), see above.
- `src/main/java/net/blockflight/rc`: calibration, stick modes, switch bindings (pure Java).
- `src/main/java/net/blockflight/osd`: OSD layout/style model (pure Java, unit tested).
- `src/main/java/net/blockflight/update`: what the newest version on GitHub is (pure Java, unit tested against a little web server); the client's `UpdateNotice`
  asks at the start and shows `screen/UpdateScreen`.
- `src/main/java/net/blockflight/audio`: how a drone sounds from outside, and the sound of recordings: what plays, the mixer, WAV files (pure Java, unit tested).
- `src/main/java/net/blockflight/config`: the server's rules, and `Json`, which reads and writes all settings files and puts one it can't read aside.
- `src/main/java/net/blockflight/video`: video encoders: MOV muxer, Motion-JPEG, ffmpeg pipe; whose turn it is to be filmed, the zoom, and what a camera
  sees (pure Java, unit tested).
- `src/main/java/net/blockflight/npc`: mobs that fly drones. `DronePilots` knows them (goggles on the head, a radio in the hand; the drones are items in their inventory, which
  Minecraft saves), `CrewSpawner` makes the enemy crews, `VillagerPilots` the players' own. A drone's way is a `FlightPath`, worked out by `Routes` before it takes off (pure Java, unit tested): to a place, never to a
  player, and nothing changes it on the way. `NpcFlight` moves the drone along it, and lets go of it when it's blocked, jammed or hit: then the usual physics take over.
- `src/main/java/net/blockflight/{entity,item,network,server}`: drone entity, items, packets, server-side pilot sessions
  (which also forward sounds, particles and explosions near a drone to its pilot, through `mixin/PlayerListMixin`,
  `mixin/ServerLevelMixin` and, with TaCZ, `mixin/compat/TaczSoundMixin`).
- `server/Scouts` looks through every flown Scout Component's camera (`physics/CameraView`) four times a second and keeps the marks. `RadarFeeds` (maps, screens) and `HandheldRadars` send them to whoever has a radar of that team,
  next to the drones that `radar/RadarTracks` follows; a Handheld Radar is the same class with an origin that walks.
- Entities near a drone: Minecraft sends monsters to players within 128 blocks of their *body*, other things from 64 to 512, all of it less with a lower Entity Distance.
  `mixin/TrackedEntityMixin` lets a pilot count as standing at their drone if that's nearer (`PilotSessions.viewpoint`), and `mixin/EntityTrackingMixin` has it looked at again
  whenever the drone comes into another chunk. Without that a flight ends where the drone itself is no longer sent, and a kamikaze flies through mobs its pilot's game doesn't know.
- `src/main/java/net/blockflight/mixin/ChunkMapMixin`: against a bug of Minecraft 1.21.1 that can keep it on "Saving world" forever. Only in that build:
  `CommonMixinPlugin.getMixins` adds it there. When porting to another version, look whether `ChunkMap.scheduleUnload` still tries again without end.
- `src/main/java/net/blockflight/{fabric,neoforge,platform}` and `src/client/java/net/blockflight/client/{fabric,neoforge,net}`:
  the mod-loader entry points and the small loader layer.
- `src/client/java/net/blockflight/client`: radio input, session/arming, camera, OSD, screens, mixins, DVR
  (`record/`: `Recorder` decides when, a `Recording` is one file, `ExtraViews` draws what isn't on the screen; `FrameGrabber` holds the read-back's GPU calls).
- `src/gametest`: the automated client game test.
- `versions/<mc>/`: Stonecutter's per-version build output (generated, not committed).
- `tools/`: the scripts that make the models, textures, sounds, item files and recipes, see above.
