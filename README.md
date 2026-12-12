# Blockflight (Minecraft 26.3 and 1.21.11 on Fabric, 1.21.1 on NeoForge, 1.20.1 on Forge)

Fly acro-mode FPV quadcopters in Minecraft with a real RC transmitter, such as a RadioMaster Pocket on EdgeTX in
USB-joystick mode. A keyboard debug mode is included for testing.

- **Calibration wizard.** It records stick endpoints and centers, auto-detects which axis is throttle, yaw, pitch
  and roll (and their directions), and detects your stick mode (Mode 1/2/3/4).
- **Switch bindings.** Flip a switch to bind it, as in Betaflight's Modes tab. Actions: arm, angle/horizon mode,
  turtle mode, beeper, reset, goggles, quick deploy, camera view, OSD, DVR recording, arm payload / detonate for
  kamikaze drones, and play/pause for Replay Mod replays (plus a pot for the replay speed). Every action also has a keyboard key in
  *Options › Controls › Key Binds › Blockflight*. Each on/off action (arm, modes, turtle, beeper, recording, payload) can be
  set to **Hold** (on while the switch is in position or the button/key is held) or **Toggle** (each press turns it
  on or off), separately for the radio and the key.
- **Uncrashed-style physics settings**, saved as drone profiles:
  - weight and thrust per motor
  - motor and rotation response
  - prop pitch speed and efficiency falloff
  - air friction, air grip and top drag
  - gravity and prop wash
  - hitbox, bounciness, crash threshold, invincible, waterproof
  - camera angle, FOV and vibration
- **Rates.** Betaflight, Actual and KISS formulas (ported from Betaflight), throttle mid/expo/limit/idle, with live
  rate-curve and throttle-curve graphs.
- **Two drone types:**
  - **Drone entity:** a real, synced drone that other players see. Needs the mod on the server.
  - **Freecam:** a client-only camera rig with the same physics. It needs nothing on the server, so it works on
    vanilla servers too, and can optionally ghost through blocks.
- **[Replay Mod](#replay-mod) support** (Fabric): fly a Freecam drone through a replay, also while it's paused, and
  pause the replay or change its speed from the radio.
- **Kamikaze drone** with an explosive payload. It goes off when it hits something nose-first, or when you press
  Detonate, while its payload is armed. More TNT makes a bigger blast and a heavier drone. A creative-only version
  carries a fixed 1.2 kg payload with a blast power you set from 1 to 500. See [Kamikaze drone](#kamikaze-drone).
- **Real FPV view.** The camera has full 3D orientation (rolls, flips, no gimbal lock) and uptilt. There are also
  chase and line-of-sight views.
- **Night vision for the drone:** *Full bright* (gamma 100, client-only) or a *Drone light* that moves with the drone
  and lights up the world around it (needs the mod on the server). See [Vision](#vision).
- **DVR recording** to MP4 (via ffmpeg, if installed) or a built-in MOV that needs nothing installed, from a radio
  switch, a key or automatically while armed. See [Recording](#recording-dvr).
- **Customizable Betaflight-style OSD.**
  - A drag-and-drop layout editor.
  - Colors, opacity, size and text style.
  - Crosshair styles.
  - Horizon line: line, dashed or pitch ladder, plus optional sidebars. Like Betaflight's artificial horizon, it
    shows the drone's attitude, so a level drone has it through the crosshair whatever the camera tilt.
  - A compass, vertical speed and a stick overlay.
- **LiPo battery.** The pack sags under load, thrust fades as it drains, and the motors cut when it's empty. In
  survival a drone keeps its charge and its props between flights. See [Battery and props](#battery-and-props).
- **Prop damage.** Hard hits break props: less thrust, more shake, and a pull towards the broken side.
- **Wind and weather.** Every player on a server feels the same wind. It's stronger up high and in storms, and
  calm indoors. See [Wind](#wind).
- **GPS Rescue.** On failsafe, or from a switch, the quad climbs, flies home and lands. See [GPS Rescue](#gps-rescue).
- **Video channels.** Each pilot transmits on R1–R8. With goggles on, you can watch whoever flies on your channel.
  Two pilots on one channel spoil each other's picture. See [Video channels](#video-channels-and-watching).
- **Jammers.** A redstone-powered Drone Jammer block and a Handheld Drone Jammer cut drones' links. See
  [Jammers](#jammers).
- **Mod Menu.** If [Mod Menu](https://modrinth.com/mod/modmenu) is installed, its *Configure* button opens the
  same menu as **K**. On NeoForge, the *Config* button in the Mods list does the same.
- **Analog video link.** Static grows near the edge of range and when terrain blocks the signal. Past the range
  limit the quad failsafes. Under *Video & Failsafe* you can:
  - turn **Signal loss** down (0% gives a perfect signal everywhere);
  - turn off **Terrain blocks signal**;
  - set **At range limit** to *Stop at edge*. This is an invisible wall instead of a failsafe, so you never lose the
    drone.
- **Multiplayer.** In Drone-entity mode, other players see your drone flip and roll. The pilot's client runs the
  physics, and the server validates range and relays the motion. In Freecam mode the mod is client-only.

## Install

| Minecraft | Mod loader | Jar from [Releases](../../releases) |
| --- | --- | --- |
| 26.3 | [Fabric Loader](https://fabricmc.net/use/) 0.20.1+ and [Fabric API](https://modrinth.com/mod/fabric-api) | `blockflight-<version>+26.3.jar` |
| 1.21.11 | [Fabric Loader](https://fabricmc.net/use/) 0.20.1+ and [Fabric API](https://modrinth.com/mod/fabric-api) | `blockflight-<version>+1.21.11.jar` |
| 26.3 | [NeoForge](https://neoforged.net/) 26.3 | `blockflight-<version>+26.3-neoforge.jar` |
| 1.21.11 | [NeoForge](https://neoforged.net/) 21.11 | `blockflight-<version>+1.21.11-neoforge.jar` |
| 1.21.1 | [NeoForge](https://neoforged.net/) 21.1 | `blockflight-<version>+1.21.1-neoforge.jar` |
| 1.20.1 | [Forge](https://files.minecraftforge.net/) 47 | `blockflight-<version>+1.20.1-forge.jar` |

1. Install the mod loader for your Minecraft version.
2. Download the matching jar and put it in your `mods` folder.

Minecraft 26.x needs Java 25, 1.21.x Java 21, and 1.20.1 Java 17. The official launcher already ships the right one.

The NeoForge and Forge versions have every feature except [Replay Mod](#replay-mod) support, because Replay Mod only
exists for Fabric. Their settings menu is also in the Mods list (*Config*), instead of Mod Menu. Minecraft 1.20.1 has no
breezes or bogged, so those can't shoot at drones there.

## Radio setup (RadioMaster Pocket / EdgeTX)

1. Plug the radio into the computer over USB and choose **USB Joystick (HID)** when EdgeTX asks.
   Under *Model › USB Joystick*, the default "Classic" mode (8 channels → 8 axes) works.
2. In game, press **K** (Blockflight menu), then **Controller Calibration**, and follow the steps.
   - Your radio is auto-selected if its name looks like a radio. Otherwise pick it from the list.
   - Endpoints: move both sticks in full circles and flip every switch.
   - Centers: let go of the sticks.
   - Push throttle up, then yaw right, pitch forward and roll right, one at a time. Each channel and its direction
     is detected.
   - Move only the left stick in circles. This detects your stick mode.
   - Review the result and Save.
3. Open **Switch Bindings**, click *Bind* next to **Arm / disarm** and flip your arm switch (e.g. SA) to ON.
   Optionally bind angle mode, turtle mode, beeper and reset the same way.

On Linux the radio is read through SDL3 from `/dev/input/event*`. A normal desktop login already has access.

## Drone types

Choose the drone type at the top of the Blockflight menu (**K**), or under *Camera › Fly as*.

| | Drone entity | Freecam |
| --- | --- | --- |
| What flies | A real drone entity | A client-only camera rig |
| Others see it | Yes | No |
| Server needs the mod | Yes | No (works on vanilla servers) |
| Items in survival | Drone, goggles and radio required | Not needed |
| Collisions | Always | Default on; can *ghost through blocks* |

- If you choose *Drone entity* on a server without the mod, the mod falls back to Freecam and tells you.
- Servers that run the mod can disable Freecam with `allowFreecam: false`. Only clients that have the mod can be
  told this, because freecam never talks to the server.
- Both types use the same physics, rates, OSD, arming and range model. The range limit still applies in freecam,
  because the client only has chunks loaded around you.
- A [kamikaze drone](#kamikaze-drone) always flies as the real entity, even if Freecam is selected.
- A drone entity can be **shot down**, also mid-air while someone flies it: arrows, crossbow bolts, tridents, snowballs
  and other thrown things, and other mods' bullets (any projectile entity, e.g. TaCZ guns). Explosions and a player's
  hit destroy it too. It drops as an item, and the pilot gets *Shot down!* and is back in their body. You can't hit
  the drone you're flying yourself.

### Hostile mobs shoot at drones

Hostile mobs that attack from range shoot at a flying drone they can see, with the weapon they'd use on you:

| Mob | Shoots |
|---|---|
| Skeleton, Stray, Bogged (not on 1.20.1), Illusioner | arrows (a stray's slow you, a bogged's poison you) |
| Pillager, Piglin | crossbow bolts (multishot and piercing work) |
| Drowned with a trident | tridents |
| Witch | splash potions of Harming (she walks closer first, because a potion doesn't carry far) |
| Blaze | bursts of three fireballs |
| Ghast | an exploding fireball |
| Breeze (not on 1.20.1) | wind charges |
| Shulker | homing bullets |

- They aim ahead of a moving drone and allow for the drop, but keep vanilla's spread (tighter on Hard, wider on
  Easy) and vanilla's attack timing. A drone that keeps moving is much harder to hit. A blaze's fireballs spread
  several blocks, so blazes mostly miss.
- **Mob accuracy at drones** (server rule `mobAccuracyPercent`, 0–200 %, default 100 %) tunes that aim for every
  mob. 100 % is the above. Lower widens the spread and makes them lead a moving drone less (0 %: 4× the spread and
  no lead, so they shoot where the drone *is*). Higher tightens the spread (200 %: none, every shot on the lead).
  Shulker bullets home in by themselves and aren't affected.
- **Drones come first.** A mob with a drone in sight shoots at the drone, even if it was after you. Once the drone
  is down or out of sight for 3 s, it goes back to what it was doing.
- They only shoot at drones someone is flying, from every game mode (creative pilots too), within their usual
  follow range (16 blocks for a skeleton, more for pillagers, blazes and ghasts).
- A splash potion that bursts within 1.5 blocks of a drone breaks it.
- Modded mobs count too if they're ranged attackers holding a bow or crossbow.
- **TaCZ guns (NeoForge 1.21.1, Forge 1.20.1):** with [TaCZ](https://www.curseforge.com/minecraft/mc-mods/timeless-and-classics-zero)
  installed, a ranged mob holding a TaCZ gun (for example a pillager armed by an add-on like TACZ Armed Pillagers)
  fires it at drones, aiming for the bullet's speed and drop. It waits half a second before the first shot and
  fires at most 5 rounds a second.
- Only a drone entity can be shot. A flight with **Fly as: Freecam** is just a camera, with nothing in the world for
  mobs to see. Kamikaze drones always fly as the entity.
- Not included: the Wither, the Ender Dragon and guardians.
- Turn it off on a server with `mobsShootDrones: false`.

## Kamikaze drone

A drone carrying an explosive payload. Craft a *Kamikaze Drone* from an *FPV Drone* and 1 to 5 *TNT*. Place it and
fly it like any drone entity: the radio links to it, and **H** puts the goggles on.

- **No Freecam.** A kamikaze is always the real entity, so the server needs the mod. If your radio is linked to a
  kamikaze drone, **H** flies it even when *Fly as* is set to Freecam.
- **Pick the payload size when crafting.** Each TNT adds 2 blast power and 300 g. The payload's weight is added to
  whatever profile you fly, so a bigger bang means a heavier drone. It needs more throttle to hover, keeps its momentum
  longer, and turns more slowly:

  | TNT | Payload | Blast power               | Hover throttle, 5" Freestyle |
  |-----|---------|---------------------------|------------------------------|
  | 1   | 300 g   | 2 (smaller than creeper)  | 39%                          |
  | 2   | 600 g   | 4 (TNT)                   | 44%                          |
  | 3   | 900 g   | 6 (charged creeper)       | 49%                          |
  | 4   | 1.2 kg  | 8                         | 54%                          |
  | 5   | 1.5 kg  | 10                        | 58%                          |

  Without a payload the 5" Freestyle hovers at 32%. Small profiles struggle: a 3" Cinewhoop needs 55% throttle with
  1 TNT, 77% with 3 and can barely lift 5 (94%), and a Tiny Whoop can't take off with any payload. The tooltip shows
  the payload, and a bigger warhead hangs under the drone. Kamikaze drones from before 0.3.4 carry 3 TNT (900 g).
- **Arm payload** (radio switch, or **Y**) makes the payload live. It's separate from arming the motors:
  - On the radio it's *Hold* by default (a 2-position switch); the key toggles.
  - If the switch is already on when you put the goggles on (or after a reset), flip it off and on again.
  - A crash disarms the motors but leaves the payload armed.
  - The OSD shows `PAYLOAD SAFE`, a blinking `PAYLOAD ARMED`, or `PAYLOAD SWITCH` when it needs that off/on flip.
    You can move it in the layout editor.
- While the payload is armed, the drone explodes when:
  - it **hits something with its front**: a block, or a mob, player or other drone (never your own body). "Front" is
    the camera's direction: the hit must come from within 60° of where the FPV camera looks, at 2 m/s or more.
    Landing, backing or sliding into something, and glancing scrapes don't set it off;
  - you press **Detonate** (radio button, or **U**), unless a jammer has cut the link.
- Taking the goggles off doesn't make the payload safe. A drone left with its payload armed falls and goes off as
  soon as it touches a block, at any angle or speed (right away if it's already on the ground). Putting the goggles
  back on before that makes it safe, like every new flight. With the payload safe, it just lands.
- The blast is as strong as the payload (it hurts mobs and players up to twice its power in blocks away, e.g. 12 blocks
  for 3 TNT) and breaks blocks. Kills count as the pilot's. Servers can cap the power and turn off block damage (see
  [Configuration files](#configuration-files)).
- A kamikaze drone can be shot down before it gets there. If its payload is armed, the payload goes off where the drone
  is hit (this also happens if another blast or a player's hit destroys it), and kills count for whoever shot it. With
  the payload safe, it just breaks and drops as an item.
- Quick deploy (**B**) always uses a regular drone.

### Creative Kamikaze Drone

A creative-only kamikaze, from the creative inventory's *Tools & Utilities* tab or
`/give @s blockflight:creative_kamikaze_drone` (there's no recipe). It works like a Kamikaze Drone, with a purple
warhead, except:

- Its payload always weighs **1.2 kg** (the 5" Freestyle hovers at 54%), whatever the blast power.
- **Right-click it in the air** to set the blast power with the slider or by typing it, from 1 to **500** (it starts
  at 10). The tooltip shows the setting, and a drone keeps it when placed, picked up or dropped. You can also set it
  with a command, e.g. `/give @s blockflight:creative_kamikaze_drone[blockflight:payload=30]`.
- Power 50 hurts mobs and players up to 100 blocks away and digs a huge crater; power 500 reaches 1000 blocks. Big
  blasts lag the server, and huge ones freeze it while they load the chunks they reach (a 500 blast in open air took
  about 20 seconds in testing). Server owners can lower the limit with `kamikazeMaxExplosionPower`.

## OSD

**K → OSD** sets:

- color and warning color (presets or custom RGB);
- opacity and size;
- text style (shadow, outline, plain, boxed);
- crosshair (Betaflight `-+-`, cross, dot, circle, none);
- horizon line (off, line, dashed, pitch ladder) and sidebars;
- warning blink, units, and analog-static strength.

The settings screen shows a live preview.

**Edit layout** opens a Betaflight-configurator-style editor:

- drag elements to move them (they snap to a grid; hold Shift for free placement);
- right-click an element to hide or show it;
- arrow keys nudge the selected element;
- *Reset layout* restores the defaults.

Positions are saved relative to the screen size, so they survive window and GUI-scale changes. The OSD settings
live in `config/blockflight/osd.json`, so you can share layouts.

## Flying

- **Freecam:** press **H**. The camera starts at your eyes. Arm and fly.
- **Creative or sim style (Drone entity):** press **B** (quick deploy). A drone is placed in front of you and
  you're put in the goggles.
- **Survival:** craft a *FPV Drone*, *FPV Goggles* and a *Radio Transmitter*.
  1. Place the drone on a block. Your radio links to it automatically, or right-click a drone with the radio.
  2. Wear the goggles on your head.
  3. Press **H** to put the goggles on and take them off.
- **Arming** works like Betaflight: throttle low, then flip the arm switch from OFF to ON. If arming is refused, the
  OSD shows why (THROTTLE, ARM SWITCH, CRASH, FAILSAFE, RX LOSS, BATTERY EMPTY, CALIBRATE RADIO). After a refusal, a crash or a
  reset, flip the switch off and on again.
- **R** resets the quad to its launch point, disarmed.
- **Turtle mode** (bound switch, while armed) flips a crashed quad over with the sticks.
- **V** cycles the camera view: FPV, chase, line of sight from your body.
- Your body stays where you stand, so mobs can still get you. Range is limited by your render distance and the
  server's view distance. Raise them for more range.

## Battery and props

Every drone profile has a LiPo pack (*K → Battery & Props*): cells, capacity, the current it draws at full
throttle, and internal resistance. The presets come with typical packs: 6S 1300 mAh (5" Freestyle), 6S 1100 mAh
(5" Racer), 4S 850 mAh (3" Cinewhoop), 1S 300 mAh (Tiny Whoop) and 6S 3000 mAh (7" Long Range). Profiles from before
0.4.0 get the pack of the preset with the same name, or one that suits their weight.

- **Voltage sag.** Punching out pulls the voltage down, and the motors lose power with it. A full pack has more
  punch than a tired one.
- **Warnings:** LOW BATTERY below the profile's warning level (25% by default), LAND NOW below 10%, BATTERY EMPTY
  when the motors cut. An empty pack disarms the quad and won't arm again until it's replaced.
- **OSD:** voltage (whole pack, or per cell under *OSD › Battery: volts per cell*), mAh drawn, and current (off by
  default). The settings screen shows the hover current and the hover time on a full pack, and the time left while
  flying.
- **Props** break in hits faster than the profile's *Prop toughness* (6 m/s by default). The props facing the hit
  take the damage; a hit on the top damages all four, and a landing on the belly none. A damaged prop gives less
  thrust and more vibration. A badly broken one pulls the quad towards its side, harder than the flight controller
  can correct. PROP DAMAGE shows when a prop is below half. Turn *Prop damage* off per profile.

**Upkeep.**

- **Survival:** a drone keeps its charge and its props between flights, also when you pick it up. With the drone on
  the ground (nobody flying it):
  - right-click it with a **LiPo Battery** to swap packs (you get the old pack back, with its charge);
  - right-click it with **Spare Props** to fit a new set.

  Craft a LiPo Battery with redstone dust to recharge it. Server owners can turn this off with `persistentWear`.
- **Creative and Freecam** (and servers with `persistentWear` off): each flight starts with a full pack and new
  props, and **R** refills and repairs.

## Wind

*K → Wind & Weather* turns the wind on or off (on by default), and sets its strength (0–200%), gusts, and whether the
weather makes it windier.

- The wind is worked out from the game time and the place, so every player on a server feels the same wind with
  nothing to sync. Each in-game day has its own direction and strength.
- About 2.5 m/s at 10 m up on an average day at 100%. It's weaker near the ground, and calm where the sky isn't
  visible (indoors, in caves, under trees).
- Rain makes it 1.6× as strong, and a thunderstorm 2.5×.
- It pushes the quad, shakes it in gusts, and slows you down when you fly into it. The OSD can show it (*Wind*
  element, off by default) as an arrow relative to where you're looking.

## GPS Rescue

Like Betaflight's GPS Rescue: the quad climbs to a safe altitude, flies back over its launch point, descends slowly
and disarms on touchdown. Close to home (under 10 m) it just lands where it is. It looks at the terrain between the
quad and home and climbs over it, and climbs higher if it gets stuck. It flies in angle mode and holds off the wind.

- **On failsafe:** *K → Video & Failsafe › On failsafe* is *GPS Rescue* by default. The failsafe can be the range
  limit (with *At range limit: Failsafe*) or the radio being unplugged. Set it to *Drop* to disarm instead, as
  before 0.4.0. When the link comes back, move a stick firmly to take control again. A [jammer](#jammers) always
  disarms the quad, even mid-rescue.
- **From a switch:** bind **GPS Rescue** in *Switch Bindings*. It rescues while the switch is on (Hold on the radio,
  Toggle on a key; no key by default).
- Rescue altitude (30 m above home by default), speed (12 m/s) and descent speed (2 m/s) are in
  *Video & Failsafe*. The OSD shows RESCUE as the flight mode.
- Servers can turn it off with `allowGpsRescue`.

## Video channels and watching

Your video channel (R1–R8, the raceband channels, 5658–5917 MHz) is set in *K → Video & Failsafe*. A random one is
picked the first time you play, so players rarely share one. It's what your drone transmits on and what your goggles
receive. The screen lists the channels in use nearby, with the pilots' names.

- **Watching:** not flying, goggles on (in survival, if the server requires goggles), press **I**. You see the video of
  the nearest pilot on your channel, with a small OSD (their name, flight mode, speed, altitude, voltage). The
  picture gets snowy with distance, terrain and jammers. Press **I** or **H** again to stop. If nobody is on your
  channel, you're told which channels are in use.
- **Interference:** two pilots on the same channel spoil each other's picture. The closer transmitter wins, so the
  further one gets a lot of static. Interference only affects the video, never the control link.
- Only Drone-entity drones transmit. Freecam has nothing on the server to watch.
- Servers can turn watching off with `allowSpectating`.

## Jammers

- **Drone Jammer** (block): on while it has a redstone signal, like a lamp. It jams every drone within the server's
  `jammerRadius` (48 blocks by default), and fully inside half of that.
- **Handheld Drone Jammer:** hold right-click to jam drones within a cone in front of you (64 blocks,
  20° by default). It wears out as you use it; repair it with redstone dust.
- Jamming adds static and lowers LQ, whatever the pilot's *Signal loss* setting. Full jamming forces a disarm, so
  the quad drops, even with GPS Rescue on (a rescue in progress stops too). It can't be armed again until the jam
  lifts. People watching the drone's video see the static too.
- A jammed [kamikaze drone](#kamikaze-drone) can't be set off with **Detonate**, and its payload switch does nothing
  until the link is back. An armed payload still goes off if the falling drone hits something with its front.
- Freecam drones can't be jammed, because they don't exist on the server. Set `allowFreecam: false` if jammers
  matter on your server.

## Vision

Flying at night or in caves can be pitch black. Under *Camera › View*, **Vision** sets how the drone's camera sees:

| | Normal | Full bright | Drone light |
| --- | --- | --- | --- |
| What it does | What you'd see | Gamma 100: everything fully lit | A light (level 15) moves with the drone |
| Works on | Anywhere | Anywhere, also vanilla servers and Freecam | Servers with Blockflight, Drone entity only |
| Others see it | - | No, it's only your screen | Yes, the world around the drone is lit |

- **Full bright** applies in the FPV and chase views, not in line of sight (that's your own eyes). It also drops the
  Darkness effect's pulsing. Shader packs (Iris) may ignore it.
- **Drone light** puts an invisible light block where the drone is, and moves it as the drone flies. It only takes
  air or water, never replaces a block, and doesn't set off observers, redstone or falling blocks. It's gone when you
  switch it off, take the goggles off, or the drone is destroyed, picked up or blows up. With Freecam, or on a server
  without the mod, the drone flies unlit and you're told so. Servers can dim it or turn it off with
  `droneLightLevel`.

## Recording (DVR)

Bind **Record video (DVR)** to a button or switch in *Switch Bindings*. By default it toggles: one press starts
recording, the next press stops it. Set its radio mode to **Hold** to record only while the switch is in that
position, like a DVR switch on real goggles. On the keyboard, **J** starts and stops recording. *K → Recording (DVR)* can also
start recording automatically while the quad is armed (it stops 2 seconds after disarming).

- Videos go to `.minecraft/fpv_recordings/`. Click the chat message to open the file.
- **Format:**
  - *Auto* (default) writes **MP4 (H.264)** if ffmpeg is found, otherwise **MOV**.
  - *MP4* needs [ffmpeg](https://ffmpeg.org/download.html). The mod looks for it on `PATH` and in the usual
    install folders (Homebrew, `/usr/bin`, `C:\ffmpeg\bin`, winget, scoop, Chocolatey). You can also set
    `recording.ffmpegPath` in `config/blockflight/client.json`.
  - **GPU encoder** (on by default): MP4 uses the graphics card's H.264 encoder (NVIDIA NVENC, AMD AMF, Intel
    QuickSync or Apple VideoToolbox) when ffmpeg supports it, checked with a short test encode at startup. It needs
    almost no CPU, so the game keeps its frame rate. Frames are converted to the encoder's format (NV12, BT.709) on
    the graphics card before they leave it, so the mod reads back and pipes 1.5 bytes per pixel instead of 4 and
    ffmpeg has nothing to convert. Without a hardware encoder, the mod falls back to libx264, which runs on the CPU at
    lower priority. *K → Recording (DVR)* shows which encoder will be used. `recording.ffmpegArgs` overrides
    the encoder options entirely, e.g. `-c:v libx264 -preset medium -crf 20 -pix_fmt yuv420p`.
  - *MOV* is built in (Motion-JPEG). It needs nothing installed and plays in VLC, QuickTime and editors, but the
    files are big: roughly 1–2 GB per minute at 1080p60. Convert them with ffmpeg if you need them smaller.
- **Record OSD:** off by default, so you get clean camera footage like HD goggles. Turn it on for analog-DVR-style
  footage. That records exactly what's on screen, including chat.
- Resolution: window size, 1080p or 720p. Frame rate: 30 or 60 fps (constant frame rate). If the game renders
  slower than the video frame rate, frames are repeated. The chat message reports any frames dropped because the
  encoder fell behind.
- No audio is recorded.

### Default keys

Change a key's Hold/Toggle mode in *Switch Bindings* (the *Key mode* column).

| Key | Action                          |
|-----|---------------------------------|
| K   | Blockflight menu                |
| H   | Goggles on/off                  |
| B   | Quick deploy                    |
| N   | Arm (toggle)                    |
| R   | Reset drone                     |
| V   | Camera view                     |
| J   | Record video (toggle)           |
| Y   | Arm payload (toggle, kamikaze)  |
| U   | Detonate payload (kamikaze)     |
| I   | Watch video (your channel)      |
| -   | GPS Rescue (bind a key or switch) |
| -   | Replay: play / pause (bind a key or switch) |

**Keyboard (debug) radio.** Selectable in the calibration screen, in Mode 2:

- W/S: throttle
- A/D: yaw
- Arrow keys: pitch and roll

## Replay Mod

With [Replay Mod](https://www.replaymod.com/) installed, you can fly a drone through a replay as a camera. Replay Mod
is Fabric-only, so this works on the Fabric versions (26.3 and 1.21.11).

- **Fly:** open a replay and press **H** (or flip your goggles switch). In a replay you always fly
  **Freecam**, whatever *Fly as* says and whatever the recorded server allowed. A replay has no server, and Replay
  Mod's own camera can go anywhere anyway. The drone starts at the replay camera's eyes, with the same physics,
  rates, OSD, camera views and vision as always.
- **Real time:** the drone flies at normal speed whatever the replay speed is, even while the replay is paused, so
  you can fly through a frozen moment or a slow-motion scene. Arming, switches, the menu and the DVR keep working
  while the replay is paused.
- **Clean view:** while you look through the goggles, Replay Mod's HUD is hidden: the timeline and buttons in a
  replay, and the RECORDING indicator while it records a live game. It comes back when you take them off.
- **Recording the shot:** use the [DVR](#recording-dvr). With *Record OSD* off (the default), the video is the
  clean camera picture. Replay Mod's timeline is never in it.
- **Where you stand:** signal, *Line of sight* and the range are measured from where you deployed. When you take
  the goggles off, the replay camera goes back there.
- **Recorded flights** play back as ordinary drones: a flight in the recording never takes over your camera.
- **The flight ends** if Replay Mod takes the camera (a camera path, or clicking an entity), or when you jump
  backwards in the timeline, because Replay Mod reloads the world.
- **Keys.** While a replay is open, Replay Mod switches off other mods' keys that are on one of its own keys.
  - For Blockflight these are **B** (quick deploy), **N** (arm), **J** (record), **K** (menu), **V** (camera view)
    and **I** (watch). In a replay, use radio switches for those actions, or move them to free keys in
    *Options › Controls › Key Binds › Blockflight*.
  - **H** (goggles) still works: Blockflight reads it itself. It also toggles Replay Mod's path preview.

### Pause and speed from the radio

- **Play / pause:** bind **Replay: play / pause** in *Switch Bindings* to a button or switch.
  - *Toggle* (the default): each press pauses or plays, like Replay Mod's P key.
  - *Hold*: the switch position decides. ON is paused, OFF is playing.
- **Speed pot:** at the bottom of *Switch Bindings*, click *Bind* next to **Replay speed (pot)** and turn the pot
  (S1 on a Pocket) from one end to the other.
  - Center is 1x. The lower half slows down to 0.1x, and the upper half speeds up to 7.75x, in the steps of Replay
    Mod's speed slider. A small zone around center stays at 1x.
  - The pot moves Replay Mod's slider, so the mouse and P keep working. It only takes over when you turn it.
  - *Normal / Reverse* flips the direction. The live readout shows the speed the pot is set to.
  - In EdgeTX, the pot has to output on a channel, the same as a switch. Add a mixer line with source S1, for
    example on CH6.

## Recipes

- **FPV Drone**: phantom membranes, iron, an eye of ender and redstone.
- **FPV Goggles**: string, leather, glass panes and redstone.
- **Radio Transmitter**: copper, levers, redstone and iron.
- **Kamikaze Drone**: an FPV Drone and 1 to 5 TNT (shapeless). More TNT makes a bigger, heavier payload.
- The **Creative Kamikaze Drone** has no recipe.
- **LiPo Battery**: copper, redstone and a slime ball. Craft any LiPo Battery with redstone dust to recharge it.
- **Spare Props** (4): paper and a stick.
- **Drone Jammer**: iron, copper, redstone and a lightning rod.
- **Handheld Drone Jammer**: iron, copper, redstone and a lightning rod.

## Configuration files

- `config/blockflight/client.json`: selected controller, active profile, drone type, camera view, vision, recording
  settings, wind, video channel, failsafe and GPS Rescue settings, Hold/Toggle modes changed from their defaults
  (`radioModes`, `keyModes`).
- `config/blockflight/osd.json`: OSD look and layout.
- `config/blockflight/controllers/<guid>.json`: calibration and switch bindings, one file per radio.
- `config/blockflight/profiles/*.json`: drone profiles. The presets are 5" Freestyle, 5" Racer, 3" Cinewhoop, Tiny Whoop
  and 7" Long Range.
- `config/blockflight-server.json` (server):
  - `quickDeploy`: `CREATIVE_ONLY` / `ALWAYS` / `NEVER`
  - `requireGoggles`
  - `requireRadio`
  - `maxRangeBlocks`
  - `allowFlyingOthersDrones`
  - `allowFreecam`
  - `kamikazeMaxExplosionPower`: the strongest kamikaze blast allowed (default `500.0`; `0` = no blasts). A blast is
    as strong as the payload (2 per TNT, up to 10; a Creative Kamikaze Drone up to 500), but never stronger than this.
    Set it to `10.0` to keep creative drones at the biggest craftable blast, or e.g. `50.0` to allow big blasts that
    don't freeze the server.
    - Before 0.3.4 every kamikaze blast had one power, `kamikazeExplosionPower`. If a file still has the old default
      (`6.0`, or `3.0` from before 0.3.2), it gets the default limit; a different value the server owner set becomes
      the limit.
    - 0.3.4 wrote a default of `10.0` and 0.3.5 a default of `50.0`; an unchanged default from either is raised to
      `500.0`.
  - `kamikazeBreaksBlocks`: whether that blast breaks blocks (default `true`)
  - `droneLightLevel`: brightness of the *Drone light* vision, 1 to 15 (default `15`); `0` turns drone lights off
  - `persistentWear`: survival drones keep their battery charge and prop damage between flights (default `true`)
  - `allowGpsRescue` (default `true`)
  - `allowSpectating`: players may watch other pilots' video (default `true`)
  - `jammerRadius`: how far Drone Jammer blocks reach, up to 256 (default `48`; `0` turns them off)
  - `handheldJammerRange` (default `64`; `0` turns them off) and `handheldJammerAngle`, the cone's half-angle in
    degrees (default `20`)
  - `mobsShootDrones`: hostile ranged mobs shoot at drones they see (default `true`)
  - `mobAccuracyPercent`: how well they aim at drones, 0 to 200 (default `100`, vanilla spread with a perfect lead)

  The singleplayer/LAN host and operators can change all of these in-game under *K → Server Rules*. Everyone else
  can see them there.

Versions 0.1.x used the id `fpvmod`. On first launch, `config/fpvmod/` and `config/fpvmod-server.json` are moved to
the new names, so calibration, bindings and profiles carry over. Drones, goggles and radios in worlds from 0.1.x
don't.

## Development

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
  mixin refmaps, MixinExtras bundled with jarJar). `stonecutter.gradle.kts` holds what applies to all of them: the
  renames between Minecraft versions (e.g. `Identifier` → `ResourceLocation`) and the `fabric`/`neoforge`/`forge`
  constants.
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
- **Resources:** recipes are written in the 1.21.2+ format; the NeoForge build rewrites their ingredients to the
  1.21.1 format, and the Forge build to 1.20.1 (also `"item"`/`"nbt"` results, plural data folders, a `pack.mcmeta`).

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
xvfb-run -a ./gradlew :1.21.11:runClientGameTest              # 1.21.x (GLFW) needs a virtual X display
# Replay Mod test (records a flight, flies Freecam in the replay, radio pause/speed); skips the main test:
SDL_VIDEODRIVER=offscreen ./gradlew :26.3:runClientGameTest -Preplaymod
```

`-Preplaymod` also puts Replay Mod in `runClient`. The mod itself only talks to Replay Mod by reflection
(`client/compat/ReplayModCompat`) and two optional `@Pseudo` mixins that hide its HUD in the goggles
(`ReplayOverlayMixin`, `RecordingIndicatorMixin`), so the jar has no dependency on it.

CI doesn't run the in-game test, because it's too slow and flaky on free GitHub runners. Run it for each Fabric
version before tagging a release. The NeoForge and Forge versions have no automated in-game test: try them in
`:<mc>-neoforge:runClient` / `:1.20.1-forge:runClient` (fly, OSD, DVR, kamikaze, jammer, the Mods list's *Config* button).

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
  1. Set `mod.version` in `stonecutter.properties.toml` and push.
  2. Tag the commit: `git tag v0.5.5 && git push origin v0.5.4`.
  3. The workflow publishes a GitHub Release with one jar per Minecraft version and loader (the `-neoforge` ones are for NeoForge, the `-forge` one for Forge).
- **Tag rules:** the tag must equal `v` + `mod.version`. A tag with a `-` (e.g. `v0.2.0-beta.1`) makes a prerelease.

The game test covers:

- quick deploy, arm, climb, roll, the camera views and reset;
- every settings screen;
- DVR: a clean and an OSD recording (built-in MOV), checked and with a frame saved as a JPEG;
- freecam: a client-only rig, collide vs ghost, refused when the server disallows it;
- a drag in the OSD layout editor;
- the kamikaze drone: entity even with Freecam selected, payload switch, Detonate, and the impact fuse breaking a
  stone wall; an armed one left behind going off when it lands; crafting each payload size;
- the Creative Kamikaze Drone: fixed weight, the blast power slider and its limits;
- the survival rules (goggles, radio linking, quick deploy refused);
- a resting drone falling once the block under it is broken;
- a dedicated-server round trip;
- with `-Preplaymod` (instead of all of the above): a recorded flight not taking over the replay, Freecam in a
  replay (also while it's paused), the radio's play/pause in Hold and Toggle mode, the speed pot, and Replay
  Mod's HUD hidden while flying (check the `replay-*` screenshots).

It writes screenshots to `versions/<mc>/build/run/clientGameTest/screenshots/`.

Notes for porting:

- Minecraft 26.x uses **SDL3** for windowing and input; 1.21.x uses GLFW. `JoystickManager` reads controllers through
  `SdlJoystickBackend` or `GlfwJoystickBackend`. The SDL backend starts SDL's joystick subsystem itself, because
  Minecraft only initializes video.
- Key constants are `InputConstants.KEY_*` (SDL scancodes on 26.x, GLFW key codes on 1.21.x).
- Rendering hooks are deliberately small, to keep the 26.4 (Vulkan) port cheap:
  - `CameraMixin` overrides the camera quaternion;
  - the HUD goes through Fabric's `HudElementRegistry` (NeoForge: its GUI layer events);
  - the drone uses a standard entity renderer.

### Layout

- `src/main/java/net/blockflight/physics`: flight model (pure Java + JOML, unit tested).
- `src/main/java/net/blockflight/rc`: calibration, stick modes, switch bindings (pure Java).
- `src/main/java/net/blockflight/osd`: OSD layout/style model (pure Java, unit tested).
- `src/main/java/net/blockflight/video`: video encoders: MOV muxer, Motion-JPEG, ffmpeg pipe (pure Java, unit tested).
- `src/main/java/net/blockflight/{entity,item,network,server}`: drone entity, items, packets, server-side pilot sessions.
- `src/main/java/net/blockflight/{fabric,neoforge,platform}` and `src/client/java/net/blockflight/client/{fabric,neoforge,net}`:
  the mod-loader entry points and the small loader layer.
- `src/client/java/net/blockflight/client`: radio input, session/arming, camera, OSD, screens, mixins, DVR
  (`record/`; `FrameGrabber` holds all of its GPU calls).
- `src/gametest`: the automated client game test.
- `versions/<mc>/`: Stonecutter's per-version build output (generated, not committed).
- `tools/gen_textures.py`: regenerates the pixel-art textures.

## Known limitations

- Collision uses an axis-aligned box, which doesn't rotate with the quad. Hitting mobs and players isn't simulated.
- Watching needs the pilot's drone to be loaded near you (within the entity tracking range).
- If the server crashes (rather than stops) while someone flies with *Drone light*, one invisible light block can be
  left where the drone was. Hold a Light item to see it, and break it.
- While a replay is paused, the motor sound keeps the pitch it had when the replay was paused. Minecraft updates
  sounds on game ticks, and a paused replay has none.
- The calibration wizard's radio path needs a real radio to verify. Automated tests drive it with the keyboard
  device.

## License

[MIT](LICENSE) © 2026 Tobydog
