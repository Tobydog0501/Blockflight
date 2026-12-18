package net.blockflight.physics;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.LinkedHashMap;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * The frame hardware drone entities fly right now. The server takes it from its config (ServerConfig.frames) and
 * sends it to every client (FrameSpecsS2C), since pilots simulate their own drone. A client that isn't on a server
 * with the mod, or on one from before 0.6.1, flies the defaults.
 *
 * <p>In singleplayer the client and the integrated server share this, with the same values. It is swapped as one
 * snapshot, so a thread never sees half an update.
 */
public final class FrameSpecs {
	private static final Gson GSON = new Gson();
	private static volatile Snapshot current = Snapshot.of(defaults());

	private FrameSpecs() {
	}

	/** Every frame's built-in hardware, keyed by {@link Frame#id}. */
	public static Map<String, FrameSpec> defaults() {
		Map<String, FrameSpec> map = new LinkedHashMap<>();
		for (Frame f : Frame.values()) {
			map.put(f.id, FrameSpec.defaults(f));
		}
		return map;
	}

	/** Flies these from now on (frames missing from the map get their defaults). The map isn't kept. */
	public static void set(@Nullable Map<String, FrameSpec> specs) {
		current = Snapshot.of(specs);
	}

	/** Back to the built-in hardware (leaving a server). */
	public static void reset() {
		current = Snapshot.of(defaults());
	}

	/** The frame's hardware now. Shared: don't change it. */
	public static FrameSpec spec(Frame frame) {
		return current.specs[frame.ordinal()];
	}

	/** The frame's hardware now, as a profile. Shared: don't change it. A new object after every {@link #set}. */
	public static DroneProfile profile(Frame frame) {
		return current.profiles[frame.ordinal()];
	}

	/** These frames as JSON for {@link #parse} (frames left out get their defaults). */
	public static String toJson(@Nullable Map<String, FrameSpec> specs) {
		Map<String, FrameSpec> map = new LinkedHashMap<>();
		for (Frame f : Frame.values()) {
			FrameSpec given = specs != null ? specs.get(f.id) : null;
			map.put(f.id, given != null ? given : FrameSpec.defaults(f));
		}
		return GSON.toJson(map);
	}

	/** Reads JSON from {@link #toJson} (or the config's "frames"), see {@link #read}. */
	public static Map<String, FrameSpec> parse(String json) {
		return read(JsonParser.parseString(json));
	}

	/**
	 * Every frame's hardware from a JSON object keyed by frame id. Each frame starts from its own defaults and takes the
	 * values the JSON gives (so {@code {"3in": {"massGrams": 300}}} keeps the 3" thrust), then is sanitized. Unknown ids
	 * are dropped; anything that isn't an object counts as empty.
	 */
	public static Map<String, FrameSpec> read(@Nullable JsonElement json) {
		JsonObject obj = json != null && json.isJsonObject() ? json.getAsJsonObject() : new JsonObject();
		Map<String, FrameSpec> map = new LinkedHashMap<>();
		for (Frame f : Frame.values()) {
			FrameSpec defaults = FrameSpec.defaults(f);
			JsonElement given = obj.get(f.id);
			FrameSpec spec = defaults.copy();
			if (given != null && given.isJsonObject()) {
				JsonObject merged = GSON.toJsonTree(defaults).getAsJsonObject();
				for (Map.Entry<String, JsonElement> e : given.getAsJsonObject().entrySet()) {
					if (merged.has(e.getKey()) && !e.getValue().isJsonNull()) {
						merged.add(e.getKey(), e.getValue());
					}
				}
				try {
					spec = GSON.fromJson(merged, FrameSpec.class);
				} catch (RuntimeException ignored) {
					// A value of the wrong type: keep the defaults for this frame.
				}
			}
			map.put(f.id, spec.sanitize(defaults));
		}
		return map;
	}

	private record Snapshot(FrameSpec[] specs, DroneProfile[] profiles) {
		static Snapshot of(@Nullable Map<String, FrameSpec> map) {
			Frame[] frames = Frame.values();
			FrameSpec[] specs = new FrameSpec[frames.length];
			DroneProfile[] profiles = new DroneProfile[frames.length];
			for (Frame f : frames) {
				FrameSpec defaults = FrameSpec.defaults(f);
				FrameSpec given = map != null ? map.get(f.id) : null;
				FrameSpec spec = given != null ? given.copy().sanitize(defaults) : defaults;
				specs[f.ordinal()] = spec;
				profiles[f.ordinal()] = spec.toProfile(f.defaultHardware().name);
			}
			return new Snapshot(specs, profiles);
		}
	}
}
