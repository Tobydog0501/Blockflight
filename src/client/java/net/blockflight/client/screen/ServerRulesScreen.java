package net.blockflight.client.screen;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.blockflight.ai.Accuracy;
import net.blockflight.client.net.ClientNet;
import net.blockflight.client.compat.ReplayModCompat;
import net.blockflight.client.render.Gfx;
import net.blockflight.config.ServerConfig;
import net.blockflight.network.ModPayloads;
import net.blockflight.physics.Frame;
import net.blockflight.physics.FrameSpec;
//? if >=26.1 {
import net.minecraft.client.gui.GuiGraphicsExtractor;
//?} else {
/*import net.minecraft.client.gui.GuiGraphics;
*///?}
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.jspecify.annotations.Nullable;

/**
 * The server's rules (config/blockflight-server.json). The singleplayer/LAN host and operators can change them here;
 * everyone else sees them read-only.
 */
public class ServerRulesScreen extends SettingsScreen {
	private static final Gson GSON = new Gson();

	/** The rules as received (null until the server answers). */
	private @Nullable ServerConfig rules;
	private String received = "";
	private boolean canEdit;
	/** No answer from the server (not in a world, or the server doesn't have the mod). */
	private boolean waiting;
	/** A frame's screen is opening on top: don't send the rules yet (they are sent when this screen closes). */
	private boolean openingChild;

	public ServerRulesScreen(@Nullable Screen parent) {
		super(Component.literal("Server Rules"), parent, null, () -> {
		}, 170);
		setFactory(this::settings);
		// A replay has no server to ask (it only replays the recorded one's channel list).
		waiting = Minecraft.getInstance().level != null && !ReplayModCompat.inReplay()
			&& ClientNet.canSend(ModPayloads.RulesRequestC2S.TYPE);
		if (waiting) {
			ClientNet.send(new ModPayloads.RulesRequestC2S());
		}
	}

	/** The server's rules have arrived. */
	public boolean loaded() {
		return rules != null;
	}

	/** We may change them (singleplayer/LAN host or operator). */
	public boolean editable() {
		return canEdit;
	}

	/** Opens a frame's hardware on top (once the rules have arrived from a server with frames). */
	public void openFrame(Frame frame) {
		ServerConfig r = rules;
		if (r != null && r.frames != null) {
			openingChild = true;
			Gfx.setScreen(new FrameRulesScreen(this, r.frames, frame, canEdit));
		}
	}

	/** The server sent its rules (we asked when the screen opened, or after a change). */
	public static void onRules(ModPayloads.RulesS2C p) {
		if (Gfx.screen() instanceof ServerRulesScreen screen) {
			try {
				JsonElement tree = JsonParser.parseString(p.json());
				ServerConfig rules = GSON.fromJson(tree, ServerConfig.class);
				if (rules != null && !(tree.isJsonObject() && tree.getAsJsonObject().has("frames"))) {
					rules.frames = null; // a server older than 0.6.1 (not the defaults Gson left in)
				}
				screen.rules = rules;
			} catch (RuntimeException e) {
				screen.rules = null;
			}
			screen.received = p.json();
			screen.canEdit = p.canEdit();
			screen.waiting = false;
			screen.rebuildWidgets();
		}
	}

	private List<Setting> settings() {
		List<Setting> s = new ArrayList<>();
		ServerConfig r = rules;
		if (r == null) {
			return s;
		}
		s.add(new Setting.Header("Pilots"));
		choice(s, r, "Quick deploy", List.of(ServerConfig.QuickDeploy.values()), () -> r.quickDeploy, v -> r.quickDeploy = v,
			v -> switch (v) {
				case CREATIVE_ONLY -> "Creative only";
				case ALWAYS -> "Everyone";
				case NEVER -> "Nobody";
			});
		toggle(s, "Survival needs goggles", () -> r.requireGoggles, v -> r.requireGoggles = v);
		toggle(s, "Survival needs a radio", () -> r.requireRadio, v -> r.requireRadio = v);
		number(s, "Max range (0 = no cap)", () -> r.maxRangeBlocks, v -> r.maxRangeBlocks = (int) Math.round(v), 0, 2048, 16,
			r.maxRangeBlocks == 0 ? "view distance" : r.maxRangeBlocks + " blocks", "%.0f blocks",
			"Hard cap on control range. 0 = limited only by the view distance.");
		toggle(s, "Fly others' drones", () -> r.allowFlyingOthersDrones, v -> r.allowFlyingOthersDrones = v);
		toggle(s, "Allow Freecam drones", () -> r.allowFreecam, v -> r.allowFreecam = v);
		choice(s, r, "Freecam check", List.of(ServerConfig.FreecamRule.values()), () -> r.freecamCheck, v -> r.freecamCheck = v,
			v -> switch (v) {
				case OFF -> "Don't ask";
				case WARN -> "Warn";
				case KICK -> "Kick";
			},
			"The server asks every player's game whether its Freecam is off. If you don't allow Freecam: what happens to players whose game says it's on, or doesn't "
				+ "answer (Blockflight before 0.9.4). Warn: they and the operators are told. Kick: they're disconnected.");
		toggle(s, "Fair play", () -> r.fairPlay, v -> r.fairPlay = v,
			"Everyone's real drones fly under the same conditions, whatever the pilots have set in their own menus: full signal loss, blocks weaken the signal, "
				+ "static, wind, and no Full bright. Freecams go by the players' settings.");
		number(s, "Fair play wind", () -> r.windPercent, v -> r.windPercent = (int) Math.round(v), 0, ServerConfig.MAX_WIND_PERCENT, 5,
			r.windPercent == 0 ? "calm" : r.windPercent + "%", "%.0f%%", "The wind everyone has with fair play on. 100% = about 2.5 m/s at 10 m on an average day. 0 = calm.");
		number(s, "Fiber length", () -> r.fiberLength, v -> r.fiberLength = (int) Math.round(v), ServerConfig.MIN_FIBER, ServerConfig.MAX_FIBER, 50,
			r.fiberLength + " m", "%.0f m", "How far a drone can fly on a new Fiber Spool. It never rewinds: every metre flown counts.");
		number(s, "Fiber stays", () -> r.fiberStaysMinutes, v -> r.fiberStaysMinutes = (int) Math.round(v), 0, ServerConfig.MAX_FIBER_MINUTES, 1,
			r.fiberStaysMinutes == 0 ? "invisible" : r.fiberStaysMinutes + " min", "%.0f min",
			"How long a drone's fiber lies around after its last flight. It can be seen, followed to its pilot, and cut. 0 = nobody can see or cut a fiber.");
		toggle(s, "GPS Rescue", () -> r.allowGpsRescue, v -> r.allowGpsRescue = v);
		toggle(s, "Watching others' video", () -> r.allowSpectating, v -> r.allowSpectating = v);
		toggle(s, "Survival wear", () -> r.persistentWear, v -> r.persistentWear = v,
			"Survival drones keep their battery charge and prop damage between flights.");
		toggle(s, "Mobs shoot at drones", () -> r.mobsShootDrones, v -> r.mobsShootDrones = v,
			"Skeletons, pillagers, witches, blazes, ghasts and other ranged mobs shoot at drones they see, before their own target.");
		number(s, "Mob accuracy at drones", () -> r.mobAccuracyPercent, v -> r.mobAccuracyPercent = (int) Math.round(v), Accuracy.MIN_PERCENT,
			Accuracy.MAX_PERCENT, 5, r.mobAccuracyPercent + "%", "%.0f%%",
			"100% = vanilla spread with perfect leading. Lower: wider spread and worse leading (0% = 4x spread, no lead). "
				+ "Higher: tighter (200% = no spread).");
		number(s, "Flashlight brightness", () -> r.droneLightLevel, v -> r.droneLightLevel = (int) Math.round(v), 0, ServerConfig.MAX_LIGHT_LEVEL,
			1, r.droneLightLevel == 0 ? "off" : String.valueOf(r.droneLightLevel), "%.0f", "The light drones shine where their camera points. 0 = no flashlights.");
		number(s, "Water blocks signal", () -> r.waterSignalLossPercent, v -> r.waterSignalLossPercent = (int) Math.round(v), 0, 100, 5,
			r.waterSignalLossPercent == 0 ? "off" : r.waterSignalLossPercent + "% / block", "%.0f%% / block",
			"Video signal a 400 mW VTX loses per block of water between you and the drone (better VTXs lose less). "
				+ "50% = realistic: two blocks of water and the picture is gone. 0 = water doesn't block.");
		s.add(new Setting.Header("Enemy drone crews"));
		number(s, "Crews come", () -> r.enemyCrewPercent, v -> r.enemyCrewPercent = (int) Math.round(v), 0, 100, 5,
			r.enemyCrewPercent == 0 ? "never" : r.enemyCrewPercent + "%", "%.0f%%",
			"How likely it is, every 10 minutes of a day, that pillagers with drones set up near a player. Not before the third day, and never where Minecraft's "
				+ "pillager patrols are switched off. 0 = never.");
		toggle(s, "Kamikaze drones", () -> r.enemyKamikazes, v -> r.enemyKamikazes = v,
			"A crew sends armed drones to where its scout has seen a player: 1 on Easy, 2 on Normal, 3 on Hard. Off: they only scout, and their guards come on foot.");
		s.add(new Setting.Header("Warheads"));
		number(s, "Strongest blast", () -> r.kamikazeMaxExplosionPower, v -> r.kamikazeMaxExplosionPower = (float) v, 0,
			ServerConfig.MAX_EXPLOSION_POWER, 1, String.format("%.0f", r.kamikazeMaxExplosionPower), "%.0f",
			"Caps every warhead (2 per TNT; creative up to 500). 0 = no blasts. TNT is 4. Big blasts can lag the server.");
		toggle(s, "Warheads change blocks", () -> r.kamikazeBreaksBlocks, v -> r.kamikazeBreaksBlocks = v,
			"HE blasts dig a small crater and shatter glass, AP charges hole walls and spall what's behind, "
				+ "thermobaric waves blow out glass and doors and light fires.");
		s.add(new Setting.Header("Frames (drone entities)"));
		Map<String, FrameSpec> frames = r.frames;
		if (frames == null) {
			s.add(new Setting.Info("Server older than 0.6.1", "fixed"));
		} else {
			for (Frame f : Frame.values()) {
				FrameSpec spec = frames.get(f.id);
				boolean changed = spec != null && !GSON.toJson(spec).equals(GSON.toJson(FrameSpec.defaults(f)));
				s.add(new Setting.Button(f.label + " frame" + (changed ? " (changed)" : "") + "...", () -> openFrame(f)));
			}
		}
		s.add(new Setting.Header("Jammers"));
		number(s, "Jammer block radius", () -> r.jammerRadius, v -> r.jammerRadius = (int) Math.round(v), 0, ServerConfig.MAX_JAMMER_RANGE, 1,
			r.jammerRadius == 0 ? "off" : r.jammerRadius + " blocks", "%.0f blocks", "0 = jammer blocks off. Full jamming inside half of it.");
		number(s, "Handheld jammer range", () -> r.handheldJammerRange, v -> r.handheldJammerRange = (int) Math.round(v), 0,
			ServerConfig.MAX_JAMMER_RANGE, 1, r.handheldJammerRange == 0 ? "off" : r.handheldJammerRange + " blocks", "%.0f blocks",
			"0 = handheld jammers off.");
		number(s, "Handheld jammer cone", () -> r.handheldJammerAngle, v -> r.handheldJammerAngle = (float) v, 1, 90, 1,
			String.format("%.0f°", r.handheldJammerAngle), "%.0f°", "Half-angle of the cone it jams.");
		s.add(new Setting.Header("Radar"));
		number(s, "Radar range", () -> r.radarRange, v -> r.radarRange = (int) Math.round(v), 0, ServerConfig.MAX_RADAR_RANGE, 8,
			r.radarRange == 0 ? "off" : r.radarRange + " blocks", "%.0f blocks",
			"How far a radar sees a 10\" drone with nothing in the way. Smaller drones are seen less far: 3\" 55%, 5\" 71%, 7\" 84%. "
				+ "0 = radars off.");
		number(s, "Radar minimum height", () -> r.radarMinHeight, v -> r.radarMinHeight = (int) Math.round(v), 0, ServerConfig.MAX_RADAR_HEIGHT, 1,
			r.radarMinHeight + " blocks", "%.0f blocks", "Radars only see drones at least this far above them.");
		number(s, "Radar detection time", () -> r.radarDelaySeconds, v -> r.radarDelaySeconds = (float) v, 0, ServerConfig.MAX_RADAR_DELAY, 0.5,
			String.format("%.1f s", r.radarDelaySeconds), "%.1f s", "A drone has to be in view for longer than this before it's detected.");
		number(s, "Handheld radar range", () -> r.handheldRadarRange, v -> r.handheldRadarRange = (int) Math.round(v), 0, ServerConfig.MAX_RADAR_RANGE, 8,
			r.handheldRadarRange == 0 ? "off" : r.handheldRadarRange + " blocks", "%.0f blocks",
			"How far a Handheld Radar sees a 10\" drone; smaller drones less far, as above. 0 = handheld radars off.");
		number(s, "Scout range", () -> r.scoutRange, v -> r.scoutRange = (int) Math.round(v), 0, ServerConfig.MAX_SCOUT_RANGE, 8,
			r.scoutRange == 0 ? "off" : r.scoutRange + " blocks", "%.0f blocks",
			"Drones with a Scout Component mark the enemies in their picture up to this far away: players of other teams, and monsters. 0 = they mark nobody.");
		number(s, "Direction finder range", () -> r.finderRange, v -> r.finderRange = (int) Math.round(v), 0, ServerConfig.MAX_FINDER_RANGE, 8,
			r.finderRange == 0 ? "off" : r.finderRange + " blocks", "%.0f blocks",
			"How far a Direction Finder hears the radio of somebody who's flying a drone, with nothing in the way. 0 = direction finders off.");
		number(s, "Interceptor range", () -> r.interceptorRange, v -> r.interceptorRange = (int) Math.round(v), 0, ServerConfig.MAX_INTERCEPTOR_RANGE, 8,
			r.interceptorRange == 0 ? "off" : r.interceptorRange + " blocks", "%.0f blocks",
			"Drone Interceptors shoot at enemies this close to them that their radar tracks. 0 = interceptors off.");
		number(s, "Interceptor delay", () -> r.interceptorDelaySeconds, v -> r.interceptorDelaySeconds = (float) v, 0, ServerConfig.MAX_INTERCEPTOR_DELAY,
			0.5, String.format("%.1f s", r.interceptorDelaySeconds), "%.1f s",
			"How long after its radar has detected a drone an interceptor shoots.");
		number(s, "Missile speed", () -> r.interceptorSpeedKmh, v -> r.interceptorSpeedKmh = (int) Math.round(v), ServerConfig.MIN_INTERCEPTOR_SPEED,
			ServerConfig.MAX_INTERCEPTOR_SPEED, 10, r.interceptorSpeedKmh + " km/h", "%.0f km/h",
			"The farther away the drone, the longer from an interceptor's shot until the drone blows up. At 180 km/h it's 1 second for every 50 blocks. "
				+ "A drone that's out of the radar's view by then gets away.");
		return s;
	}

	private void toggle(List<Setting> s, String label, java.util.function.BooleanSupplier get, java.util.function.Consumer<Boolean> set) {
		toggle(s, label, get, set, "");
	}

	private void toggle(List<Setting> s, String label, java.util.function.BooleanSupplier get, java.util.function.Consumer<Boolean> set,
		String tooltip) {
		toggle(s, canEdit, label, get, set, tooltip);
	}

	private void number(List<Setting> s, String label, java.util.function.DoubleSupplier get, java.util.function.DoubleConsumer set,
		double min, double max, double step, String shown, String format, String tooltip) {
		number(s, canEdit, label, get, set, min, max, step, shown, format, tooltip);
	}

	/** A switch, or for players who can't edit, a line showing On/Off. */
	static void toggle(List<Setting> s, boolean edit, String label, java.util.function.BooleanSupplier get,
		java.util.function.Consumer<Boolean> set, String tooltip) {
		s.add(edit ? new Setting.Toggle(label, get, set, tooltip) : new Setting.Info(label, get.getAsBoolean() ? "On" : "Off"));
	}

	/** A slider, or for players who can't edit, a line showing {@code shown}. */
	static void number(List<Setting> s, boolean edit, String label, java.util.function.DoubleSupplier get,
		java.util.function.DoubleConsumer set, double min, double max, double step, String shown, String format, String tooltip) {
		s.add(edit ? new Setting.Number(label, get, set, min, max, step, format, tooltip) : new Setting.Info(label, shown));
	}

	private <T> void choice(List<Setting> s, ServerConfig r, String label, List<T> values, java.util.function.Supplier<T> get,
		java.util.function.Consumer<T> set, java.util.function.Function<T, String> name) {
		choice(s, r, label, values, get, set, name, "");
	}

	private <T> void choice(List<Setting> s, ServerConfig r, String label, List<T> values, java.util.function.Supplier<T> get,
		java.util.function.Consumer<T> set, java.util.function.Function<T, String> name, String tooltip) {
		s.add(canEdit ? new Setting.Choice<>(label, values, get, set, name, false, tooltip) : new Setting.Info(label, name.apply(get.get())));
	}

	@Override
	protected void init() {
		openingChild = false;
		super.init();
	}

	@Override
	public void removed() {
		if (openingChild) {
			return;
		}
		ServerConfig r = rules;
		if (r != null && canEdit) {
			String json = r.toJson();
			if (!json.equals(received) && ClientNet.canSend(ModPayloads.SetRulesC2S.TYPE)
				&& json.length() <= ModPayloads.MAX_RULES_JSON) {
				ClientNet.send(new ModPayloads.SetRulesC2S(json));
			}
		}
	}

	@Override
	//? if >=26.1 {
	protected void extractPanel(GuiGraphicsExtractor g, int x, int y, int w, int h) {
	//?} else {
	/*protected void extractPanel(GuiGraphics g, int x, int y, int w, int h) {
	*///?}
		Minecraft mc = Minecraft.getInstance();
		String text;
		int color = 0xFFB0B0B0;
		if (mc.level == null) {
			text = "Join a world to see and change its Blockflight rules. In singleplayer you can change them; on a server, "
				+ "operators can.";
		} else if (waiting) {
			text = "Asking the server...";
		} else if (rules == null) {
			text = "This server doesn't have Blockflight 0.4.0 or later, so its rules can't be shown here.";
			color = 0xFFFFD060;
		} else if (canEdit) {
			text = "Changes are saved to the server's config/blockflight-server.json and apply to everyone when you close "
				+ "this screen.";
		} else {
			text = "Only operators can change these.";
		}
		Gfx.wrap(g, font, Component.literal(text), x, y + 4, w, color);
	}
}
