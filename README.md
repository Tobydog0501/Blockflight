# Blockflight (Minecraft 26.3 and 1.21.11 on Fabric, 1.21.1 on NeoForge, 1.20.1 on Forge)

Fly acro-mode FPV quadcopters in Minecraft with a real RC transmitter, such as a RadioMaster Pocket on EdgeTX in
USB-joystick mode. Without a radio you can fly with keyboard and mouse, in angle mode.

- **Real FPV flying:** Uncrashed-style physics, all of Betaflight's kinds of rates, full 3D camera with uptilt, chase and
  line-of-sight views, angle/horizon/turtle modes, GPS Rescue, wind and weather.
- **Your real quad:** paste its settings from Betaflight and fly here with the same rates, throttle curve and OSD layout.
- **Your radio:** a calibration wizard (detects channels and stick mode) and Betaflight-style switch bindings. Every
  action also has a key; on/off actions can be *Hold* or *Toggle*.
- **Or keyboard and mouse:** the drone levels itself, and the mouse turns and tilts it (see *Without a radio*).
- **Drones built from parts:** 3", 5", 7" and 10" frames with researched hardware, a LiPo per frame size, replaceable
  props (you can see the damage), stronger video transmitters, and HE, thermobaric or AP warheads or a payload dropper.
- **Detailed models:** every frame looks like a real build and shows the parts that are on it. Shader packs get material
  maps for everything (LabPBR).
- **Betaflight-style OSD** with a drag-and-drop editor, an analog video link with static and range, video channels
  you can watch, and full static when the drone is destroyed or the link is lost.
- **DVR recording** with sound, to MP4 (ffmpeg, GPU encoder) or a built-in MOV: what you see, or the FPV, chase and line-of-sight views
  all at once while you fly in any of them.
- **Real motor sound** for each frame size, made after recordings of real FPV drones: on board with the frame's deep hum, from outside with the
  scream of the props. You can hear where a drone is: fainter the further away, duller behind you and behind walls.
- **Multiplayer:** other players see your drone, can shoot it down (arrows, TaCZ guns...), and hostile ranged mobs
  shoot at it. The frame and each prop are hit separately (see *Being shot at*). Jammer block and handheld jammer.
- **Drone radar:** a radar block with a portable map, a screen block and an alarm, so you know when one is coming, and an
  interceptor that shoots it down. And a Handheld Radar for on the way, in either hand.
- **Scouts:** a Scout Component on any drone marks the enemies in your picture, in your goggles and on your team's radars.
- **Nets and fiber:** an Anti-Drone Net that catches drones and lets everything else through, a Fiber Spool for drones that can't be jammed (but the
  fiber lies there for everybody to follow and to cut), and an Antenna Mast that sees over the hill you hide behind.
- **Hunt the pilot:** a Direction Finder beeps you to whoever is flying the drone. Unless it leads to their Antenna Mast.
- **Enemy drone crews:** in survival, pillagers scout you from the air and send a kamikaze to where they've seen you. Hide, shoot, jam, or find their
  pilots.
- **Practice without a bang:** a Dummy Payload is as heavy as a warhead and tells you after a hit whether a real one would have gone off.
- **Your own drone pilot:** give a villager goggles and a radio, and he scouts for you and sends drones where you point.
- **Fair play:** by default everyone's drones fly under the same signal, static and wind, whatever they've set for themselves.
- **Freecam mode:** a client-only rig with the same physics that works on vanilla servers, and in
  [Replay Mod](https://www.replaymod.com/) replays (Fabric).
- All items are in the creative inventory's **Blockflight** tab. Mod Menu / NeoForge *Config* opens the settings.

## Install

| Minecraft | Mod loader | Jar from [Releases](../../releases) |
| --- | --- | --- |
| 26.3 | [Fabric Loader](https://fabricmc.net/use/) 0.20.1+ and [Fabric API](https://modrinth.com/mod/fabric-api) | `blockflight-<version>+26.3.jar` |
| 1.21.11 | [Fabric Loader](https://fabricmc.net/use/) 0.20.1+ and [Fabric API](https://modrinth.com/mod/fabric-api) | `blockflight-<version>+1.21.11.jar` |
| 26.3 | [NeoForge](https://neoforged.net/) 26.3 | `blockflight-<version>+26.3-neoforge.jar` |
| 1.21.11 | [NeoForge](https://neoforged.net/) 21.11 | `blockflight-<version>+1.21.11-neoforge.jar` |
| 1.21.1 | [NeoForge](https://neoforged.net/) 21.1 | `blockflight-<version>+1.21.1-neoforge.jar` |
| 1.20.1 | [Forge](https://files.minecraftforge.net/) 47 | `blockflight-<version>+1.20.1-forge.jar` |

Put the jar in your `mods` folder. Minecraft 26.x needs Java 25, 1.21.x Java 21, 1.20.1 Java 17 (the official
launcher ships the right one). NeoForge and Forge have every feature except Replay Mod support (Fabric-only).

**Updates:** from 0.9.6 on, the game tells you before the title screen when a newer version is out for your Minecraft version and mod loader,
at every start until you have it. *Download* gives you the link to the right jar: put it in your `mods` folder, delete the old one and start the
game again. *Don't tell me again until the next version* silences that one version, and *Update notice* at the bottom of the **K** menu
switches all of it off. To find out, the game asks GitHub once at each start. It sends nothing about you or your game (GitHub sees your IP
address, as with any web page), and with the notice off it doesn't ask. Versions before 0.9.6 can't tell you.

**On a server** with 0.12 everybody needs 0.12, because that has new items. The other way round it works: with 0.12 you can still
join a server that has 0.9.x, 0.10.x or 0.11.x, only without what's new. So update your own game first, and then the server.

## Radio setup (RadioMaster Pocket / EdgeTX)

1. Plug the radio in over USB and choose **USB Joystick (HID)**. The default "Classic" mode works.
2. Press **K** (Blockflight menu) → **Controller Calibration** and follow the steps: circles with both sticks and
   every switch, let go, push each channel in turn, then circles with the left stick only. Save.
3. **Switch Bindings** → *Bind* next to **Arm / disarm** → flip your arm switch on. Bind other actions the same way.

On Linux the radio is read through SDL3 from `/dev/input/event*`; a normal desktop login already has access.

## Without a radio

1. Press **K** → **Calibration**, click **Keyboard + mouse**, then *Back*.
2. Put the goggles on (see *Quick start*), arm with **N** and hold **W** until the drone climbs.

Every flight starts in angle mode, where the drone levels itself and the mouse flies it:

| | Angle mode | Acro (**M**) |
|---|---|---|
| Mouse left/right | turns the drone | nothing |
| Mouse forward/back | tilts it forward or back, and it stays tilted | nothing |
| Mouse wheel pressed | levels it out | nothing |
| A/D | tilts it sideways while you hold the key | turns it |
| W/S | more or less throttle, which stays where you leave it | the same |
| Arrow keys | tilt it while you hold them | roll and pitch it |

- The drone turns and tilts by as many degrees as the mouse would turn your view in the game, as fast as its frame and your rates allow. *Mouse sensitivity* and *Invert mouse tilt* are
  at the bottom of **K → Physics**, and above them *Max angle*, which it never leans beyond.
- The OSD shows both sticks, so you see your throttle and how far the drone is to tilt. The more it's tilted, the more throttle it needs to keep its height.
- With the motors off, in turtle mode and while GPS Rescue flies, the mouse does nothing. If the rescue has taken over because of a lost link, any of these keys gives you control back
  once the link is there again.
- M is the key for *Angle mode* since 0.11.4. If you've had an older version before, your game still has none for it: set it in *Options › Controls › Key Binds › Blockflight*.

## Your real quad's settings (Betaflight)

1. Connect the quad to the Betaflight App, open the **CLI**, type `diff all` and copy all of the text that comes (`dump` works too).
2. In the game: **K** → **Drone Profiles** → **Import from Betaflight...** → *Paste what you've copied*. You see what was found and choose what to take.
3. **Import.**

- **Rates & throttle** make a new drone profile with the quad's name: its rates (Betaflight, Actual, KISS, Raceflight or Quick), throttle curve and limit, angle limit and motor
  idle, from whichever of its rate profiles you pick. Camera, field of view and the rest come from the profile you had. No profile is ever overwritten.
- **OSD layout** puts the elements where they are on the quad, shows and hides them the same way, and takes its units. Analog and digital (HD) layouts both work. What only Blockflight has (range,
  payload, props...) moves out of the way if it has to. Your layout from before is kept in `config/blockflight/osd-before-import.json`.
- **Video channel:** if the quad is on the race band (R1–R8), so are you.
- What can't be taken over is listed on the screen, e.g. a throttle limit of the type *CLIP*. PIDs and filters never are: Blockflight's flight controller has none to set.
- Works with Betaflight 4.0 and newer. INAV and others keep their settings differently.

**The other way round:** *K → Rates & Throttle → Copy these for Betaflight*, at the bottom of the list, copies the profile's rates and throttle curve as lines for the CLI. Paste them there, check them, and
type `save`. They change the rate profile that is selected on the quad, and nothing else.

## Quick start

- **Creative:** press **B** (quick deploy): a 5" drone with a full pack is placed in front of you and you're in the
  goggles. Throttle down, flip arm, fly. **R** resets, **V** changes the view, **H** takes the goggles off.
- **Freecam:** pick *Fly as: Freecam* at the top of the **K** menu and press **H**. Needs nothing on the server.
  Its picture is always clear: no static from distance or blocks. Only your render distance limits it, and *At range
  limit* still decides what happens there.
- **Survival:** craft a drone, a matching LiPo, *FPV Goggles* and a *Radio Transmitter*. Place the drone (the radio
  links to it), right-click it with the LiPo, wear the goggles and press **H**.

Arming works like Betaflight (throttle low, switch off → on); the OSD says why it's refused (THROTTLE, NO BATTERY,
RX LOSS...). Your body stays where you stand (hits still push it), and range is limited by render distance.

## Frames and parts

The frame fixes the hardware, the same for everyone. Your profile still sets rates, throttle, camera and angle mode.
The physics, collision and battery settings in the **K** menu only apply to Freecam.

Server owners can change each frame's hardware in **K → Server Rules → Frames**: weight, thrust, responsiveness,
drag, collision size, crash speed, invincible/waterproof, the LiPo (or no drain at all), prop damage, the video transmitter
and the payload limit. The table shows the defaults.

| | 3" | 5" | 7" | 10" |
|---|---|---|---|---|
| Reference build | 1404 3800KV, 4S | 2207 1750KV, 6S | 2807 1300KV, 6S | 3115 900KV, 6S |
| Weight with pack | 250 g | 650 g | 1050 g | 2000 g |
| Thrust per motor | 550 g | 1600 g | 2000 g | 4000 g |
| LiPo | 4S 650 mAh | 6S 1300 mAh | 6S 3000 mAh | 6S 6000 mAh |
| Max payload | none | 900 g (3 TNT) | 1.5 kg (5 TNT) | 2.4 kg (8 TNT) |
| Video transmitter | 25 mW | 400 mW | 1 W | 1 W |
| Motor sound (fades out at) | quiet, high whine (40 blocks) | 64 blocks | louder, lower (80) | loudest, deep hum (112) |

Right-click a placed drone nobody is flying:

- with **its LiPo** to put it in or swap it (you get the old pack back with its charge). Other sizes don't fit.
  A new drone has no pack, and won't arm without one. Craft a LiPo with redstone to recharge it;
- with **Spare Props** to fit a new set;
- with a **warhead** to mount it (5"/7"/10", within the weight limit): it's now a kamikaze drone;
- with a **Payload Dropper** (100 g), then with warheads to load up to 5 within the weight limit;
- with a **Scout Component** (80 g, every frame, the 3" too) or a **Dummy Payload** (5"/7"/10", within the weight limit) in the warhead's place (see
  *Scout Component* and *Practising with a dummy*);
- with a **VTX** to upgrade its video transmitter (only to a better one than the frame came with, see below);
- with a **Fiber Spool** (5"/7"/10", 300 g of the weight limit) to fly it on a fiber instead (see *Drones on fiber*);
- with an **empty hand** to take one part off (a loaded warhead, then the dropper or warhead, then a fitted VTX or spool, then
  the LiPo).
  **Sneak** with an empty hand to pick up the whole drone, parts and all.

A drone keeps its charge and prop damage between flights, including a crash after you've left the goggles (it flies
on and hits what's ahead). In survival (`persistentWear`) only a LiPo and Spare Props fix them; in creative **R** gives a fresh pack and new props. Freecam starts every flight fresh. Damaged props show
on the model (blades snap shorter) and in the OSD's *Props* element (green / yellow / red per prop).

You can see what a drone carries, in the world and in your hand: its LiPo (its lights are on while one is in), the antenna
of its VTX, its warhead (olive HE, grey-green thermobaric with a red band, black AP, purple creative ones, a blue dummy), its second camera (Scout Component) or the dropper
with the bombs left in it. If those are too big for its legs, it gets longer ones, so that they stay clear of the ground. The
camera sits at its pilot's uptilt.

### Being shot at

A drone has five hitboxes that fit what you see and turn with it: the main frame (with the battery, camera and payload) and
the four props. **F3+B** shows them, the frame in red and the props in yellow.

- **The frame:** the drone is wrecked with everything on it, and an armed warhead goes off.
- **A prop:** only that prop suffers. An arrow, bolt or trident breaks it; anything else, like a TaCZ bullet, takes 10% per
  point of damage. Down to about 50% the quad still flies, only shaky. Below that it drifts and spins, and without a prop it
  falls, but you can pick it up and fit Spare Props. Armed on the ground it lies still until the throttle nearly lifts it, then
  tips over to the broken side. With every prop gone the motors run, but nothing moves it.
- **All of it at once:** explosions, splash potions and wind charges wreck the drone. A punch knocks it down whole, as an item.

Shots at the props are most of the hits, as they surround the frame. If a frame's *Prop damage* is off in the server rules,
they wreck the drone too.

**With TaCZ**, aim ahead of a flying drone as far as the bullet needs, no more: a player's bullets hit it where the shooter sees it. The server knows how far their picture is behind (up to
300 ms of ping). Before 0.12 it took a player's drone to be standing still, so that whoever aimed right missed it by blocks.

### Video transmitters

Every frame comes with a VTX; craft a better one and right-click it onto the drone. A stronger VTX loses less signal
to the blocks between you and the drone and keeps a clean picture closer to the edge of range, but draws more from the
pack while armed (a lot on a 3", hardly anything on a 10").

| VTX | Signal lost to blocks and bends | Static starts at | Extra draw | Recipe |
| --- | --- | --- | --- | --- |
| 25 mW (3" stock) | 1.5× | 60 % of range | | |
| 400 mW (5" stock) | 1× | 75 % | | |
| 1 W 5.8 GHz (7"/10" stock) | 0.6× | 85 % | 7 W | lightning rod over copper, copper / redstone, gold ingot, redstone |
| 1.3 GHz | 0.25×: gets through buildings | 90 % | 13 W | lightning rod over gold, redstone block, gold / gold, ender pearl, gold |

Metal is the exception: nothing gets through it, whatever the VTX.

### Drones on fiber

A **Fiber Spool** (glass, glass, glass / redstone, iron, redstone / glass, glass, glass) takes the place of the video transmitter. The video and your
commands then go through a glass fiber that unwinds behind the drone:

- **Nothing disturbs it:** no jamming, no static from distance or blocks, nobody on the same channel in the way, and nobody else can watch. Radars, mobs,
  interceptors and nets still get the drone.
- **The range limit stays:** your game gets nothing from further away than your render distance, whatever carries the signal: 176 blocks from your body at 12 chunks. The picture is perfect up to there and then
  gone at once. So the OSD warns `RANGE LIMIT` 16 blocks before the edge, sooner if you're fast (by radio too).
- **It runs out.** A new spool has 400 blocks of fiber (server rule *Fiber length*), and every block flown takes one, back and forth too: it never
  rewinds. The OSD shows `FIBER 312m` in the place of the link quality, in red for the last 50. After that the link is gone and your failsafe takes over
  (GPS Rescue still flies home).
- **What's used stays used**, also when the spool or the drone is in your inventory. In creative, **R** gives a new one.
- **300 g** count against the payload limit: a 5" still lifts 600 g (2 TNT) next to it, a 3" can't carry a spool.

**The fiber lies in the world.** Behind the drone it sinks to the ground, onto roofs and trees, and stays there: thin, but it glints in the light, and you can see it from about
50 blocks away.

- **Follow it** and you find the pilot: it ends at their feet.
- **Shears cut it**, with either mouse button. Hands, other tools, arrows and bullets don't. A blast tears it only close by: a creeper or TNT within about 3 blocks, a big warhead
  from further away. The pilot gets `NO FIBER` and the failsafe, as when it's used up.
- **After a cut** the drone hears nobody until its pilot is within 8 blocks of it and puts the goggles on again: then a new fiber goes from their feet to the drone. An uncut one
  goes on with the next flight, from wherever the pilot is by then.
- It disappears 10 minutes after the last flight (server rule *Fiber stays*; 0 = nobody can see or cut it), and when the world is closed.

### Antenna Mast

Lightning rod / copper, redstone, copper / iron. Right-click it with your radio, and your goggles have a second antenna, as long as you're
within 32 blocks of the mast. They take the picture from whichever antenna gets it better: sit in a bunker with a mast on its roof, or
behind a hill with one on top. The OSD says `LQ 87 ANT` while it's the mast's. How far you can fly still counts from your body.

Your radio sends from the mast too. So a *Direction Finder* leads to the mast, not to you.

### Blocks and the video signal

What's between you and the drone takes signal, by what it's made of. Per block, for the stock 400 mW VTX:

| Material | Signal lost per block |
| --- | --- |
| Metal: iron, gold, copper and netherite blocks, anvils, iron doors and bars | all of it, for every VTX |
| Water | 50 % (server rule *Water blocks signal*, 0–100 %) |
| Stone, ores, bricks, concrete, terracotta, and anything it doesn't recognise | 3.5 % |
| Dirt, grass, sand, gravel, clay | 2.5 % |
| Wood | 1.5 % |
| Leaves, plants, wool, snow, hay | 0.5 % |
| Glass, ice | 0.4 % |

Thin blocks count for how much of the block they fill: a slab half, a door about a fifth, flowers and torches
nothing. The signal also finds its way round things: out of a window, over a hill, round a building. A bend costs
signal (up to 40 % for a right angle on the stock VTX; better VTXs bend better), and the cheapest way wins. Nothing
sets a floor: sealed in metal, two blocks under water or deep in a cave, the picture is gone. The radio link isn't
the video link, so you can still fly back out blind. Without *Fair play* (see *Configuration*), *K → Signal loss* scales all of
this, and *Blocks weaken signal* turns it off. Freecam isn't affected: its picture is always clear.

## Warheads

Craft a casing with 1 to 8 TNT: each TNT adds 2 blast power and 300 g. A drone with a warhead always flies as the
real entity, even with Freecam selected.

| Type | Casing | What it does |
| --- | --- | --- |
| HE | copper ingot | Blast plus fragments: kills an unarmored player in the open within about 4.5 blocks at 3 TNT (3 at 1 TNT, 6 at 8 TNT) and hurts out to about 2.5 times that; cover protects, but glass and leaves hardly do. Gentle on blocks: a small crater (about half of TNT's at 3 TNT, twice as wide at 8 TNT as at 1), stone only cracks where it hits, and the fragments shatter glass and leaves they reach and fly on through (up to 4 blocks of it). |
| Thermobaric | redstone dust | A pressure wave that reflects off walls and builds up where it's enclosed: devastating in a room, bunker or tunnel, even with the window or door you flew in through; weak in the open, beside a wall or in a trench. Reaches around pillars and corners, hits again with each echo, throws mobs the way it flows, blows out glass, doors and other blocks weaker than stone (if warheads may change blocks), lights TNT, sets fire. |
| AP | iron ingot | A shaped charge along the nose: a crater where it hits, a jet that holes the wall, deeper the bigger the charge and the softer the block (see below), a scab blown off the back, and a cone of spall that breaks weaker blocks and hits whoever is behind. The best at breaking blocks. |

How deep an AP warhead goes, in blocks. Harder blocks (iron, diamond, deepslate) hold better than stone, and their
holes are narrower. Obsidian and other blast-proof blocks stop any of them.

| AP charge | Stone | Deepslate | Iron block |
| --- | --- | --- | --- |
| 1 TNT | 1 | 1 | 0 |
| 3 TNT | 3 | 2 | 1 |
| 8 TNT | 7 | 4 | 3 |
| Creative 500 | 48 | 32 | 22 |

- **Arm payload** (**Y** / switch) makes it live. It's separate from motor arming, and every new flight starts safe.
- While armed it goes off when the drone **hits something nose-first**, or on **Detonate** (**U**), unless jammed.
  Shot down armed, it goes off where it's hit; shot down safe, it's wrecked, warhead and all.
- Taking the goggles off doesn't make it safe. A drone left armed in the air falls and goes off where it lands (any fall from
  about 20 cm up). Left on the ground it stays there, live: a shot, a blast or a **punch** sets it off, and so does a fall when the
  block under it is broken. To make it safe, put the goggles back on, or pick it up (sneak and right-click with an empty hand).
- Kills count as the pilot's (or the shooter's, if it was shot down armed).
- **Creative Warhead** (no recipe): right-click it in the air to pick the type and a power of 1–500. Always 1.2 kg,
  fits any 5"/7"/10". Huge blasts can make the server stutter for a moment; owners can cap them.

### Practising with a dummy

A **Dummy Payload** is a warhead's casing full of sand: blue dye and 1 to 8 sand, 300 g each, so 300 to 2400 g. It goes where a warhead goes and weighs the same, but can't be armed and never goes
off. When you've hit something, a note tells you what a real one would have done: *good hit*, *too slow* or *not with the nose*. The droppers don't take it. The OSD says `DUMMY 900G`.

## Dropper

A drone with a Payload Dropper carries up to 5 warheads. With the payload armed, **Drop** (**G** / button) releases
one; it falls with the drone's speed and goes off by type where it lands. The drone gets lighter at once. Shot down
with the payload armed, all its warheads fall live.
**Down camera** (**Z**) points the FPV camera straight down with an impact marker where a bomb would land now.

## Radar

| Item | Recipe | What it does |
| --- | --- | --- |
| Drone Radar | copper, ender eye, copper / lightning rod / iron, redstone block, iron | Tracks the drones flying above it. Gives a full redstone signal while it tracks a red one. |
| Portable Radar Map | lightning rod / copper, glass pane, copper / iron, redstone, iron | Shows the radar's scope on your screen while you hold it. The white arrow is you. |
| Radar Screen | 3 iron / 3 glass panes / copper, redstone, copper | Shows the scope on its front, for everyone within 64 blocks. |
| Handheld Radar | copper, ender eye, copper / iron, glass pane, iron / redstone | A small radar of your own, in either hand (see *Handheld Radar*). |
| Drone Alarm | red stained glass / iron, note block, iron / iron, redstone, iron | An air-raid siren, heard up to 128 blocks away, and a flashing light. |
| Drone Interceptor | dispenser, iron, dispenser / iron, redstone, iron / iron, iron block, iron | Shoots down the red ones (see *Drone Interceptor*). |
| Interceptor Missile | iron / iron, TNT, iron / redstone, gunpowder, redstone | What the interceptor is loaded with. |

**Linking:** right-click the radar with the map, the screen, the alarm or the interceptor in your hand, then place it if it's a block.
A map also takes over the link of a screen, an alarm or an interceptor that you click with it, if the radar itself is out of reach. All this works in adventure mode too, so on maps.
Sneak to place a block against the radar instead. To link a placed block to another radar, break it and link it again.
A link works anywhere in the same dimension. The alarm goes off on redstone too, so one next to the radar needs no
link, and the radar's redstone signal can switch on a Drone Jammer, an interceptor, lamps or dispensers.

**What it sees.** A drone is detected once it has been at least 3 blocks above the radar, in range and in view, for
more than a second (server rules *Radar minimum height*, *Radar detection time* and *Radar range*):

- **Range** goes with the drone's size, as for a real radar: 88 blocks for a 3", 113 for a 5", 134 for a 7" and 160 for
  a 10", in a straight line.
- **Blocks in the way** count by their real shape, on the straight line from the antenna to the drone (the beam is about half
  a block wide). Put the radar on a hill or a roof; a pilot can hide behind one.

  | In the way | A 5" is seen up to |
  | --- | --- |
  | Nothing, or grass, flowers, torches, redstone dust | 113 blocks |
  | Stone, ore, brick, dirt, sand, wood, water, lava, metal or glass blocks, iron doors | not seen |
  | Leaves, wool, hay | 1 block thick: 101, 5: 64, 10: 36 |
  | Ice | 1 block thick: 107, 5: 85 |
  | Iron or copper bars | 62 |
  | A glass pane | 54 |
  | A closed wooden door | 28 |
  | A copper grate | 10 |

  At the edge of a wall or a hill the range shrinks as more of the beam is covered: level with the edge it's about half.
- **Next to the radar:** the antenna looks over an alarm, a slab, a lever or redstone. A full block (also a Radar Screen) hides
  drones less than about 8° above the horizon on that side, and one on top of the radar blinds it to what's overhead.
- **Movement:** it notices turning props or a moving drone, also one falling after its pilot left the goggles. One parked
  on a roof with its motors off doesn't show.
- **The scope** is north up, with a ring every quarter of the range. The antenna turns once a second, and each point is
  where the drone was when the beam last passed, with its height above the radar. A drone that drops out of view keeps
  its last point for 2 seconds.
- **Red or green:** green points are drones that belong to whoever placed the radar, or to a player in the same scoreboard
  team (`/team`). They don't set off the alarm or the redstone signal, and interceptors leave them alone. It goes by the drone,
  not the pilot, so a stolen drone still shows green. To practise against your own defences, right-click your radar with an empty
  hand: then every drone is an enemy, yours and your team's too. Do it again to switch back.
- **Freecam** can't be detected, jammed or shot down: it's a camera, not a drone in the world.

### Handheld Radar

Hold it in either hand, and you have a radar of your own on the screen: you in the middle, north up, nothing to link or place. It works like the block, only not as far: 80 blocks for a 10", 67 for a
7", 57 for a 5" and 44 for a 3" (server rule *Handheld radar range*). Blocks hide drones from it, and they have to be at least 3 blocks above you. Green is yours or your team's, red anybody else's.
With a map in the other hand you see both scopes. It's off while you fly.

### Scout Component

Redstone / copper, spyglass, copper / iron. It's a second camera in the warhead's place, and goes on every frame, the 3" too.

- **What it marks:** enemies in your FPV picture (also in the one of the down camera) within 64 blocks (server rule *Scout range*) that nothing hides. Half a second in the picture is enough. Enemies are players
  outside your scoreboard team, and hostile mobs. Players in creative or spectator mode and invisible ones aren't marked, and neither is a Freecam.
- **Who sees it:** you, as orange brackets around them in the goggles. And you and your team, as orange dots on Handheld Radars, and on the maps and screens of your radars.
- **For how long:** until 5 seconds after the drone last saw them, where that was. So whoever goes into a house is gone from the radars a moment later.
- Jammed completely, it marks nothing. On fiber nothing jams it. The OSD says `SCOUT 2` for two marks.

### Drone Interceptor

A box of four tubes on a stand, two blocks high. Linked to a radar and loaded with missiles, it shoots down the enemies (red
points) its radar tracks, as long as redstone has it switched on.

- **Loading:** right-click it with Interceptor Missiles, or use a hopper or a dropper. An empty hand takes one out.
- **By itself:** with a lever on, or on the radar's own redstone signal, it shoots at every enemy the radar has tracked for 2
  seconds. **By button:** one shot. If the radar has only just found the enemy, that shot waits until the 2 seconds are up.
- **The shot:** a rocket's roar at the tubes, heard up to 160 blocks away, and a column of smoke that shoots 25 blocks out of them and
  hangs there for a few seconds. The farther away the drone, the longer the missile takes: 1 second for every 50 blocks, but never less
  than half a second. In the last second you hear a whoosh around the drone that swells. Then the drone blows up and leaves a dark cloud
  with falling sparks, if the radar sees it at that moment.
- **Getting away:** you don't see a missile fly, and turning doesn't help. Leave the radar's view before the time is up: drop to less
  than 3 blocks above the radar, or put a hill or a wall between you and it. Then the missile is wasted and goes by. Flying away gives
  you more time, and beyond the interceptor's or the radar's range you're safe.
- **One missile at a time** for each enemy, however many interceptors are linked to the radar.
- **Where to put it:** with free space in front of the tubes (they point up at 45°, the way you looked when you placed it), up to
  160 blocks from the drones it should reach, and a few blocks from the radar, or it hides low drones on its side.
- An armed warhead on the drone goes off too. The missile's own blast is that of a 1 TNT HE warhead, so people nearby get hurt.
  Kills count for whoever placed the interceptor.
- Server rules: *Interceptor range* (0 = off), *Interceptor delay*, the 2 seconds, and *Missile speed* (180 km/h).
- For maps with commands: `/data get block` shows how many missiles it has shot (`fired`) and how many drones it has shot down (`hits`). Ask
  its lower half. A radar can belong to a team without a player: give it any `owner` and, as `owner_name`, a name you've put in the team, e.g.
  `/team join red RedBase` and `/data merge block <pos> {owner:[I;0,0,0,1],owner_name:"RedBase"}`.

## Direction Finder

Three lightning rods / copper, compass, copper / redstone. It leads you to whoever flies the drone: hold it and turn. The meter under the crosshair and the
beeps, which only you hear, rise the better it points at the pilot's radio and the closer you are.

- **Finding the pilot:** there's no arrow, as on a real one. Turn until it's loudest, walk that way, turn again. Or take the direction from two places: the
  pilot sits where the two lines cross. The white mark stays at the loudest of the last two seconds.
- **The scale** is in decibels: 6 dB more is half as far away. Pointing 30° beside the radio costs 3 dB, 60° costs 10, and from the side there's hardly anything
  to hear. With the pilot right behind you it's 15 dB quieter than straight ahead, and it flutters by about 1 dB all the time.
- **Range:** 200 blocks in the open and straight ahead (server rule *Direction finder range*, 0 = off). Blocks in the way weaken the radio as they weaken a jammer: ten
  blocks of stone take a third of its range, and metal stops it.
- **Hiding from it:** link your radio to an *Antenna Mast* and it leads to the mast, up to 32 blocks from you. Or fly on fiber: that has no radio at all.
- It leaves out your own radio and those of your scoreboard team, and nobody can find a Freecam.

## Enemy drone crews

From the third day on, pillagers with drones can set up near you by day, 48 to 80 blocks away: a **scout pilot**, a **kamikaze pilot** and two guards with crossbows.

- **The scout** circles over the place where you were when it took off, 22 blocks up, for a bit more than two minutes, and comes back after a break. It sees you from up to 40 blocks away. A
  roof, a wall or leaves hide you, glass and nets don't. In the dark it only sees you where the light level is 7 or more.
- **When it has seen you for 5 seconds in all, a horn sounds.** The guards set out for the place where you are, and the kamikaze pilot sends a 5" there with the lightest warhead (HE, 1 TNT).
  He has one on Easy, two on Normal and three on Hard, sends one at a time, at least 20 seconds apart, and only while the scout sees you.
- **It flies to the place where you were when it took off, and never follows you.** You hear it come: run 8 blocks and it misses. Without armour a direct hit kills.
- **Everything you have works on them:** they're red on a radar, interceptors shoot them down, near a jammer they fall, a kamikaze goes off at a net, and arrows, guns and your own drone get
  them too. Put on your goggles, on the scout's video channel (one of R1 to R7), and you see what it sees.
- **The pilots** don't defend themselves. Find them with the *Direction Finder*. Without its pilot the scout flies home and lands there, and is yours. They drop the drones they still have, and their
  goggles and radio half of the time.
- After about a quarter of an hour the crew moves on.
- **With TaCZ and Armed Pillagers** (1.21.1 and 1.20.1) the two guards carry guns. The pilots keep their radios.

Server rules: *Crews come* is how likely one is every 10 minutes of a day (25 %, 0 = never). They also never come on Peaceful, or where Minecraft's own patrols are switched off (`/gamerule spawn_patrols
false`, before 1.21.11 `doPatrolSpawning`). Without *Kamikaze drones* they only scout and send their guards. Where the game rule for mob griefing is off, their blasts break no blocks.

**In creative** the *Enemy Drone Crew* puts one down where you click. They leave players in creative alone, so switch to survival to meet them. **For maps:** any pillager with FPV Goggles on its head and a Radio in its main hand is a pilot. It flies the 5" drones in its inventory
that have a LiPo: plain ones scout, ones with a warhead (any type) are kamikazes. A scout and a kamikaze pilot work together up to 32 blocks from each other, and yours never move on. On 1.21.11 and newer:

```
/summon pillager ~ ~ ~ {equipment:{head:{id:"blockflight:goggles"},mainhand:{id:"blockflight:radio"}},Inventory:[{id:"blockflight:drone",components:{"blockflight:battery_charge":1.0f}}]}
```

## Your own drone pilot

Right-click a grown villager with **FPV Goggles** and then with a **Radio**, and he's your drone pilot: he stays where he is and flies for you.

- **His drones:** right-click him with a 5" that has a LiPo, up to 8 of them. Plain ones are for scouting, ones with a warhead (any type) are for sending. He charges them himself. He doesn't
  take other sizes, droppers, dummies or fiber. If his scout has a *Scout Component*, what it sees is on your team's radars as well.
- **Scouting:** his scout circles over him, 22 blocks out and 22 up, for 3 minutes, and rests for one. Hostile mobs that it sees glow, at night too: he has a better camera than the enemy. When it
  finds an enemy drone crew, he tells you where. Right-click him with an empty hand to switch scouting off and on.
- **Sending a drone:** look at a place and hold right-click with your own radio for a second. Up to 128 blocks from you and 96 from him, but at least 10 blocks away from you. One of his drones with a
  warhead flies to that place (not after anybody who leaves it), and kills count as yours. He can only fly one at a time: if his scout is up, it comes home by itself.
- **Taking things back:** sneak and right-click him with an empty hand, once for each drone, then for the radio, then for the goggles. After that he's a villager like any other, with his trades.
- He needs open sky next to him, and only flies while a player is within 80 blocks. If he dies he drops everything, and a scout that's still up comes home and lands.
- His drones are yours: green on your radar, and hostile mobs shoot at them. His scout's video is on channel R8. An enemy's *Direction Finder* hears his radio, so in PVP he's also a decoy.

## Anti-Drone Net

Eight string around a stick make 8 nets. A net is a thin sheet, upright, or level if you look up or down while you place it. A click on a
net adds the next one to the same sheet, on the side you clicked, so a wall or a roof is quickly made (sneak to place one against it instead).

- **People, animals, arrows and bullets go through.** Only drones and the warheads they drop don't.
- **A caught drone hangs there** with its props stopped, and the OSD says `TANGLED`, until somebody picks it up or breaks the net. In
  creative, **R** brings it back too. Cobwebs catch drones the same way. A Freecam flies through both.
- **An armed warhead goes off at a net** if the drone hits it nose-first, as at any block. So hang nets a few blocks away from what they protect.
- **Blasts tear nets**, HE within about 1.7 blocks (1 TNT) to 3.4 (8 TNT), and nets are no cover from a blast.
- They don't hide a drone from a radar, and take no signal.

## Keys

Change keys in *Options › Controls › Key Binds › Blockflight*, and Hold/Toggle in *Switch Bindings*.

| Key | Action | Key | Action |
|---|---|---|---|
| K | Blockflight menu | Y | Arm payload |
| H | Goggles on/off | U | Detonate |
| B | Quick deploy | G | Drop (dropper) |
| N | Arm | Z | Down camera |
| R | Reset drone | I | Watch video on your channel |
| V | Camera view | J | Record video (DVR) |
| M | Angle mode (only in the goggles) | | |

GPS Rescue and Replay play/pause have no key by default. What the mouse, W, A, S, D and the arrow keys do is under *Without a radio*.

**With TaCZ**, both mods use H, G, Z, V and R. With a gun in your hand such a key is the gun's; in the goggles the gun gets no keys or clicks. So put
the gun away to put the goggles on, or give one of them another key.

## More features

- **Lost video:** as the signal fades, the snow covers the picture and the OSD in it. When your drone is destroyed or
  blows up, the goggles show a second of full static, then come off. When the link is lost the screen is full static until it's back, and says why: `OUT OF RANGE: 176 M`, `JAMMED`,
  `FIBER CUT`, `FIBER USED UP`, `TOO MUCH IN THE WAY` or `RADIO DISCONNECTED`.
  Not in the *Line of sight* view: there you watch the drone with your own eyes.
- **Video link:** static grows near the range edge and behind blocks (see *Blocks and the video signal*; not in
  Freecam); past the
  range limit the quad failsafes (or stops at an invisible wall). Each pilot transmits on R1–R8; with goggles on, **I** watches the nearest pilot on your channel.
- **Two on one channel** disturb each other: whose drone is nearer to you wins, and the other one's picture is static, most of all up high. So your drone looks for a free channel when somebody else near you is on
  yours, and tells you (*K → Video & Failsafe → Look for a free channel*, on by default). Otherwise the OSD says who it is: `R4 IS USED BY ALEX TOO`.
- **GPS Rescue** on failsafe or from a switch: climbs, flies home and lands.
- **Wind:** the same for every player, stronger up high and in storms, calm indoors.
- **Vision:** *Full bright* (client-only) or a *Flashlight*: real light where the camera points
  (straight down with the down camera), which everyone sees. Minecraft's light has no direction, so it's a pool of light
  on what you look at plus a dim trail, not a sharp cone. It needs the mod on the server, and not Freecam.
- **Flight summary:** when you disarm, the OSD shows the flight's time, top speed, altitude, distance and current, lowest
  voltage and mAh used, until you arm again. Move or hide it in the OSD layout editor.
- **Motor sound:** each frame size has its own. In the FPV picture you hear it as the drone's microphone does, with the hum of the frame; from behind, in line
  of sight and with your own ears you hear it from outside. A drone sounds higher as it comes at you and lower as it leaves (Doppler), about 3
  semitones at 30 m/s.
- **Where is it?** A drone 30 blocks away is about 15 dB fainter than one beside you. Left and right is in the two channels, so wear headphones. Behind you it's fainter and duller than in front of you, and behind a wall even
  more so: turn until it's clearest. Minecraft's own *Directional Audio* (*Options › Music & Sounds*) adds above and below. With *Sound Physics Remastered* that mod does the walls.
- **Hit warning** (*K → Camera*): the edge of the picture turns red for a moment when something hurts your body, more so the more it hurts.
- **Hear from** (*K → Camera*): hear the world from the drone, or from your body so your drone fades out as it flies
  away. On a server with the mod, sounds, particles and explosions near your drone reach you however far your body
  is. TaCZ gunshots too, as long as the shooter is within about 128 blocks of your body (how far your game keeps
  track of mobs). Not with Freecam, which the server doesn't know about.
- **Jammers:** a redstone-powered Drone Jammer block and a Handheld Drone Jammer. Full jamming disarms the quad. What's
  between the jammer and the drone shortens its reach by the same table as the video signal, in a straight line: ten
  blocks of stone by a third, one block of metal stops it, and water goes by the server rule. So put it on a roof, not in
  a cellar.
- **Mobs** (skeletons, pillagers, witches, blazes, ghasts, breezes, shulkers, drowned, TaCZ gunners) shoot at drones
  they can see. Server rules `mobsShootDrones` and `mobAccuracyPercent`.
- **DVR:** videos go to `.minecraft/fpv_recordings/`. MP4 needs [ffmpeg](https://ffmpeg.org/download.html) and uses the
  GPU's H.264 encoder when it can; MOV needs nothing. If ffmpeg isn't found, type where it is into *K → Recording → ffmpeg path*. Optionally records the OSD.
  It can film views that aren't on your screen, see *Filming other views*.
- **Sound in videos** (*Record sound*): a video of your screen has what you hear, and each filmed view hears from its own camera, so a siren beside you is loud
  in line of sight and faint on board. Your master volume doesn't matter, unless it's 0. An MP4 gets its sound when the recording ends; if that fails,
  it stays beside the video as a `.wav` and the chat says so. Voice chat and the echo of sound mods aren't in it.
- **Replay Mod** (Fabric): fly Freecam through a replay, also while paused; pause and change speed from the radio.

### Filming other views

Fly in FPV and film the drone from behind: switch on the views you want under *K → Recording (DVR)*. **J** (or your switch) then records
them all at the same time, each into a file of its own, equally long and in sync, so you can cut between them.

| View | File | What it films |
| --- | --- | --- |
| FPV | `..._fpv` | the drone's camera |
| Chase | `..._chase` | the drone from behind. Set its distance, height and how softly it turns under *K → Camera* (your screen's chase view goes by them too) |
| Line of sight | `..._line-of-sight` | the drone from where your body stands. It zooms in as the drone flies away (up to 30x), so that it stays as big in the picture, and out again while something hides it; *Zoom in line of sight* turns that off |

- With none of them on, the recording is what you see on your screen.
- When the drone blows up or is shot down, the chase and line-of-sight cameras stay on the spot for 3 seconds. While you aren't flying, every
  file shows your screen.
- *Record OSD* is for the FPV file only, and only while FPV is what's on your screen.
- **It costs frames:** each view that isn't on your screen has to be drawn on top, which takes about as long as your own picture, and longer with a
  shader pack. So switch on only what you need. If your screen stays below 50 fps (or five sixths of the frame limit you have set, if that is less),
  those views go down to 30 pictures a second, never more than one per screen frame, and the chat message at the end says so.
- **Glass behind glass** or water is only drawn right for the camera on your screen, so that it doesn't flicker there. A camera that sees it from the other side
  can miss the layers at the back.
- **With a shader pack** (Iris), each of them loads the pack once more, which takes a few seconds the first time you put the goggles on, and more of
  the graphics card's memory. On 1.20.1 they can't be kept apart, so packs that blend pictures over time can smear.

## Configuration

- `config/blockflight/client.json`: controller, profile, drone type, camera, vision, hearing, recording, wind, video
  channel, failsafe, key modes, mouse and the update notice (`updateNotice`, and `skippedUpdate`, the version you don't want to hear about).
- `config/blockflight/osd.json`: OSD look and layout (shareable).
- `config/blockflight/controllers/<guid>.json`: calibration and switch bindings per radio.
- `config/blockflight/profiles/*.json`: drone profiles (presets: 3" Freestyle, 5" Freestyle, 5" Racer, 3" Cinewhoop,
  Tiny Whoop, 7" Long Range, 10" Heavy Lift).
- If one of these has a typo, the game goes on with the defaults, keeps your file as `<name>.json.broken` and tells you in the chat what's wrong with it.
  Windows paths need two backslashes in them (`C:\\ffmpeg\\bin`).
- `config/blockflight-server.json`: server rules, also editable in-game under *K → Server Rules* by the host and
  operators. Among them: `fairPlay` and `windPercent` (see below), `fiberLength`, `fiberStaysMinutes`, `quickDeploy`, `requireGoggles`, `requireRadio`, `maxRangeBlocks`, `allowFreecam`,
  `freecamCheck` (see below), `allowFlyingOthersDrones`, `kamikazeMaxExplosionPower` (cap for every warhead, default 500, 0 = no blasts),
  `kamikazeBreaksBlocks`, `persistentWear`, `droneLightLevel`, `allowGpsRescue`, `allowSpectating`, `jammerRadius`,
  `handheldJammerRange`, `handheldRadarRange` (0 = off), `scoutRange` (0 = off), `radarRange` (0 = radars off), `radarMinHeight`, `radarDelaySeconds`, `interceptorRange` (0 = interceptors off),
  `interceptorDelaySeconds`, `interceptorSpeedKmh`, `finderRange` (0 = direction finders off), `mobsShootDrones`, `mobAccuracyPercent`, `enemyCrewPercent`, `enemyKamikazes`, and `frames` (each frame's hardware, by `3in`,
  `5in`, `7in`, `10in`; a value left out keeps its default).

### Fair play

With `fairPlay` on (the default, also in singleplayer), real drones don't go by what each pilot has set in the **K** menu for signal loss, blocks, static, wind
and *Full bright*. Everybody has the full signal loss, blocks weaken the signal, the snow is as thick as it should be, it's dark at night (the *Flashlight* works), and the wind
blows as strongly as `windPercent` says (100 = normal, 0 = calm, up to 200). The same when you watch somebody's video. Rates, camera, hearing and failsafe
stay yours, and a Freecam goes by your own settings as before.

### No Freecam on your server

A Freecam is a camera on the player's computer: it flies through everything, and nobody sees it. That's unfair in PVP. Two rules in
`config/blockflight-server.json`, or in *K → Server Rules*:

- `allowFreecam`: `false` = nobody can start one, and one that's flying ends at once.
- `freecamCheck`: the server asks every player's game whether its Freecam is off, on join and every 10 seconds, with a random number that the answer
  has to repeat. This is what happens to a player whose game says it's on, or doesn't answer for 30 seconds (Blockflight before 0.9.4):
  - `WARN` (default): the player and the operators are told.
  - `KICK`: the player is disconnected and told why. Never the host of a singleplayer or LAN world.
  - `OFF`: nobody is asked.

For maps and other mods: whoever fails the check has the scoreboard tag `blockflight.freecam`, also where Freecam is allowed. So a map can say
`/execute if entity @a[tag=blockflight.freecam]`, and it's up to date within a moment when somebody changes *Fly as*.

The answer comes from the player's own computer. That finds forgotten settings and old versions, but somebody who rewrites the mod can make it lie, and
no server can see through that. It also knows nothing about the freecams of other mods.

### For map makers

- Radars, maps, masts and interceptors can be linked and loaded in adventure mode. To put a drone down there, its item needs Minecraft's `can_place_on` component, which a drone that's picked up again has lost.
- `/execute as @e[type=blockflight:drone] if data entity @s flown run ...` finds the drones that somebody is flying (players and mobs). Their other data: `frame`, `battery`, `vtx`, `warhead`, `dropper`,
  `scout`, `dummy` and `owner`.
- The tag `blockflight.freecam` is on everybody whose Freecam may be on (see above).

## Known limitations

- The box a drone touches blocks with tilts with the quad (on its side it fits through a gap half as wide), but stays lined
  up with the block grid. What shots hit does turn with it.
- Watching needs the pilot's drone to be loaded near you.
- Rain and snow stop at an Anti-Drone Net, though it's mostly holes.
- A radar only works while the game is running its chunk (a player is near enough, or it's force-loaded). Its maps show
  NO SIGNAL otherwise, and its interceptors don't shoot. An interceptor's own chunk has to run too.
- If the server crashes while someone flies with the *Flashlight* on, up to three invisible light blocks can be left
  behind.

## Development

See [docs/DEVELOPMENT.md](docs/DEVELOPMENT.md) for building every version from one source tree (Stonecutter), the
game tests, CI and releases.

## License

[MIT](LICENSE) © 2026 Tobydog
